package com.tidsec.sarc_bakend.modules.incident.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.modules.incident.support.IncidentApiSupport;
import com.tidsec.sarc_bakend.modules.incident.support.TicketlessFixtures;
import com.tidsec.sarc_bakend.support.Feature010Fixtures;

import jakarta.servlet.http.Cookie;

/**
 * Registro unificado (FR-108 a FR-110, FR-113, FR-115, escenarios A10 a A12 y A15): tres tickets (dos abiertos y uno
 * cerrado) y tres incidencias sin ticket (dos resueltas y una sin accion requerida).
 */
class IncidentRegistryApiTest extends IncidentApiSupport {

	private static final String CHECKS = "\"closureChecks\":{\"platformNormal\":\"CONFIRMED\",\"stabilityChecked\":\"CONFIRMED\","
			+ "\"noAffectedUser\":\"CONFIRMED\",\"postTest\":\"NOT_APPLICABLE\"}";
	private static final String WAIVERS = "\"finalEvidenceWaiver\":\"Sin captura disponible\","
			+ "\"closureCommunicationWaiver\":\"Se aviso por llamada\"";
	private static final String RESULT = "\"result\":\"RECOVERED\",\"causeKind\":\"CONFIRMED\",\"causeText\":\"Falla del enlace\"";

	private UUID stationReleased;
	private UUID wallbox;
	private UUID noAction;
	private UUID stationTicket;
	private UUID chatbotTicket;
	private UUID closedTicket;

	@BeforeEach
	void dataset() throws Exception {
		stationReleased = register(TicketlessFixtures.stationConnectorReleased(UUID.randomUUID()));
		wallbox = register(TicketlessFixtures.wallboxLoadStopped(UUID.randomUUID()));
		noAction = register(TicketlessFixtures.noActionRequired(UUID.randomUUID()));
		stationTicket = createEquipmentTicket(analyst(), Feature010Fixtures.KIA_STATION, "DISCONNECTION");
		chatbotTicket = createChatbotTicket(analyst());
		closedTicket = createEquipmentTicket(analyst(), Feature010Fixtures.JAC_POINT, "DISCONNECTION");
		resolveMilestones(closedTicket);
		close(analyst(), closedTicket, RESULT + "," + CHECKS + "," + WAIVERS).andExpect(status().isOk());
	}

	private UUID register(String body) throws Exception {
		return UUID.fromString(JsonPath.read(post(analyst(), "/ticketless", body).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id"));
	}

	private long incidentVersion(UUID id) {
		return jdbc.queryForObject("SELECT version FROM inc_ticketless_incident WHERE id = ?", Long.class, id);
	}

	private ResultActions registry(Cookie session, String query) throws Exception {
		return get(session, "/registry" + (query.isEmpty() ? "" : "?" + query)).andExpect(status().isOk());
	}

	private List<String> kinds(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.items[*].kind");
	}

	private List<String> ids(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.items[*].id");
	}

	@Test
	void theThreeFiltersGiveExactTotals() throws Exception {
		registry(analyst(), "").andExpect(jsonPath("$.totalElements").value(6)).andExpect(jsonPath("$.size").value(25));
		registry(analyst(), "record=ALL").andExpect(jsonPath("$.totalElements").value(6));
		ResultActions tickets = registry(analyst(), "record=TICKET").andExpect(jsonPath("$.totalElements").value(3));
		assertThat(kinds(tickets)).containsOnly("TICKET");
		ResultActions withoutTicket = registry(analyst(), "record=TICKETLESS")
				.andExpect(jsonPath("$.totalElements").value(3));
		assertThat(kinds(withoutTicket)).containsOnly("TICKETLESS");
	}

	@Test
	void eachRowShowsItsNumberOrSinTicketAndItsState() throws Exception {
		registry(analyst(), "record=TICKETLESS&search=Liberacion").andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].id").value(stationReleased.toString()))
				.andExpect(jsonPath("$.items[0].code").doesNotExist())
				.andExpect(jsonPath("$.items[0].numberLabel").value("Sin ticket"))
				.andExpect(jsonPath("$.items[0].state").value("TICKETLESS_RESOLVED"))
				.andExpect(jsonPath("$.items[0].stateLabel").value("Sin ticket · Resuelta"))
				.andExpect(jsonPath("$.items[0].priority").doesNotExist())
				.andExpect(jsonPath("$.items[0].responsibleName").doesNotExist());
		registry(analyst(), "record=TICKET&search=TICKET-" + Feature010Fixtures.TEST_START_NUMBER)
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].id").value(stationTicket.toString()))
				.andExpect(jsonPath("$.items[0].numberLabel").value("TICKET-" + Feature010Fixtures.TEST_START_NUMBER))
				.andExpect(jsonPath("$.items[0].state").value("OPEN"))
				.andExpect(jsonPath("$.items[0].stateLabel").value("Abierto"))
				.andExpect(jsonPath("$.items[0].responsibleName").isNotEmpty());
	}

	@Test
	void filtersByEachState() throws Exception {
		registry(analyst(), "state=OPEN").andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "state=CLOSED").andExpect(jsonPath("$.totalElements").value(1));
		registry(analyst(), "state=TICKETLESS_RESOLVED").andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "state=TICKETLESS_NO_ACTION").andExpect(jsonPath("$.totalElements").value(1));
		registry(analyst(), "state=OPEN,TICKETLESS_NO_ACTION").andExpect(jsonPath("$.totalElements").value(3));
		registry(analyst(), "record=TICKETLESS&state=OPEN").andExpect(jsonPath("$.totalElements").value(0));
	}

	@Test
	void annulledOnesAreOnlyForEditors() throws Exception {
		post(analyst(), "/ticketless/" + wallbox + "/annul",
				"{\"version\":%d,\"reason\":\"Duplicada\"}".formatted(incidentVersion(wallbox)))
				.andExpect(status().isOk());

		registry(analyst(), "").andExpect(jsonPath("$.totalElements").value(6));
		registry(analyst(), "state=ANNULLED").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].stateLabel").value("Anulada"));
		registry(admin(), "state=ANNULLED").andExpect(jsonPath("$.totalElements").value(1));
		for (Cookie reader : readOnlyRoles()) {
			registry(reader, "").andExpect(jsonPath("$.totalElements").value(5));
			registry(reader, "state=ANNULLED").andExpect(jsonPath("$.totalElements").value(0));
			assertThat(ids(registry(reader, ""))).doesNotContain(wallbox.toString());
		}
	}

	@Test
	void aConvertedIncidentAppearsOnlyAsItsTicketAndTheListKeepsItsSize() throws Exception {
		// Hay un ticket abierto de la estacion: la apertura lleva su motivo para continuar.
		String body = post(analyst(), "/ticketless/" + noAction + "/open-ticket",
				"{\"clientRequestId\":\"%s\",\"version\":%d,\"duplicateOverrideReason\":\"Se revisa de nuevo\"}"
						.formatted(UUID.randomUUID(), incidentVersion(noAction)))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		String ticketId = JsonPath.read(body, "$.summary.id");

		registry(analyst(), "").andExpect(jsonPath("$.totalElements").value(6));
		registry(analyst(), "record=TICKETLESS").andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "record=TICKET").andExpect(jsonPath("$.totalElements").value(4));
		assertThat(ids(registry(analyst(), ""))).contains(ticketId).doesNotContain(noAction.toString());
	}

	@Test
	void filtersByNetworkClassTypeEquipmentAndText() throws Exception {
		registry(analyst(), "network=KIA").andExpect(jsonPath("$.totalElements").value(3));
		registry(analyst(), "network=JAC").andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "network=NONE").andExpect(jsonPath("$.totalElements").value(1));
		registry(analyst(), "elementClass=CHATBOT_SERVICE").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].id").value(chatbotTicket.toString()));
		registry(analyst(), "incidentType=CONNECTOR_STUCK").andExpect(jsonPath("$.totalElements").value(3));
		registry(analyst(), "incidentType=CONNECTOR_STUCK&record=TICKETLESS")
				.andExpect(jsonPath("$.totalElements").value(3));
		registry(analyst(), "equipmentId=" + Feature010Fixtures.JAC_POINT)
				.andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "search=duda").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].id").value(noAction.toString()));
		registry(analyst(), "search=remota").andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "search=zzz-no-existe").andExpect(jsonPath("$.totalElements").value(0));
		registry(analyst(), "search=100%25").andExpect(jsonPath("$.totalElements").value(0));
	}

	@Test
	void ticketOnlyFiltersLeaveOutTheTicketlessOnesAndSaySo() throws Exception {
		UUID author = userId(Role.ANALISTA);

		ResultActions byResponsible = registry(analyst(), "responsibleId=" + author)
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.notice").value("Las incidencias sin ticket no tienen prioridad ni responsable"));
		assertThat(kinds(byResponsible)).containsOnly("TICKET");
		registry(analyst(), "record=TICKETLESS&responsibleId=" + author).andExpect(jsonPath("$.totalElements").value(0))
				.andExpect(jsonPath("$.notice").isNotEmpty());
		registry(analyst(), "record=TICKET&responsibleId=" + author).andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.notice").doesNotExist());
		registry(analyst(), "").andExpect(jsonPath("$.notice").doesNotExist());
		registry(analyst(), "priority=CRITICAL&condition=PENDING_VALIDATION").andExpect(jsonPath("$.notice").isNotEmpty());
		registry(analyst(), "condition=PENDING_VALIDATION").andExpect(jsonPath("$.notice").isNotEmpty());
	}

	@Test
	void aCodeBeforeTheStartNumberSaysItBelongsToThePreviousSequence() throws Exception {
		registry(analyst(), "search=TICKET-0001").andExpect(jsonPath("$.totalElements").value(0))
				.andExpect(jsonPath("$.notice").value("TICKET_BEFORE_START"));
		registry(analyst(), "search=TICKET-" + Feature010Fixtures.TEST_START_NUMBER)
				.andExpect(jsonPath("$.notice").doesNotExist());
	}

	@Test
	void datesUseTheNoticeTimeWithAnExclusiveEnd() throws Exception {
		ResultActions onlyTicketless = registry(analyst(), "from=2026-11-30&to=2026-12-01")
				.andExpect(jsonPath("$.totalElements").value(3));
		assertThat(kinds(onlyTicketless)).containsOnly("TICKETLESS");
		registry(analyst(), "to=2026-11-30").andExpect(jsonPath("$.totalElements").value(0));
		registry(analyst(), "from=2026-11-29&to=2026-11-30").andExpect(jsonPath("$.totalElements").value(0));
		registry(analyst(), "from=2100-01-01").andExpect(jsonPath("$.totalElements").value(0));
	}

	@Test
	void theDefaultOrderIsTheNoticeTimeNewestFirstAndCodeAndPriorityLeaveTheTicketlessAtTheEnd() throws Exception {
		List<String> newest = kinds(registry(analyst(), ""));
		assertThat(newest.subList(0, 3)).containsOnly("TICKET");

		for (String sort : List.of("CODE&direction=ASC", "CODE&direction=DESC", "PRIORITY&direction=ASC",
				"PRIORITY&direction=DESC", "RESPONSIBLE&direction=ASC")) {
			List<String> order = kinds(registry(analyst(), "sort=" + sort));
			assertThat(order.subList(0, 3)).as(sort).containsOnly("TICKET");
			assertThat(order.subList(3, 6)).as(sort).containsOnly("TICKETLESS");
		}
		ResultActions ascending = registry(analyst(), "sort=CODE&direction=ASC");
		List<String> codes = JsonPath.read(ascending.andReturn().getResponse().getContentAsString(),
				"$.items[0:3].numberLabel");
		assertThat(codes).isSorted();
		for (String sort : List.of("STATE", "TYPE", "NETWORK", "LAST_ACTIVITY", "REPORTED_AT")) {
			registry(analyst(), "sort=" + sort).andExpect(jsonPath("$.totalElements").value(6));
		}
	}

	@Test
	void paginatesWithAHundredAsTheLimit() throws Exception {
		registry(analyst(), "size=2&page=1").andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.totalElements").value(6))
				.andExpect(jsonPath("$.totalPages").value(3));
		registry(analyst(), "size=2&page=3").andExpect(jsonPath("$.items.length()").value(0));
		get(analyst(), "/registry?size=101").andExpect(status().isBadRequest());
		get(analyst(), "/registry?sort=UNKNOWN").andExpect(status().isBadRequest());
		get(analyst(), "/registry?record=OTHER").andExpect(status().isBadRequest());
		registry(analyst(), "size=100").andExpect(jsonPath("$.size").value(100));
	}

	@Test
	void everyRoleCanReadAndTicketControlStaysOnlyForTickets() throws Exception {
		registry(admin(), "").andExpect(jsonPath("$.totalElements").value(6));
		for (Cookie reader : readOnlyRoles()) {
			registry(reader, "").andExpect(jsonPath("$.totalElements").value(6));
		}
		// FR-115: el listado de tickets de 010 sigue siendo solo de tickets.
		get(analyst(), "/tickets").andExpect(status().isOk()).andExpect(jsonPath("$.total").value(3));
	}
}
