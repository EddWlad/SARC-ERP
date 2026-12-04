package com.tidsec.sarc_bakend.modules.incident.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

/** Esquema de V023 sobre PostgreSQL 18: lo que la base garantiza por si sola (feature 012, FR-104, FR-113). */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@Import(TestcontainersConfiguration.class)
class TicketlessMigrationTest {

	private static final OffsetDateTime REPORTED = OffsetDateTime.parse("2026-11-30T09:00:00-05:00");
	private static final OffsetDateTime RESOLVED = OffsetDateTime.parse("2026-11-30T09:20:00-05:00");

	@MockitoBean
	FileStorage fileStorage;

	@Autowired
	JdbcTemplate jdbc;

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM inc_event");
		jdbc.update("UPDATE inc_ticket SET source_ticketless_id = NULL");
		for (String table : List.of("inc_ticketless_event", "inc_ticketless_evidence", "inc_ticketless_connector",
				"inc_ticketless_incident")) {
			jdbc.update("DELETE FROM " + table);
		}
		for (String table : List.of("inc_milestone_revision", "inc_milestone", "inc_episode", "inc_ticket_connector",
				"inc_ticket")) {
			jdbc.update("DELETE FROM " + table);
		}
	}

	@Test
	void createsTheTicketlessTablesAndKeepsV021Intact() {
		assertThat(jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE version = '023' AND success",
				Integer.class)).isEqualTo(1);
		assertThat(tables()).contains("inc_ticketless_incident", "inc_ticketless_connector", "inc_ticketless_event",
				"inc_ticketless_evidence");
		// Las columnas de inc_ticket de V021 siguen igual; solo se agrega el enlace al origen.
		List<String> columns = jdbc.queryForList(
				"SELECT column_name FROM information_schema.columns WHERE table_name = 'inc_ticket'", String.class);
		assertThat(columns).contains("ticket_number", "state", "version", "source_ticketless_id");
		assertThat(jdbc.queryForObject("""
				SELECT is_nullable FROM information_schema.columns
				WHERE table_name = 'inc_ticket' AND column_name = 'ticket_number'""", String.class)).isEqualTo("NO");
	}

	@Test
	void resolvedNeedsActionConfirmationAndResolutionTime() {
		insert(resolved());

		assertRejected(() -> insert(without(resolved(), "action_taken")));
		assertRejected(() -> insert(without(resolved(), "resolution_confirmation")));
		assertRejected(() -> insert(without(resolved(), "resolved_at")));
		assertRejected(() -> insert(with(resolved(), "action_taken", "  ")));
		assertRejected(() -> insert(with(resolved(), "no_action_reason", "Motivo sobrante")));
	}

	@Test
	void noActionRequiredNeedsAReasonAndRejectsTheResolutionFields() {
		insert(noAction());

		assertRejected(() -> insert(without(noAction(), "no_action_reason")));
		assertRejected(() -> insert(with(noAction(), "no_action_reason", " ")));
		assertRejected(() -> insert(with(noAction(), "action_taken", "Accion")));
		assertRejected(() -> insert(with(noAction(), "resolution_confirmation", "Confirmacion")));
		assertRejected(() -> insert(with(noAction(), "resolved_at", RESOLVED)));
	}

	@Test
	void resolutionCannotPrecedeTheReport() {
		assertRejected(() -> insert(with(resolved(), "resolved_at", REPORTED.minusMinutes(1))));
		insert(with(resolved(), "resolved_at", REPORTED));
	}

	@Test
	void statusAndConvertedTicketMustAgree() {
		assertRejected(() -> insert(with(resolved(), "status", "CONVERTED")));
		assertRejected(() -> insert(with(resolved(), "status", "ANNULLED")));
		assertRejected(() -> insert(with(resolved(), "status", "OTRO")));

		UUID ticket = ticket(9001);
		Map<String, Object> converted = with(resolved(), "status", "CONVERTED");
		converted.put("converted_ticket_id", ticket);
		converted.put("converted_at", RESOLVED);
		insert(converted);

		Map<String, Object> annulled = with(resolved(), "status", "ANNULLED");
		annulled.put("annulled_at", RESOLVED);
		annulled.put("annul_reason", "Registro duplicado");
		insert(annulled);

		// RECORDED con ticket enlazado se rechaza.
		Map<String, Object> recordedWithTicket = resolved();
		recordedWithTicket.put("converted_ticket_id", ticket(9002));
		assertRejected(() -> insert(recordedWithTicket));
	}

	@Test
	void clientRequestAndConvertedTicketAreUnique() {
		UUID request = UUID.randomUUID();
		insert(with(resolved(), "client_request_id", request));
		assertRejected(() -> insert(with(resolved(), "client_request_id", request)));

		UUID ticket = ticket(9010);
		insert(converted(ticket));
		assertRejected(() -> insert(converted(ticket)));
	}

	@Test
	void aTicketCanComeFromOnlyOneIncidentAndAnIncidentGeneratesOneTicket() {
		UUID incident = insert(resolved());
		UUID first = ticket(9020);
		UUID second = ticket(9021);
		jdbc.update("UPDATE inc_ticket SET source_ticketless_id = ? WHERE id = ?", incident, first);

		assertRejected(() -> jdbc.update("UPDATE inc_ticket SET source_ticketless_id = ? WHERE id = ?", incident,
				second));
		// Dos tickets sin origen conviven: la restriccion solo cuenta los enlazados.
		ticket(9022);
		ticket(9023);
	}

	@Test
	void priorHandlingIsAValidEventTypeAndUnknownOnesStayRejected() {
		UUID ticket = ticket(9030);
		jdbc.update("""
				INSERT INTO inc_event (id, ticket_id, type, occurred_at, recorded_at)
				VALUES (?, ?, 'PRIOR_HANDLING', now(), now())""", UUID.randomUUID(), ticket);
		assertRejected(() -> jdbc.update("""
				INSERT INTO inc_event (id, ticket_id, type, occurred_at, recorded_at)
				VALUES (?, ?, 'TIPO_INVENTADO', now(), now())""", UUID.randomUUID(), ticket));
	}

	@Test
	void ticketlessEventsRequireJustificationWhenCorrectedOrAnnulled() {
		UUID incident = insert(resolved());
		event(incident, "REGISTERED", null);
		event(incident, "EVIDENCE_ADDED", null);
		event(incident, "CONVERTED", null);
		event(incident, "DATA_CORRECTED", "Hora mal digitada");
		event(incident, "ANNULLED", "Duplicado");

		assertRejected(() -> event(incident, "DATA_CORRECTED", null));
		assertRejected(() -> event(incident, "ANNULLED", " "));
		assertRejected(() -> event(incident, "OTRO", null));
	}

	@Test
	void ticketlessEvidenceKeepsTheFormatAndSizeRules() {
		UUID incident = insert(resolved());
		evidence(incident, "PNG", 10);
		evidence(incident, "PDF", 10);

		assertRejected(() -> evidence(incident, "GIF", 10));
		assertRejected(() -> evidence(incident, "PNG", 0));
	}

	@Test
	void classColumnRulesMatchTheTicketTable() {
		assertRejected(() -> insert(without(resolved(), "equipment_id")));
		assertRejected(() -> insert(without(resolved(), "network_at_report")));
		assertRejected(() -> insert(with(resolved(), "element_name", "Barrera")));
		assertRejected(() -> insert(with(resolved(), "chatbot_scope", "TOTAL")));
		assertRejected(() -> insert(with(resolved(), "network_at_report", "OTRA")));
		assertRejected(() -> insert(with(resolved(), "report_origin", "OTHER")));

		insert(chatbot("CHATBOT_SERVICE_FAILURE"));
		assertRejected(() -> insert(with(chatbot("CHATBOT_SERVICE_FAILURE"), "equipment_id", UUID.randomUUID())));
		assertRejected(() -> insert(with(chatbot("CHATBOT_SERVICE_FAILURE"), "chatbot_scope", "ALGO")));

		insert(site("VEHICLE_BARRIER"));
		assertRejected(() -> insert(without(site("VEHICLE_BARRIER"), "reference_equipment_id")));
		assertRejected(() -> insert(with(site("VEHICLE_BARRIER"), "manual_site_name", "Sitio")));
		assertRejected(() -> insert(site("OTHER")));
	}

	@Test
	void everyTypeIsAcceptedExactlyForTheClassesThatAllowIt() {
		for (IncidentType type : IncidentType.values()) {
			for (ElementClass elementClass : ElementClass.values()) {
				Map<String, Object> columns = switch (elementClass) {
				case EQUIPMENT -> with(resolved(), "incident_type", type.name());
				case CHATBOT_SERVICE -> chatbot(type.name());
				case SITE_ELEMENT -> site("VEHICLE_BARRIER");
				};
				columns.put("incident_type", type.name());
				if (type.allowedFor(elementClass)) {
					insert(columns);
				}
				else {
					assertRejected(() -> insert(columns));
				}
			}
		}
	}

	// ---- ayudas ----

	private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOf(DataIntegrityViolationException.class);
	}

	private UUID insert(Map<String, Object> columns) {
		jdbc.update("INSERT INTO inc_ticketless_incident (" + String.join(", ", columns.keySet()) + ") VALUES ("
				+ String.join(", ", columns.keySet().stream().map(key -> "?").toList()) + ")",
				columns.values().toArray());
		return (UUID) columns.get("id");
	}

	private static Map<String, Object> base(String elementClass, String type) {
		Map<String, Object> columns = new LinkedHashMap<>();
		OffsetDateTime now = OffsetDateTime.now();
		columns.put("id", UUID.randomUUID());
		columns.put("client_request_id", UUID.randomUUID());
		columns.put("status", "RECORDED");
		columns.put("outcome", "RESOLVED");
		columns.put("element_class", elementClass);
		columns.put("incident_type", type);
		columns.put("report_origin", "PLATFORM");
		columns.put("description", "Descripcion de prueba");
		columns.put("reported_at", REPORTED);
		columns.put("action_taken", "Accion de prueba");
		columns.put("resolution_confirmation", "Confirmacion de prueba");
		columns.put("resolved_at", RESOLVED);
		columns.put("duplicate_key", "K-" + UUID.randomUUID());
		columns.put("created_at", now);
		columns.put("updated_at", now);
		columns.put("version", 0L);
		return columns;
	}

	private static Map<String, Object> resolved() {
		Map<String, Object> columns = base("EQUIPMENT", "CONNECTOR_STUCK");
		columns.put("equipment_id", UUID.randomUUID());
		columns.put("equipment_label_at_report", "Equipo sintetico");
		columns.put("network_at_report", "KIA");
		columns.put("infrastructure_type_at_report", "CHARGING_STATION");
		return columns;
	}

	private static Map<String, Object> noAction() {
		Map<String, Object> columns = resolved();
		columns.put("outcome", "NO_ACTION_REQUIRED");
		columns.remove("action_taken");
		columns.remove("resolution_confirmation");
		columns.remove("resolved_at");
		columns.put("no_action_reason", "Consulta sin falla");
		return columns;
	}

	private static Map<String, Object> chatbot(String type) {
		return base("CHATBOT_SERVICE", type);
	}

	private static Map<String, Object> site(String kind) {
		Map<String, Object> columns = base("SITE_ELEMENT", "SITE_ELEMENT_FAILURE");
		columns.put("site_element_kind", kind);
		columns.put("reference_equipment_id", UUID.randomUUID());
		columns.put("site_label_at_report", "Sitio sintetico");
		return columns;
	}

	private Map<String, Object> converted(UUID ticket) {
		Map<String, Object> columns = with(resolved(), "status", "CONVERTED");
		columns.put("converted_ticket_id", ticket);
		columns.put("converted_at", RESOLVED);
		return columns;
	}

	private static Map<String, Object> with(Map<String, Object> columns, String key, Object value) {
		columns.put(key, value);
		return columns;
	}

	private static Map<String, Object> without(Map<String, Object> columns, String key) {
		columns.remove(key);
		return columns;
	}

	private UUID ticket(int number) {
		UUID id = UUID.randomUUID();
		OffsetDateTime now = OffsetDateTime.now();
		jdbc.update("""
				INSERT INTO inc_ticket (id, ticket_number, client_request_id, state, element_class, incident_type,
				    report_origin, description, priority, current_responsible_id, current_responsible_name,
				    duplicate_key, last_activity_at, created_at, updated_at, version)
				VALUES (?, ?, ?, 'OPEN', 'CHATBOT_SERVICE', 'CHATBOT_SERVICE_FAILURE', 'PLATFORM', 'Descripcion',
				    'MEDIUM', ?, 'Analista', ?, ?, ?, ?, 0)
				""", id, number, UUID.randomUUID(), UUID.randomUUID(), "K-" + number, now, now, now);
		return id;
	}

	private void event(UUID incident, String type, String justification) {
		jdbc.update("""
				INSERT INTO inc_ticketless_event (id, incident_id, type, recorded_at, justification)
				VALUES (?, ?, ?, now(), ?)""", UUID.randomUUID(), incident, type, justification);
	}

	private void evidence(UUID incident, String format, long size) {
		jdbc.update("""
				INSERT INTO inc_ticketless_evidence (id, incident_id, storage_ref, format, size_bytes, sha256,
				    original_name, uploaded_at)
				VALUES (?, ?, 'ref', ?, ?, ?, 'archivo', now())""", UUID.randomUUID(), incident, format, size,
				"a".repeat(64));
	}

	private List<String> tables() {
		return jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
				String.class);
	}
}
