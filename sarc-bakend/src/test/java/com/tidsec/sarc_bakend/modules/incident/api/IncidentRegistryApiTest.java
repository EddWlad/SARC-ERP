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
import com.tidsec.sarc_bakend.support.Feature010Fixtures;

import jakarta.servlet.http.Cookie;

/**
 * Registro unificado (FR-108 a FR-110, FR-115): tres tickets (dos abiertos y uno cerrado) y tres incidencias sin ticket
 * (dos abiertas y una cerrada). Sin ticket el caso sigue el mismo flujo, asi que tiene estado, prioridad y responsable
 * como cualquier ticket; solo le falta el numero.
 */
class IncidentRegistryApiTest extends IncidentApiSupport {

	private static final String CLOSE = "\"result\":\"RECOVERED\",\"causeKind\":\"CONFIRMED\",\"causeText\":\"Falla del enlace\","
			+ "\"closureChecks\":{\"platformNormal\":\"CONFIRMED\",\"stabilityChecked\":\"CONFIRMED\","
			+ "\"noAffectedUser\":\"CONFIRMED\",\"postTest\":\"NOT_APPLICABLE\"},"
			+ "\"finalEvidenceWaiver\":\"Sin captura disponible\",\"closureCommunicationWaiver\":\"Se aviso por llamada\"";

	private UUID stationTicket;
	private UUID chatbotTicket;
	private UUID closedTicket;
	private UUID wallbox;
	private UUID released;

	@BeforeEach
	void dataset() throws Exception {
		closedTicket = createEquipmentTicket(analyst(), Feature010Fixtures.JAC_POINT, "DISCONNECTION");
		resolveMilestones(closedTicket);
		close(analyst(), closedTicket, CLOSE).andExpect(status().isOk());
		stationTicket = createEquipmentTicket(analyst(), Feature010Fixtures.KIA_STATION, "DISCONNECTION");
		chatbotTicket = createChatbotTicket(analyst());

		wallbox = createTicketlessEquipment(analyst(), Feature010Fixtures.NO_MAPS, "CONNECTOR_STUCK",
				"Reset remoto desde la app Wallbox", "");
		released = createTicketlessEquipment(analyst(), Feature010Fixtures.JAC_POINT, "CONNECTOR_STUCK",
				"Liberacion remota del conector", "");
		resolveMilestones(released);
		close(analyst(), released, CLOSE).andExpect(status().isOk());
		createTicket(analyst(), siteBody("{\"kind\":\"VEHICLE_BARRIER\",\"referenceEquipmentId\":\"%s\"}"
				.formatted(Feature010Fixtures.SITE_REFERENCE), "Barrera reiniciada en sitio", ",\"withTicket\":false"))
				.andExpect(status().isCreated());
	}

	private ResultActions registry(Cookie session, String query) throws Exception {
		return get(session, "/registry" + (query.isEmpty() ? "" : "?" + query)).andExpect(status().isOk());
	}

	private List<String> kinds(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.items[*].kind");
	}

	@Test
	void theThreeFiltersGiveExactTotals() throws Exception {
		registry(analyst(), "").andExpect(jsonPath("$.totalElements").value(6)).andExpect(jsonPath("$.size").value(25));
		registry(analyst(), "record=ALL").andExpect(jsonPath("$.totalElements").value(6));
		assertThat(kinds(registry(analyst(), "record=TICKET").andExpect(jsonPath("$.totalElements").value(3))))
				.containsOnly("TICKET");
		assertThat(kinds(registry(analyst(), "record=TICKETLESS").andExpect(jsonPath("$.totalElements").value(3))))
				.containsOnly("TICKETLESS");
	}

	@Test
	void aTicketlessRowHasNoCodeButTheSameStatePriorityAndResponsibleAsATicket() throws Exception {
		registry(analyst(), "record=TICKETLESS&search=wallbox").andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].id").value(wallbox.toString()))
				.andExpect(jsonPath("$.items[0].code").doesNotExist())
				.andExpect(jsonPath("$.items[0].numberLabel").value(
						"Sin ticket · " + wallbox.toString().substring(0, 8).toUpperCase()))
				.andExpect(jsonPath("$.items[0].state").value("OPEN"))
				.andExpect(jsonPath("$.items[0].stateLabel").value("Abierto"))
				.andExpect(jsonPath("$.items[0].priority").isNotEmpty())
				.andExpect(jsonPath("$.items[0].responsibleName").isNotEmpty());
		registry(analyst(), "record=TICKET&search=TICKET-" + Feature010Fixtures.TEST_START_NUMBER)
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].id").value(closedTicket.toString()))
				.andExpect(jsonPath("$.items[0].numberLabel").value("TICKET-" + Feature010Fixtures.TEST_START_NUMBER));
	}

	@Test
	void filtersByStateApplyToBothKinds() throws Exception {
		registry(analyst(), "state=OPEN").andExpect(jsonPath("$.totalElements").value(4));
		registry(analyst(), "state=CLOSED").andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "record=TICKETLESS&state=CLOSED").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].id").value(released.toString()));
		get(analyst(), "/registry?state=TICKETLESS_RESOLVED").andExpect(status().isBadRequest());
	}

	@Test
	void filtersByNetworkClassTypeEquipmentResponsibleAndText() throws Exception {
		registry(analyst(), "network=KIA").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].id").value(stationTicket.toString()));
		registry(analyst(), "network=JAC").andExpect(jsonPath("$.totalElements").value(3));
		registry(analyst(), "elementClass=CHATBOT_SERVICE").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].id").value(chatbotTicket.toString()));
		registry(analyst(), "incidentType=CONNECTOR_STUCK").andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "equipmentId=" + Feature010Fixtures.JAC_POINT).andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "responsibleId=" + userId(Role.ANALISTA)).andExpect(jsonPath("$.totalElements").value(6))
				.andExpect(jsonPath("$.notice").doesNotExist());
		registry(analyst(), "record=TICKETLESS&condition=PENDING_VALIDATION")
				.andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "search=sin ticket").andExpect(jsonPath("$.totalElements").value(3));
		registry(analyst(), "search=remot").andExpect(jsonPath("$.totalElements").value(2));
		registry(analyst(), "search=100%25").andExpect(jsonPath("$.totalElements").value(0));
	}

	@Test
	void aTicketlessCaseIsFoundByTheReferenceShownOnScreen() throws Exception {
		String shown = "Sin ticket · " + wallbox.toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);

		registry(analyst(), "search=" + shown).andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].id").value(wallbox.toString()))
				.andExpect(jsonPath("$.items[0].numberLabel").value(shown));
		get(analyst(), "/tickets?search=" + wallbox.toString().substring(0, 8)).andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(1))
				.andExpect(jsonPath("$.items[0].id").value(wallbox.toString()));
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
		registry(analyst(), "from=2000-01-01").andExpect(jsonPath("$.totalElements").value(6));
		registry(analyst(), "to=2000-01-01").andExpect(jsonPath("$.totalElements").value(0));
		registry(analyst(), "from=2100-01-01").andExpect(jsonPath("$.totalElements").value(0));
	}

	@Test
	void sortingByCodeLeavesTheTicketlessAtTheEndInBothDirections() throws Exception {
		for (String sort : List.of("CODE&direction=ASC", "CODE&direction=DESC")) {
			List<String> order = kinds(registry(analyst(), "sort=" + sort));
			assertThat(order.subList(0, 3)).as(sort).containsOnly("TICKET");
			assertThat(order.subList(3, 6)).as(sort).containsOnly("TICKETLESS");
		}
		List<String> codes = JsonPath.read(registry(analyst(), "sort=CODE&direction=ASC").andReturn().getResponse()
				.getContentAsString(), "$.items[0:3].numberLabel");
		assertThat(codes).isSorted();
		for (String sort : List.of("STATE", "TYPE", "NETWORK", "PRIORITY", "RESPONSIBLE", "LAST_ACTIVITY",
				"REPORTED_AT")) {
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
	void everyRoleCanReadAndTicketControlListsBothKinds() throws Exception {
		registry(admin(), "").andExpect(jsonPath("$.totalElements").value(6));
		for (Cookie reader : readOnlyRoles()) {
			registry(reader, "").andExpect(jsonPath("$.totalElements").value(6));
		}
		get(analyst(), "/tickets").andExpect(status().isOk()).andExpect(jsonPath("$.total").value(6));
	}
}
