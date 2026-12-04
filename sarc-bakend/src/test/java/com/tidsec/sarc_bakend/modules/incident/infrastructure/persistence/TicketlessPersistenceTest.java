package com.tidsec.sarc_bakend.modules.incident.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.AffectedElement;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.ConnectorRef;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.EvidenceFormat;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.NewTicketless;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvent;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEventType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvidence;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessIncident;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessOutcome;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessStatus;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketlessIncidentRepository;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

/** Guardar y leer una incidencia sin ticket con sus conectores, su historia de solo anexión y sus evidencias. */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@Import(TestcontainersConfiguration.class)
class TicketlessPersistenceTest {

	private static final Instant NOW = Instant.parse("2026-11-30T15:00:00Z");

	@MockitoBean
	FileStorage fileStorage;

	@Autowired
	TicketlessIncidentRepository repository;

	@Autowired
	JdbcTemplate jdbc;

	@BeforeEach
	@AfterEach
	void clean() {
		for (String table : List.of("inc_ticketless_event", "inc_ticketless_evidence", "inc_ticketless_connector",
				"inc_ticketless_incident")) {
			jdbc.update("DELETE FROM " + table);
		}
	}

	private static NewTicketless resolved(UUID request) {
		AffectedElement element = AffectedElement.equipment(UUID.randomUUID(), "ESTACION SINTETICA 1", "KIA",
				"CHARGING_STATION", List.of(new ConnectorRef(UUID.randomUUID(), 2), new ConnectorRef(UUID.randomUUID(), 1)));
		return new NewTicketless(request, element, IncidentType.CONNECTOR_STUCK, ReportOrigin.CHATBOT, null,
				"Conector no se liberaba", NOW.minusSeconds(3000), TicketlessOutcome.RESOLVED, "Liberacion remota",
				"El usuario confirmo", NOW.minusSeconds(2000), null, "EQ:x", null, UUID.randomUUID());
	}

	@Test
	void savesAndReadsTheRecordWithItsElementSnapshotAndConnectors() {
		UUID request = UUID.randomUUID();
		TicketlessIncident saved = repository.save(TicketlessIncident.register(resolved(request), NOW));

		TicketlessIncident read = repository.findById(saved.getId()).orElseThrow();

		assertThat(read.getStatus()).isEqualTo(TicketlessStatus.RECORDED);
		assertThat(read.getOutcome()).isEqualTo(TicketlessOutcome.RESOLVED);
		assertThat(read.getClientRequestId()).isEqualTo(request);
		assertThat(read.getVersion()).isZero();
		assertThat(read.getConnectors()).extracting(connector -> connector.getPositionAtReport())
				.containsExactlyInAnyOrder(1, 2);
		assertThat(read.toAffectedElement().equipmentLabelAtT0()).isEqualTo("ESTACION SINTETICA 1");
		assertThat(repository.findByClientRequestId(request)).isPresent();
	}

	@Test
	void aCorrectionRaisesTheVersionAndKeepsTheElementUntouched() {
		TicketlessIncident saved = repository.save(TicketlessIncident.register(resolved(UUID.randomUUID()), NOW));
		TicketlessIncident loaded = repository.findById(saved.getId()).orElseThrow();
		loaded.annul("Registro duplicado", UUID.randomUUID(), NOW);
		repository.save(loaded);

		TicketlessIncident read = repository.findById(saved.getId()).orElseThrow();
		assertThat(read.getStatus()).isEqualTo(TicketlessStatus.ANNULLED);
		assertThat(read.getVersion()).isEqualTo(1L);
		assertThat(read.getAnnulReason()).isEqualTo("Registro duplicado");
		assertThat(read.getConnectors()).hasSize(2);
	}

	@Test
	void theHistoryIsAppendOnlyAndOrderedByTime() {
		TicketlessIncident saved = repository.save(TicketlessIncident.register(resolved(UUID.randomUUID()), NOW));
		repository.saveEvent(TicketlessEvent.record(saved.getId(), TicketlessEventType.REGISTERED, NOW, null, null,
				Map.of("outcome", "RESOLVED")));
		repository.saveEvent(TicketlessEvent.record(saved.getId(), TicketlessEventType.DATA_CORRECTED,
				NOW.plusSeconds(60), null, "Hora mal digitada", Map.of("reportedAt", Map.of("from", "a", "to", "b"))));

		List<TicketlessEvent> events = repository.findEvents(saved.getId());

		assertThat(events).extracting(TicketlessEvent::getType).containsExactly(TicketlessEventType.REGISTERED,
				TicketlessEventType.DATA_CORRECTED);
		assertThat(events.get(1).getJustification()).isEqualTo("Hora mal digitada");
		assertThat(events.get(1).getDetails()).containsKey("reportedAt");
		// Una correccion sin justificacion no entra: la base lo rechaza.
		assertThatThrownBy(() -> repository.saveEvent(TicketlessEvent.record(saved.getId(),
				TicketlessEventType.DATA_CORRECTED, NOW, null, " ", Map.of())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void evidenceIsSavedWithItsFingerprint() {
		TicketlessIncident saved = repository.save(TicketlessIncident.register(resolved(UUID.randomUUID()), NOW));
		UUID evidence = UUID.randomUUID();
		repository.saveEvidence(TicketlessEvidence.of(evidence, saved.getId(), "opaque-ref", EvidenceFormat.PNG, 512,
				"a".repeat(64), "chat.png", "Captura", UUID.randomUUID(), NOW));

		List<TicketlessEvidence> found = repository.findEvidence(saved.getId());

		assertThat(found).hasSize(1);
		assertThat(found.get(0).getSha256()).isEqualTo("a".repeat(64));
		assertThat(repository.findEvidenceById(evidence)).isPresent();
	}

	@Test
	void theClientRequestIsUnique() {
		UUID request = UUID.randomUUID();
		repository.save(TicketlessIncident.register(resolved(request), NOW));

		assertThatThrownBy(() -> repository.save(TicketlessIncident.register(resolved(request), NOW)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}
}
