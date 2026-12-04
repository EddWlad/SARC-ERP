package com.tidsec.sarc_bakend.modules.incident.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.incident.support.IncidentApiSupport;
import com.tidsec.sarc_bakend.modules.incident.support.TicketlessFixtures;
import com.tidsec.sarc_bakend.support.Feature010Fixtures;
import com.tidsec.sarc_bakend.support.WebSessions;

/** Abrir un ticket despues desde una incidencia sin ticket (FR-111 a FR-113, escenario A9 de quickstart.md). */
class TicketlessConversionApiTest extends IncidentApiSupport {

	private static final String PATH = "/ticketless";

	@BeforeEach
	void storage() {
		when(fileStorage.storeDocument(anyString(), anyString(), any(byte[].class))).thenReturn("opaque-ref-conversion");
	}

	private int nextNumber() {
		return jdbc.queryForObject("SELECT next_number FROM inc_ticket_numbering WHERE id = 1", Integer.class);
	}

	private UUID register(String body) throws Exception {
		return UUID.fromString(JsonPath.read(post(analyst(), PATH, body).andExpect(status().isCreated()).andReturn()
				.getResponse().getContentAsString(), "$.id"));
	}

	private UUID registerStation() throws Exception {
		return register(TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()));
	}

	private long version(UUID id) {
		return jdbc.queryForObject("SELECT version FROM inc_ticketless_incident WHERE id = ?", Long.class, id);
	}

	private ResultActions open(UUID incident, UUID request, String extra) throws Exception {
		return post(analyst(), PATH + "/" + incident + "/open-ticket",
				"{\"clientRequestId\":\"%s\",\"version\":%d%s}".formatted(request, version(incident), extra));
	}

	private ResultActions open(UUID incident) throws Exception {
		return open(incident, UUID.randomUUID(), "");
	}

	private static byte[] png() {
		byte[] bytes = new byte[512];
		byte[] header = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };
		System.arraycopy(header, 0, bytes, 0, header.length);
		return bytes;
	}

	private void upload(UUID incident) throws Exception {
		MockMultipartFile file = new MockMultipartFile("file", "chat.png", "application/octet-stream", png());
		mvc.perform(MockMvcRequestBuilders.multipart(BASE + PATH + "/" + incident + "/evidence").file(file)
				.param("description", "Captura del chat").cookie(analyst()).with(WebSessions.xsrf()))
				.andExpect(status().isOk());
	}

	@Test
	void openingATicketKeepsTheElementTheNoticeTimeTheEvidenceAndThePriorHandling() throws Exception {
		UUID incident = registerStation();
		upload(incident);
		int before = nextNumber();

		String body = open(incident).andExpect(status().isCreated())
				.andExpect(jsonPath("$.summary.code").value("TICKET-" + String.format("%03d", before)))
				.andExpect(jsonPath("$.summary.elementClass").value("EQUIPMENT"))
				.andExpect(jsonPath("$.summary.incidentType").value("CONNECTOR_STUCK"))
				.andExpect(jsonPath("$.reportOrigin").value("CHATBOT"))
				.andExpect(jsonPath("$.description").value("Conector no se liberaba al terminar la carga"))
				.andExpect(jsonPath("$.sourceTicketless.id").value(incident.toString()))
				.andExpect(jsonPath("$.sourceTicketless.registeredBy").isNotEmpty())
				.andExpect(jsonPath("$.connectors.length()").value(1))
				.andExpect(jsonPath("$.connectors[0].positionAtT0").value(2))
				.andReturn().getResponse().getContentAsString();

		assertThat(nextNumber()).isEqualTo(before + 1);
		UUID ticket = UUID.fromString(JsonPath.read(body, "$.summary.id"));

		// El T0 es la hora del aviso, con el motivo automatico; T1 a T4 quedan sin registrar.
		Map<String, Object> t0 = jdbc.queryForMap("""
				SELECT m.occurred_at, m.reason, m.retroactive FROM inc_milestone m JOIN inc_episode e ON e.id = m.episode_id
				 WHERE e.ticket_id = ? AND m.kind = 'T0'
				""", ticket);
		Map<String, Object> notice = jdbc.queryForMap(
				"SELECT reported_at, created_at, created_by FROM inc_ticketless_incident WHERE id = ?", incident);
		assertThat(t0.get("occurred_at")).isEqualTo(notice.get("reported_at"));
		assertThat((String) t0.get("reason")).startsWith("Hora del aviso de la incidencia registrada sin ticket el ");
		assertThat(t0.get("retroactive")).isEqualTo(true);
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM inc_milestone m JOIN inc_episode e ON e.id = m.episode_id
				 WHERE e.ticket_id = ? AND m.kind IN ('T1', 'T2', 'T3', 'T4') AND m.status <> 'PENDING'
				""", Integer.class, ticket)).isZero();

		// La gestion previa conserva el autor y la hora del registro original, y los datos del resultado.
		Map<String, Object> prior = jdbc.queryForMap(
				"SELECT occurred_at, recorded_at, recorded_by, details FROM inc_event WHERE ticket_id = ? AND type = 'PRIOR_HANDLING'",
				ticket);
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM inc_ticketless_incident WHERE id = ? AND resolved_at = ?", Integer.class,
				incident, prior.get("occurred_at"))).isEqualTo(1);
		assertThat(prior.get("recorded_at")).isEqualTo(notice.get("created_at"));
		assertThat(prior.get("recorded_by")).isEqualTo(notice.get("created_by"));
		assertThat(prior.get("details").toString()).contains("RESOLVED").contains(TicketlessFixtures.ACTION_RELEASE);

		// La evidencia se enlaza: mismo archivo y misma huella, como evidencia inicial, sin tocar la original.
		List<Map<String, Object>> linked = jdbc.queryForList(
				"SELECT storage_ref, sha256, purpose FROM inc_evidence WHERE ticket_id = ?", ticket);
		Map<String, Object> original = jdbc.queryForMap(
				"SELECT storage_ref, sha256 FROM inc_ticketless_evidence WHERE incident_id = ?", incident);
		assertThat(linked).hasSize(1);
		assertThat(linked.get(0).get("storage_ref")).isEqualTo(original.get("storage_ref"));
		assertThat(linked.get(0).get("sha256")).isEqualTo(original.get("sha256"));
		assertThat(linked.get(0).get("purpose")).isEqualTo("INITIAL");

		// La incidencia queda convertida, con su historia y su auditoria.
		assertThat(jdbc.queryForObject("SELECT status FROM inc_ticketless_incident WHERE id = ?", String.class, incident))
				.isEqualTo("CONVERTED");
		assertThat(jdbc.queryForObject("SELECT converted_ticket_id FROM inc_ticketless_incident WHERE id = ?",
				UUID.class, incident)).isEqualTo(ticket);
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM inc_ticketless_event WHERE incident_id = ? AND type = 'CONVERTED'", Integer.class,
				incident)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_event WHERE action = 'TICKETLESS_CONVERTED'",
				Integer.class)).isEqualTo(1);
		get(analyst(), PATH + "/" + incident).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CONVERTED"))
				.andExpect(jsonPath("$.convertedTicket.id").value(ticket.toString()))
				.andExpect(jsonPath("$.permissions.canOpenTicket").value(false));
	}

	@Test
	void theTimelineOfTheTicketShowsThePriorHandlingFirst() throws Exception {
		UUID incident = registerStation();

		String body = open(incident).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

		List<String> types = JsonPath.read(body, "$.timeline[*].type");
		assertThat(types).contains("PRIOR_HANDLING", "TICKET_CREATED");
		assertThat(types.indexOf("PRIOR_HANDLING")).isLessThan(types.indexOf("TICKET_CREATED"));
	}

	@Test
	void aRetryWithTheSameKeyReturnsTheSameTicketWithoutConsumingAnotherNumber() throws Exception {
		UUID incident = registerStation();
		UUID request = UUID.randomUUID();
		long version = version(incident);
		String first = post(analyst(), PATH + "/" + incident + "/open-ticket",
				"{\"clientRequestId\":\"%s\",\"version\":%d}".formatted(request, version)).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		int afterFirst = nextNumber();

		// El reintento usa la version que el cliente leyo antes de abrir: la incidencia ya cambio y no importa.
		String second = post(analyst(), PATH + "/" + incident + "/open-ticket",
				"{\"clientRequestId\":\"%s\",\"version\":%d}".formatted(request, version)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat((String) JsonPath.read(second, "$.summary.id")).isEqualTo(JsonPath.read(first, "$.summary.id"));
		assertThat(nextNumber()).isEqualTo(afterFirst);
		assertThat(count("inc_ticket")).isEqualTo(1);
	}

	@Test
	void anotherKeyOnAnAlreadyConvertedIncidentIsA409WithTheExistingTicket() throws Exception {
		UUID incident = registerStation();
		String first = open(incident).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		int afterFirst = nextNumber();

		assertProblem(open(incident), 409, "TICKETLESS_ALREADY_CONVERTED")
				.andExpect(jsonPath("$.ticketId").value((String) JsonPath.read(first, "$.summary.id")))
				.andExpect(jsonPath("$.ticketCode").value((String) JsonPath.read(first, "$.summary.code")));

		assertThat(nextNumber()).isEqualTo(afterFirst);
		assertThat(count("inc_ticket")).isEqualTo(1);
	}

	@Test
	void anAnnulledIncidentCannotBecomeATicket() throws Exception {
		UUID incident = registerStation();
		post(analyst(), PATH + "/" + incident + "/annul",
				"{\"version\":%d,\"reason\":\"Registro duplicado\"}".formatted(version(incident))).andExpect(status().isOk());
		int before = nextNumber();

		assertProblem(open(incident), 409, "TICKETLESS_NOT_EDITABLE");

		assertThat(nextNumber()).isEqualTo(before);
		assertThat(count("inc_ticket")).isZero();
	}

	@Test
	void aStaleVersionIsA409() throws Exception {
		UUID incident = registerStation();
		long stale = version(incident);
		post(analyst(), PATH + "/" + incident + "/corrections",
				"{\"version\":%d,\"justification\":\"Texto\",\"changes\":{\"description\":\"Otra descripcion\"}}"
						.formatted(stale)).andExpect(status().isOk());

		assertProblem(post(analyst(), PATH + "/" + incident + "/open-ticket",
				"{\"clientRequestId\":\"%s\",\"version\":%d}".formatted(UUID.randomUUID(), stale)), 409,
				"TICKETLESS_VERSION_CONFLICT");
	}

	@Test
	void aDifferentT0NeedsItsReasonAndADifferentPriorityToo() throws Exception {
		UUID incident = registerStation();
		String t0 = ",\"t0\":\"" + TicketlessFixtures.iso(TicketlessFixtures.REPORTED_AT.plusMinutes(5)) + "\"";

		assertProblem(open(incident, UUID.randomUUID(), t0), 422, "TICKET_T0_INVALID");
		assertProblem(open(incident, UUID.randomUUID(), ",\"priority\":\"HIGH\""), 422,
				"TICKET_PRIORITY_REASON_REQUIRED");
		assertThat(count("inc_ticket")).isZero();

		open(incident, UUID.randomUUID(), t0 + ",\"t0Reason\":\"El chat se leyo cinco minutos despues\""
				+ ",\"priority\":\"HIGH\",\"priorityReason\":\"Hay otro vehiculo esperando\"")
				.andExpect(status().isCreated()).andExpect(jsonPath("$.summary.priority").value("HIGH"));
	}

	@Test
	void anOpenTicketOfTheSameElementNeedsAnOverrideReason() throws Exception {
		UUID incident = registerStation();
		createEquipmentTicket(analyst(), Feature010Fixtures.KIA_STATION, "DISCONNECTION");
		int before = nextNumber();

		assertProblem(open(incident), 409, "TICKET_OPEN_DUPLICATE").andExpect(jsonPath("$.openTickets.length()").value(1));
		assertThat(nextNumber()).isEqualTo(before);

		open(incident, UUID.randomUUID(), ",\"duplicateOverrideReason\":\"Es otra falla distinta\"")
				.andExpect(status().isCreated());
		assertThat(nextNumber()).isEqualTo(before + 1);
	}

	@Test
	void withoutNumberingNothingIsConsumedAndTheIncidentStaysRecorded() throws Exception {
		UUID incident = registerStation();
		Feature010Fixtures.clearNumbering(jdbc);

		assertProblem(open(incident), 409, "TICKET_NUMBERING_NOT_CONFIGURED");

		assertThat(jdbc.queryForObject("SELECT status FROM inc_ticketless_incident WHERE id = ?", String.class, incident))
				.isEqualTo("RECORDED");
		assertThat(count("inc_ticket")).isZero();
	}

	@Test
	void numberingOfAnotherEnvironmentIsRefusedWithoutConsumingANumber() throws Exception {
		UUID incident = registerStation();
		Feature010Fixtures.configureNumbering(jdbc, Feature010Fixtures.TEST_START_NUMBER, "PRODUCTION");
		int before = nextNumber();

		assertProblem(open(incident), 409, "TICKET_NUMBERING_ENVIRONMENT_MISMATCH");

		assertThat(nextNumber()).isEqualTo(before);
		assertThat(count("inc_ticket")).isZero();
	}

	@Test
	void anEquipmentDeactivatedAfterRegisteringDoesNotBlockOpeningTheTicket() throws Exception {
		UUID incident = registerStation();
		jdbc.update("UPDATE asset_equipment SET admin_status = 2 WHERE id = ?", Feature010Fixtures.KIA_STATION);

		open(incident).andExpect(status().isCreated())
				.andExpect(jsonPath("$.summary.elementClass").value("EQUIPMENT"))
				.andExpect(jsonPath("$.connectors[0].positionAtT0").value(2));
	}

	@Test
	void everyOtherElementClassCanBecomeATicket() throws Exception {
		UUID chatbot = register(TicketlessFixtures.chatbotResolved(UUID.randomUUID()));
		UUID noAction = register(TicketlessFixtures.noActionRequired(UUID.randomUUID()));

		open(chatbot).andExpect(status().isCreated()).andExpect(jsonPath("$.summary.elementClass").value("CHATBOT_SERVICE"));
		String body = open(noAction, UUID.randomUUID(), ",\"duplicateOverrideReason\":\"Se vuelve a revisar\"")
				.andReturn().getResponse().getContentAsString();
		// Sin accion requerida tambien se puede abrir: su motivo viaja en la gestion previa.
		assertThat(jdbc.queryForObject("SELECT details->>'noActionReason' FROM inc_event WHERE type = 'PRIOR_HANDLING' "
				+ "AND ticket_id = ?::uuid", String.class, (String) JsonPath.read(body, "$.summary.id")))
				.isEqualTo(TicketlessFixtures.NO_ACTION_REASON);
	}

	@Test
	void unknownIncidentIsA404() throws Exception {
		assertProblem(post(analyst(), PATH + "/" + UUID.randomUUID() + "/open-ticket",
				"{\"clientRequestId\":\"%s\",\"version\":0}".formatted(UUID.randomUUID())), 404,
				"TICKETLESS_NOT_FOUND");
	}
}
