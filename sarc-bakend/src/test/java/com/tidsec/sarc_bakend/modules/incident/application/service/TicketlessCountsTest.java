package com.tidsec.sarc_bakend.modules.incident.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.incident.application.result.ManagementData;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;
import com.tidsec.sarc_bakend.modules.incident.support.IncidentApiSupport;
import com.tidsec.sarc_bakend.modules.incident.support.TicketlessFixtures;

/**
 * Conteo de incidencias sin ticket del reporte de gestion (research R6, FR-116 a FR-118): aviso en el periodo, estado al
 * corte, filtros de red, clase y tipo, y cero con filtro de prioridad. Cinco registros del 30 de noviembre: dos resueltas
 * y una sin accion requerida que cuentan, una anulada y una convertida en ticket.
 */
class TicketlessCountsTest extends IncidentApiSupport {

	private static final String PATH = "/ticketless";
	private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
	private static final LocalDate TO = LocalDate.of(2026, 11, 30);
	private static final String CHATBOT = "\"elementClass\":\"CHATBOT_SERVICE\"";

	@Autowired
	PlatformTransactionManager transactions;

	@Autowired
	IncidentManagementQuery query;

	private Instant decided;

	@BeforeEach
	void fiveRecords() throws Exception {
		register(TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()));
		register(TicketlessFixtures.chatbotResolved(UUID.randomUUID()));
		register(TicketlessFixtures.noActionRequired(UUID.randomUUID()));
		UUID converted = register(TicketlessFixtures.wallboxLoadStopped(UUID.randomUUID()));
		UUID annulled = register(TicketlessFixtures.body(UUID.randomUUID(), CHATBOT, "CHATBOT_SERVICE_FAILURE",
				"Registro repetido", "PLATFORM",
				"\"outcome\":\"NO_ACTION_REQUIRED\",\"noActionReason\":\"" + TicketlessFixtures.NO_ACTION_REASON + "\""));
		post(analyst(), PATH + "/" + converted + "/open-ticket",
				"{\"clientRequestId\":\"%s\",\"version\":%d}".formatted(UUID.randomUUID(), version(converted)))
				.andExpect(status().isCreated());
		post(analyst(), PATH + "/" + annulled + "/annul",
				"{\"version\":%d,\"reason\":\"Registro duplicado\"}".formatted(version(annulled)))
				.andExpect(status().isOk());
		// La anulacion y la conversion quedan una hora despues: un corte anterior aun las cuenta.
		decided = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
		jdbc.update("UPDATE inc_ticketless_incident SET annulled_at = ? WHERE id = ?", java.sql.Timestamp.from(decided),
				annulled);
		jdbc.update("UPDATE inc_ticketless_incident SET converted_at = ? WHERE id = ?", java.sql.Timestamp.from(decided),
				converted);
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("lector", "x", "ROLE_ANALISTA"));
	}

	@AfterEach
	void clear() {
		SecurityContextHolder.clearContext();
	}

	private UUID register(String body) throws Exception {
		return UUID.fromString(JsonPath.read(post(analyst(), PATH, body).andExpect(status().isCreated()).andReturn()
				.getResponse().getContentAsString(), "$.id"));
	}

	private long version(UUID id) {
		return jdbc.queryForObject("SELECT version FROM inc_ticketless_incident WHERE id = ?", Long.class, id);
	}

	private ManagementData.Ticketless counts(Instant cutOff, ElementClass elementClass, IncidentType type,
			Priority priority) {
		var selection = new IncidentManagementQuery.Selection(FROM, TO, null, elementClass, type, priority);
		return new TransactionTemplate(transactions).execute(status -> query.management(selection, cutOff, false))
				.ticketless();
	}

	private static void invariants(ManagementData.Ticketless block) {
		assertThat(block.total()).isEqualTo(block.resolved() + block.noActionRequired());
		assertThat(block.byType().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(block.total());
		assertThat(block.lines()).hasSize(block.total());
	}

	@Test
	void countsByOutcomeAndTypeTheIncidentsStandingAtTheCutOff() {
		ManagementData.Ticketless block = counts(decided.plusSeconds(60), null, null, null);

		assertThat(block.total()).isEqualTo(3);
		assertThat(block.resolved()).isEqualTo(2);
		assertThat(block.noActionRequired()).isEqualTo(1);
		assertThat(block.byType()).containsExactly(java.util.Map.entry("CONNECTOR_STUCK", 2),
				java.util.Map.entry("CHATBOT_SERVICE_FAILURE", 1));
		assertThat(block.note()).isEqualTo(ManagementData.Ticketless.NOTE);
		invariants(block);
		ManagementData.TicketlessLine noAction = block.lines().stream().filter(line -> !line.resolved()).findFirst()
				.orElseThrow();
		assertThat(noAction.resolvedAt()).isNull();
		assertThat(noAction.actionTaken()).isNull();
		assertThat(noAction.confirmationOrReason()).isEqualTo(TicketlessFixtures.NO_ACTION_REASON);
		assertThat(noAction.registeredBy()).isNotBlank();
	}

	@Test
	void annulledOrConvertedAfterTheCutOffStillCountAndNothingCountsBeforeItExisted() {
		ManagementData.Ticketless before = counts(decided.minusSeconds(60), null, null, null);
		assertThat(before.total()).isEqualTo(5);
		assertThat(before.resolved()).isEqualTo(3);
		invariants(before);

		assertThat(counts(TicketlessFixtures.FIXED_NOW.toInstant(), null, null, null).total())
				.as("ningun registro existia a esa hora").isZero();
	}

	@Test
	void filtersByClassAndTypeAndPriorityLeavesTheBlockAtZero() {
		Instant cutOff = decided.plusSeconds(60);
		assertThat(counts(cutOff, ElementClass.CHATBOT_SERVICE, null, null).total()).isEqualTo(1);
		ManagementData.Ticketless stuck = counts(cutOff, null, IncidentType.CONNECTOR_STUCK, null);
		assertThat(stuck.total()).isEqualTo(2);
		invariants(stuck);

		ManagementData.Ticketless withPriority = counts(cutOff, null, null, Priority.HIGH);
		assertThat(withPriority.total()).isZero();
		assertThat(withPriority.byType()).isEmpty();
		assertThat(withPriority.note()).isEqualTo("Las incidencias sin ticket no tienen prioridad");
	}
}
