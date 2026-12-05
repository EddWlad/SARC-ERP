package com.tidsec.sarc_bakend.modules.incident.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.incident.support.IncidentApiSupport;
import com.tidsec.sarc_bakend.support.Feature010Fixtures;

import jakarta.servlet.http.Cookie;

/**
 * Incidencia sin ticket con el mismo flujo que un ticket (feature 012, correccion del 2026-12-05). Ejemplo: el cliente
 * avisa por el chatbot que no puede desconectar el conector; el analista reinicia el cargador desde la app de Wallbox y
 * el conector se libera. No hace falta ticket, pero el caso tiene sus hitos T0 a T4, su cronologia y su cierre. Si
 * despues necesita ticket, recibe el siguiente numero sin perder nada.
 */
class TicketlessFlowApiTest extends IncidentApiSupport {

	private static final String CLOSE = "\"result\":\"RECOVERED\",\"causeKind\":\"CONFIRMED\",\"causeText\":\"Conector trabado; se libero con un reinicio remoto\","
			+ "\"closureChecks\":{\"platformNormal\":\"CONFIRMED\",\"stabilityChecked\":\"CONFIRMED\","
			+ "\"noAffectedUser\":\"CONFIRMED\",\"postTest\":\"NOT_APPLICABLE\"},"
			+ "\"finalEvidenceWaiver\":\"Sin captura disponible\",\"closureCommunicationWaiver\":\"Se aviso por el chatbot\"";

	private Integer nextNumber() {
		return jdbc.queryForObject("SELECT next_number FROM inc_ticket_numbering WHERE id = 1", Integer.class);
	}

	private UUID wallboxReset() throws Exception {
		return createTicketlessEquipment(analyst(), Feature010Fixtures.JAC_POINT, "CONNECTOR_STUCK",
				"El cliente no puede desconectar; reinicio remoto desde la app Wallbox", ",\"reportOrigin\":\"CHATBOT\"");
	}

	@Test
	void itOpensWithItsMilestonesAndDoesNotConsumeANumber() throws Exception {
		Integer before = nextNumber();

		UUID id = wallboxReset();

		assertThat(nextNumber()).as("sin ticket no se toma numero").isEqualTo(before);
		assertThat(jdbc.queryForObject("SELECT ticket_number FROM inc_ticket WHERE id = ?", Integer.class, id)).isNull();
		get(analyst(), "/tickets/" + id).andExpect(status().isOk())
				.andExpect(jsonPath("$.summary.withTicket").value(false))
				.andExpect(jsonPath("$.summary.code").value("Sin ticket · " + id.toString().substring(0, 8).toUpperCase()))
				.andExpect(jsonPath("$.summary.state").value("OPEN"))
				.andExpect(jsonPath("$.reportOrigin").value("CHATBOT"))
				.andExpect(jsonPath("$.episodes[0].milestones[0].kind").value("T0"))
				.andExpect(jsonPath("$.episodes[0].milestones[0].status").value("RECORDED"))
				.andExpect(jsonPath("$.episodes[0].milestones[1].status").value("PENDING"))
				.andExpect(jsonPath("$.episodes[0].milestones[4].kind").value("T4"))
				.andExpect(jsonPath("$.timeline[0].type").value("TICKET_CREATED"))
				.andExpect(jsonPath("$.timeline[0].details.withTicket").value(false))
				.andExpect(jsonPath("$.allowedActions").value(org.hamcrest.Matchers.hasItems("MILESTONE", "EVENT",
						"EVIDENCE", "CLOSE", "ASSIGN_NUMBER")));
		assertThat(jdbc.queryForObject(
				"SELECT details ->> 'withTicket' FROM audit_event WHERE action = 'TICKET_CREATED' AND entity_id = ?",
				String.class, id)).isEqualTo("false");
	}

	@Test
	void itRecordsItsTTimesAndClosesLikeATicket() throws Exception {
		UUID id = wallboxReset();
		backdateT0(id, 10);
		recordMilestoneAt(analyst(), id, "T1", 1).andExpect(status().isOk());
		recordMilestoneAt(analyst(), id, "T2", 2).andExpect(status().isOk());
		recordMilestoneAt(analyst(), id, "T3", 3).andExpect(status().isOk());

		close(analyst(), id, CLOSE).andExpect(status().isOk()).andExpect(jsonPath("$.summary.state").value("CLOSED"))
				.andExpect(jsonPath("$.summary.withTicket").value(false))
				.andExpect(jsonPath("$.episodes[0].milestones[4].status").value("RECORDED"))
				.andExpect(jsonPath("$.allowedActions").value(org.hamcrest.Matchers.hasItems("REOPEN", "ASSIGN_NUMBER")));
		reopen(analyst(), id, "\"reason\":\"El conector volvio a trabarse\"").andExpect(status().isOk())
				.andExpect(jsonPath("$.summary.state").value("OPEN")).andExpect(jsonPath("$.episodes.length()").value(2));
	}

	@Test
	void anOpenCaseOfTheSameElementWarnsWithOrWithoutTicket() throws Exception {
		UUID ticketless = wallboxReset();

		String body = createTicket(analyst(), equipmentBody(Feature010Fixtures.JAC_POINT, "DISCONNECTION", "Sin red"))
				.andExpect(status().isConflict()).andReturn().getResponse().getContentAsString();
		assertThat(JsonPath.<List<String>>read(body, "$.openTickets[*].id")).containsExactly(ticketless.toString());
		assertThat(JsonPath.<List<String>>read(body, "$.openTickets[*].code")).allMatch(code -> code.startsWith("Sin ticket"));
	}

	@Test
	void assigningANumberKeepsTheCaseAndTakesTheNextNumberOnce() throws Exception {
		UUID id = wallboxReset();
		Integer number = nextNumber();
		String t0 = JsonPath.read(get(analyst(), "/tickets/" + id).andReturn().getResponse().getContentAsString(),
				"$.episodes[0].milestones[0].occurredAt");
		long version = versionOf(id);

		post(analyst(), "/tickets/" + id + "/assign-number", "{\"version\":%d}".formatted(version))
				.andExpect(status().isOk()).andExpect(jsonPath("$.summary.id").value(id.toString()))
				.andExpect(jsonPath("$.summary.code").value("TICKET-" + number))
				.andExpect(jsonPath("$.summary.withTicket").value(true))
				.andExpect(jsonPath("$.episodes[0].milestones[0].occurredAt").value(t0))
				.andExpect(jsonPath("$.timeline[?(@.type == 'TICKET_NUMBER_ASSIGNED')]").isNotEmpty())
				.andExpect(jsonPath("$.allowedActions").value(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.hasItem("ASSIGN_NUMBER"))));
		assertThat(nextNumber()).isEqualTo(number + 1);
		assertThat(count("audit_event WHERE action = 'TICKET_NUMBER_ASSIGNED'")).isEqualTo(1);

		// Repetir con la version vieja, o ya con numero, no toma otro.
		assertProblem(post(analyst(), "/tickets/" + id + "/assign-number", "{\"version\":%d}".formatted(version)), 409,
				"TICKET_VERSION_CONFLICT");
		assertProblem(post(analyst(), "/tickets/" + id + "/assign-number",
				"{\"version\":%d}".formatted(versionOf(id))), 409, "TICKET_ALREADY_NUMBERED");
		assertThat(nextNumber()).isEqualTo(number + 1);
	}

	@Test
	void onlyEditorsRegisterWithoutTicketOrAssignANumber() throws Exception {
		UUID id = wallboxReset();
		for (Cookie reader : readOnlyRoles()) {
			createTicket(reader, equipmentBody(UUID.randomUUID(), Feature010Fixtures.NO_MAPS, List.of(),
					"CONNECTOR_STUCK", "Sin permiso", ",\"withTicket\":false")).andExpect(status().isForbidden());
			post(reader, "/tickets/" + id + "/assign-number", "{\"version\":%d}".formatted(versionOf(id)))
					.andExpect(status().isForbidden());
			get(reader, "/tickets/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.allowedActions.length()").value(0));
		}
		post(admin(), "/tickets/" + id + "/assign-number", "{\"version\":%d}".formatted(versionOf(id)))
				.andExpect(status().isOk());
	}
}
