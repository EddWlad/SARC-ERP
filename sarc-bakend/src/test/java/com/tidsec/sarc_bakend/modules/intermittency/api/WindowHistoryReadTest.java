package com.tidsec.sarc_bakend.modules.intermittency.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.support.Feature008Fixtures;

/** Lectura del historial por rol (FR-005): quien no edita solo ve ventanas confirmadas, sin historial ni procedencia. */
class WindowHistoryReadTest extends IntermittencyApiSupport {

	private static final UUID POINT = Feature008Fixtures.BLOCKED;

	@Test
	void aReadOnlyUserSeesTheConfirmedDetailWithoutRevisionsOrProvenance() throws Exception {
		UUID confirmed = insertWindow(POINT, at("08:00"), at("09:00"), "CONFIRMED");
		jdbc.update("UPDATE itm_window SET source = 'XLSX' WHERE id = ?", confirmed);

		for (Role role : new Role[] { Role.GERENTE, Role.SUPERVISOR, Role.ASISTENTE }) {
			get(as(role), "/windows/" + confirmed).andExpect(status().isOk())
					.andExpect(jsonPath("$.window.state").value("CONFIRMED"))
					.andExpect(jsonPath("$.window.durationMinutes").value(60))
					.andExpect(jsonPath("$.window.reviewReasons", hasSize(0)))
					.andExpect(jsonPath("$.revisions").doesNotExist()).andExpect(jsonPath("$.batchId").doesNotExist())
					.andExpect(jsonPath("$.rowNumber").doesNotExist());
		}
	}

	@Test
	void aReadOnlyUserGetsTheSameNotFoundForANonConfirmedWindowAsForAMissingOne() throws Exception {
		UUID open = insertWindow(POINT, at("08:00"), null, "OPEN");
		UUID review = insertWindow(Feature008Fixtures.FREE, at("08:00"), at("13:00"), "REVIEW");
		UUID test = insertWindow(Feature008Fixtures.FREE, at("14:00"), at("14:30"), "TEST");
		UUID annulled = insertWindow(Feature008Fixtures.FREE, at("15:00"), at("15:30"), "ANNULLED");
		String missing = get(as(Role.GERENTE), "/windows/" + UUID.randomUUID()).andExpect(status().isNotFound())
				.andReturn().getResponse().getContentAsString();

		for (UUID id : new UUID[] { open, review, test, annulled }) {
			String body = get(as(Role.GERENTE), "/windows/" + id).andExpect(status().isNotFound()).andReturn()
					.getResponse().getContentAsString();
			assertThat((String) JsonPath.read(body, "$.code")).isEqualTo(JsonPath.read(missing, "$.code"));
			assertThat((String) JsonPath.read(body, "$.detail")).isEqualTo(JsonPath.read(missing, "$.detail"));
		}
	}

	@Test
	void anEditorSeesEveryStateWithItsRevisionsAndProvenance() throws Exception {
		for (String state : new String[] { "OPEN", "REVIEW", "TEST", "ANNULLED" }) {
			String start = switch (state) {
				case "OPEN" -> "08:00";
				case "REVIEW" -> "09:00";
				case "TEST" -> "15:00";
				default -> "16:00";
			};
			String end = state.equals("OPEN") ? null : state.equals("REVIEW") ? at("14:00")
					: at(state.equals("TEST") ? "15:30" : "16:30");
			UUID id = insertWindow(state.equals("OPEN") ? Feature008Fixtures.SECOND_BLOCKED : POINT, at(start), end, state);
			get(analyst(), "/windows/" + id).andExpect(status().isOk())
					.andExpect(jsonPath("$.window.state").value(state)).andExpect(jsonPath("$.revisions", hasSize(1)))
					.andExpect(jsonPath("$.revisions[0].change").value("CREATED"))
					.andExpect(jsonPath("$.currentPointName").value(state.equals("OPEN") ? "QA008 Punto Bloqueado Dos"
							: "QA008 Punto Bloqueado"));
		}
		get(as(Role.ANALISTA, Role.GERENTE), "/windows").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(4));
	}

	@Test
	void theDetailKeepsTheRealStartAndEndAndListsTheDailySlicesOfAMidnightWindow() throws Exception {
		UUID id = insertWindow(POINT, at("2026-10-25", "23:50"), at("2026-10-26", "00:20"), "CONFIRMED");

		for (Role[] roles : new Role[][] { { Role.ANALISTA }, { Role.GERENTE } }) {
			get(as(roles), "/windows/" + id).andExpect(status().isOk())
					.andExpect(jsonPath("$.window.startAt").value("2026-10-26T04:50:00Z"))
					.andExpect(jsonPath("$.window.endAt").value("2026-10-26T05:20:00Z"))
					.andExpect(jsonPath("$.window.durationMinutes").value(30))
					.andExpect(jsonPath("$.dailySlices", hasSize(2)))
					.andExpect(jsonPath("$.dailySlices[0].day").value("2026-10-25"))
					.andExpect(jsonPath("$.dailySlices[0].startTime").value("23:50"))
					.andExpect(jsonPath("$.dailySlices[0].endTime").value("24:00"))
					.andExpect(jsonPath("$.dailySlices[0].minutes").value(10))
					.andExpect(jsonPath("$.dailySlices[0].continuesIntoNextDay").value(true))
					.andExpect(jsonPath("$.dailySlices[1].day").value("2026-10-26"))
					.andExpect(jsonPath("$.dailySlices[1].minutes").value(20))
					.andExpect(jsonPath("$.dailySlices[1].continuesFromPreviousDay").value(true));
		}
	}

	@Test
	void theSlicesOfTheDetailMatchTheDailyReadForTheSameWindow() throws Exception {
		UUID id = insertWindow(POINT, at("2026-10-24", "22:00"), at("2026-10-27", "02:00"), "REVIEW");

		String detail = get(analyst(), "/windows/" + id).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
		String daily = get(analyst(), "/windows/daily?from=2026-10-24&to=2026-10-28").andReturn().getResponse()
				.getContentAsString();

		for (int index = 0; index < 4; index++) {
			assertThat((Integer) JsonPath.read(detail, "$.dailySlices[" + index + "].minutes"))
					.isEqualTo(JsonPath.read(daily, "$.rows[" + index + "].slices[0].minutes"));
			assertThat((String) JsonPath.read(detail, "$.dailySlices[" + index + "].startTime"))
					.isEqualTo(JsonPath.read(daily, "$.rows[" + index + "].slices[0].startTime"));
		}
	}
}
