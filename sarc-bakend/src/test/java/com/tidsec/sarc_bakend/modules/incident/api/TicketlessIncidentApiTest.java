package com.tidsec.sarc_bakend.modules.incident.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.incident.support.IncidentApiSupport;
import com.tidsec.sarc_bakend.modules.incident.support.TicketlessFixtures;
import com.tidsec.sarc_bakend.support.Feature010Fixtures;
import com.tidsec.sarc_bakend.support.WebSessions;

import jakarta.servlet.http.Cookie;

/** Registro, consulta, corrección, anulación y evidencias de una incidencia sin ticket (FR-101 a FR-107, FR-114). */
class TicketlessIncidentApiTest extends IncidentApiSupport {

	private static final String PATH = "/ticketless";

	@BeforeEach
	void storage() {
		when(fileStorage.storeDocument(anyString(), anyString(), any(byte[].class))).thenReturn("opaque-ref-tl");
	}

	private int nextNumber() {
		return jdbc.queryForObject("SELECT next_number FROM inc_ticket_numbering WHERE id = 1", Integer.class);
	}

	private UUID incidentIdOf(ResultActions result) throws Exception {
		return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
	}

	private UUID register(String body) throws Exception {
		return incidentIdOf(post(analyst(), PATH, body).andExpect(status().isCreated()));
	}

	private long incidentVersion(UUID id) {
		return jdbc.queryForObject("SELECT version FROM inc_ticketless_incident WHERE id = ?", Long.class, id);
	}

	private static byte[] png() {
		byte[] bytes = new byte[512];
		byte[] header = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };
		System.arraycopy(header, 0, bytes, 0, header.length);
		return bytes;
	}

	private ResultActions upload(Cookie session, UUID id, String filename, byte[] bytes) throws Exception {
		MockMultipartFile file = new MockMultipartFile("file", filename, "application/octet-stream", bytes);
		return mvc.perform(MockMvcRequestBuilders.multipart(BASE + PATH + "/" + id + "/evidence").file(file)
				.param("description", "Captura del chat").cookie(session).with(WebSessions.xsrf()));
	}

	@Test
	void theTwoAcceptanceCasesAreSavedAsResolvedWithoutConsumingANumber() throws Exception {
		int before = nextNumber();

		post(analyst(), PATH, TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("RECORDED"))
				.andExpect(jsonPath("$.outcome").value("RESOLVED"))
				.andExpect(jsonPath("$.stateLabel").value("Sin ticket · Resuelta"))
				.andExpect(jsonPath("$.element.label").value(org.hamcrest.Matchers.containsString("Conector 2")))
				.andExpect(jsonPath("$.actionTaken").value(TicketlessFixtures.ACTION_RELEASE))
				.andExpect(jsonPath("$.resolutionConfirmation").value(TicketlessFixtures.CONFIRM_RELEASE))
				.andExpect(jsonPath("$.history[0].type").value("REGISTERED"))
				.andExpect(jsonPath("$.permissions.canEdit").value(true))
				.andExpect(jsonPath("$.permissions.canOpenTicket").value(true));
		post(analyst(), PATH, TicketlessFixtures.wallboxLoadStopped(UUID.randomUUID()))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.outcome").value("RESOLVED"))
				.andExpect(jsonPath("$.reportOrigin").value("PLATFORM"));

		assertThat(nextNumber()).isEqualTo(before);
		assertThat(count("inc_ticket")).isZero();
		assertThat(count("inc_ticketless_incident")).isEqualTo(2);
	}

	@Test
	void otherElementClassesAndNoActionRequiredAreAccepted() throws Exception {
		post(analyst(), PATH, TicketlessFixtures.chatbotResolved(UUID.randomUUID())).andExpect(status().isCreated())
				.andExpect(jsonPath("$.element.elementClass").value("CHATBOT_SERVICE"));
		post(analyst(), PATH, TicketlessFixtures.noActionRequired(UUID.randomUUID())).andExpect(status().isCreated())
				.andExpect(jsonPath("$.outcome").value("NO_ACTION_REQUIRED"))
				.andExpect(jsonPath("$.stateLabel").value("Sin ticket · Sin acción requerida"))
				.andExpect(jsonPath("$.noActionReason").value(TicketlessFixtures.NO_ACTION_REASON))
				.andExpect(jsonPath("$.actionTaken").doesNotExist());
		String barrier = "\"elementClass\":\"SITE_ELEMENT\",\"siteElement\":{\"kind\":\"VEHICLE_BARRIER\",\"referenceEquipmentId\":\"%s\"}"
				.formatted(Feature010Fixtures.SITE_REFERENCE);
		post(analyst(), PATH, TicketlessFixtures.body(UUID.randomUUID(), barrier, "SITE_ELEMENT_FAILURE", "No sube",
				"SITE_STAFF", TicketlessFixtures.resolved("Reinicio manual", "Sube y baja bien")))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.element.elementClass").value("SITE_ELEMENT"));
	}

	@Test
	void aRepeatedSubmissionReturnsTheSameRecord() throws Exception {
		UUID request = UUID.randomUUID();
		UUID first = incidentIdOf(post(analyst(), PATH, TicketlessFixtures.stationConnectorReleased(request))
				.andExpect(status().isCreated()));

		UUID second = incidentIdOf(post(analyst(), PATH, TicketlessFixtures.stationConnectorReleased(request))
				.andExpect(status().isOk()));

		assertThat(second).isEqualTo(first);
		assertThat(count("inc_ticketless_incident")).isEqualTo(1);
	}

	@Test
	void simultaneousSubmissionsWithTheSameKeyCreateOneRecordAndNeitherFails() throws Exception {
		UUID request = UUID.randomUUID();
		String body = TicketlessFixtures.stationConnectorReleased(request);
		java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
		java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(4);
		try {
			java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
			for (int i = 0; i < 4; i++) {
				results.add(pool.submit(() -> {
					start.await();
					return post(analyst(), PATH, body).andReturn().getResponse().getStatus();
				}));
			}
			start.countDown();
			java.util.List<Integer> statuses = new java.util.ArrayList<>();
			for (var result : results) {
				statuses.add(result.get(60, java.util.concurrent.TimeUnit.SECONDS));
			}

			assertThat(statuses).allMatch(code -> code == 200 || code == 201);
			assertThat(statuses).filteredOn(code -> code == 201).hasSize(1);
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(count("inc_ticketless_incident")).isEqualTo(1);
		assertThat(count("inc_ticketless_event")).isEqualTo(1);
	}

	@Test
	void registeringWorksEvenWithTheNumberingNotConfigured() throws Exception {
		Feature010Fixtures.clearNumbering(jdbc);

		post(analyst(), PATH, TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()))
				.andExpect(status().isCreated());
	}

	@Test
	void invalidOutcomeFieldsAndTimesAreRejectedWithTheirCode() throws Exception {
		String element = TicketlessFixtures.equipment(TicketlessFixtures.STATION_ONE,
				java.util.List.of(TicketlessFixtures.STATION_ONE_SLOT_2));
		assertProblem(post(analyst(), PATH, TicketlessFixtures.body(UUID.randomUUID(), element, "CONNECTOR_STUCK", "x",
				"PLATFORM", "\"outcome\":\"RESOLVED\",\"actionTaken\":\"Accion\"")), 422,
				"TICKETLESS_OUTCOME_FIELDS").andExpect(jsonPath("$.fields[0]").value("resolutionConfirmation"));
		assertProblem(post(analyst(), PATH, TicketlessFixtures.body(UUID.randomUUID(), element, "CONNECTOR_STUCK", "x",
				"PLATFORM", "\"outcome\":\"NO_ACTION_REQUIRED\"")), 422, "TICKETLESS_OUTCOME_FIELDS");
		String future = "\"outcome\":\"RESOLVED\",\"actionTaken\":\"a\",\"resolutionConfirmation\":\"c\",\"resolvedAt\":\"%s\""
				.formatted(TicketlessFixtures.iso(java.time.OffsetDateTime.now().plusDays(1)));
		assertProblem(post(analyst(), PATH, TicketlessFixtures.body(UUID.randomUUID(), element, "CONNECTOR_STUCK", "x",
				"PLATFORM", future)), 422, "TICKETLESS_FUTURE_TIME");
		String before = "\"outcome\":\"RESOLVED\",\"actionTaken\":\"a\",\"resolutionConfirmation\":\"c\",\"resolvedAt\":\"%s\""
				.formatted(TicketlessFixtures.iso(TicketlessFixtures.REPORTED_AT.minusMinutes(5)));
		assertProblem(post(analyst(), PATH, TicketlessFixtures.body(UUID.randomUUID(), element, "CONNECTOR_STUCK", "x",
				"PLATFORM", before)), 422, "TICKETLESS_RESOLVED_BEFORE_REPORT");
		assertProblem(post(analyst(), PATH, TicketlessFixtures.body(UUID.randomUUID(), element,
				"CHATBOT_SERVICE_FAILURE", "x", "PLATFORM", TicketlessFixtures.resolved("a", "c"))), 422,
				"TICKET_ELEMENT_INVALID");
		assertThat(count("inc_ticketless_incident")).isZero();
	}

	@Test
	void anOpenTicketOfTheSameElementWarnsAndAllowsAnAuditedOverride() throws Exception {
		insertEquipmentTicket(5000);
		String element = TicketlessFixtures.equipment(TicketlessFixtures.WALLBOX,
				java.util.List.of(TicketlessFixtures.WALLBOX_SLOT_1));
		String base = TicketlessFixtures.body(UUID.randomUUID(), element, "CONNECTOR_STUCK", "Carga atascada",
				"PLATFORM", TicketlessFixtures.resolved("Detencion remota", "Liberado"));

		assertProblem(post(analyst(), PATH, base), 409, "TICKET_OPEN_DUPLICATE")
				.andExpect(jsonPath("$.openTickets[0].code").exists());
		assertThat(count("inc_ticketless_incident")).isZero();

		String withReason = base.substring(0, base.length() - 1)
				+ ",\"openTicketOverrideReason\":\"Es otro episodio distinto\"}";
		String created = post(analyst(), PATH, withReason).andExpect(status().isCreated())
				.andExpect(jsonPath("$.openTicketOverrideReason").value("Es otro episodio distinto"))
				.andReturn().getResponse().getContentAsString();
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM audit_event WHERE action = 'TICKETLESS_REGISTERED' AND details->>'openTicketOverride' = 'true'
				""", Integer.class)).isEqualTo(1);
		// El motivo es solo para quien edita: la cronologia no lo repite para los roles de consulta.
		String id = com.jayway.jsonpath.JsonPath.read(created, "$.id");
		for (var reader : readOnlyRoles()) {
			String detail = get(reader, PATH + "/" + id).andExpect(status().isOk())
					.andExpect(jsonPath("$.openTicketOverrideReason").doesNotExist()).andReturn().getResponse()
					.getContentAsString();
			assertThat(detail).doesNotContain("Es otro episodio distinto");
		}
	}

	@Test
	void aCorrectionNeedsAJustificationKeepsTheOldValueAndChecksTheVersion() throws Exception {
		UUID id = register(TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()));
		long version = incidentVersion(id);
		String change = "\"changes\":{\"reportedAt\":\"%s\"}".formatted(TicketlessFixtures.iso(TicketlessFixtures.REPORTED_AT.minusMinutes(10)));

		assertProblem(post(analyst(), PATH + "/" + id + "/corrections", "{\"version\":%d,%s}".formatted(version, change)),
				422, "TICKETLESS_JUSTIFICATION_REQUIRED");
		post(analyst(), PATH + "/" + id + "/corrections",
				"{\"version\":%d,\"justification\":\"Hora del aviso mal digitada\",%s}".formatted(version, change))
				.andExpect(status().isOk()).andExpect(jsonPath("$.history[1].type").value("DATA_CORRECTED"))
				.andExpect(jsonPath("$.history[1].justification").value("Hora del aviso mal digitada"))
				.andExpect(jsonPath("$.history[1].details.reportedAt.from").exists())
				.andExpect(jsonPath("$.history[1].details.reportedAt.to").exists());

		// La version vieja ya no sirve.
		assertProblem(post(analyst(), PATH + "/" + id + "/corrections",
				"{\"version\":%d,\"justification\":\"Otra vez\",\"changes\":{\"description\":\"Otra\"}}".formatted(version)),
				409, "TICKETLESS_VERSION_CONFLICT");
	}

	@Test
	void changingTheOutcomeRevalidatesTheRules() throws Exception {
		UUID id = register(TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()));

		assertProblem(post(analyst(), PATH + "/" + id + "/corrections",
				"{\"version\":%d,\"justification\":\"Era una consulta\",\"changes\":{\"outcome\":\"NO_ACTION_REQUIRED\"}}"
						.formatted(incidentVersion(id))),
				422, "TICKETLESS_OUTCOME_FIELDS");
		post(analyst(), PATH + "/" + id + "/corrections",
				"{\"version\":%d,\"justification\":\"Era una consulta\",\"changes\":{\"outcome\":\"NO_ACTION_REQUIRED\",\"noActionReason\":\"Consulta sin falla\"}}"
						.formatted(incidentVersion(id)))
				.andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("NO_ACTION_REQUIRED"))
				.andExpect(jsonPath("$.actionTaken").doesNotExist());
	}

	@Test
	void anAnnulledRecordKeepsItsHistoryAndAcceptsNoMoreChanges() throws Exception {
		UUID id = register(TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()));

		assertProblem(post(analyst(), PATH + "/" + id + "/annul", "{\"version\":%d}".formatted(incidentVersion(id))), 422,
				"TICKETLESS_JUSTIFICATION_REQUIRED");
		post(analyst(), PATH + "/" + id + "/annul",
				"{\"version\":%d,\"reason\":\"Registro duplicado de otro analista\"}".formatted(incidentVersion(id)))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ANNULLED"))
				.andExpect(jsonPath("$.stateLabel").value("Anulada"))
				.andExpect(jsonPath("$.annulment.reason").value("Registro duplicado de otro analista"))
				.andExpect(jsonPath("$.permissions.canEdit").value(false))
				.andExpect(jsonPath("$.history[1].type").value("ANNULLED"));

		assertProblem(post(analyst(), PATH + "/" + id + "/corrections",
				"{\"version\":%d,\"justification\":\"x\",\"changes\":{\"description\":\"x\"}}".formatted(incidentVersion(id))),
				409, "TICKETLESS_NOT_EDITABLE");
		assertProblem(post(analyst(), PATH + "/" + id + "/annul",
				"{\"version\":%d,\"reason\":\"otra vez\"}".formatted(incidentVersion(id))), 409, "TICKETLESS_NOT_EDITABLE");
		assertProblem(upload(analyst(), id, "chat.png", png()), 409, "TICKETLESS_NOT_EDITABLE");
	}

	@Test
	void evidenceIsStoredWithItsFormatAndNoInternalReferenceIsExposed() throws Exception {
		UUID id = register(TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()));

		upload(analyst(), id, "../../chat.png", png()).andExpect(status().isOk())
				.andExpect(jsonPath("$.evidence.length()").value(1)).andExpect(jsonPath("$.evidence[0].format").value("PNG"))
				.andExpect(jsonPath("$.evidence[0].originalName").value("chat.png"))
				.andExpect(jsonPath("$.evidence[0].description").value("Captura del chat"))
				.andExpect(jsonPath("$.history[?(@.type=='EVIDENCE_ADDED')]").isNotEmpty())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
						.string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("opaque-ref-tl"))));

		assertProblem(upload(analyst(), id, "nota.txt", "texto plano".getBytes(StandardCharsets.UTF_8)), 422,
				"EVIDENCE_FORMAT_NOT_ALLOWED");
		assertThat(count("inc_ticketless_evidence")).isEqualTo(1);
	}

	@Test
	void everyWriteIsAudited() throws Exception {
		UUID id = register(TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()));
		post(analyst(), PATH + "/" + id + "/corrections",
				"{\"version\":%d,\"justification\":\"Texto\",\"changes\":{\"description\":\"Nuevo texto\"}}"
						.formatted(incidentVersion(id))).andExpect(status().isOk());
		upload(analyst(), id, "chat.png", png()).andExpect(status().isOk());
		post(analyst(), PATH + "/" + id + "/annul",
				"{\"version\":%d,\"reason\":\"Duplicado\"}".formatted(incidentVersion(id))).andExpect(status().isOk());

		for (String action : new String[] { "TICKETLESS_REGISTERED", "TICKETLESS_CORRECTED",
				"TICKETLESS_EVIDENCE_ADDED", "TICKETLESS_ANNULLED" }) {
			assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_event WHERE action = ? AND entity_id = ?::uuid",
					Integer.class, action, id.toString())).as(action).isEqualTo(1);
		}
	}

	@Test
	void theDetailNeverExposesInternalIdentifiersOfTheEquipmentFile() throws Exception {
		UUID id = register(TicketlessFixtures.wallboxLoadStopped(UUID.randomUUID()));

		String body = get(analyst(), PATH + "/" + id).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();

		assertThat(body).doesNotContain("uid", "puk", "ocpp");
	}
}
