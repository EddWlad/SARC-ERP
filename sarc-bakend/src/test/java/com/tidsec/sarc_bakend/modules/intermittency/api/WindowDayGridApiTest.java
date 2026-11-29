package com.tidsec.sarc_bakend.modules.intermittency.api;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.support.Feature008Fixtures;

/** Lectura de ventanas por dia y punto: una fila por grupo, sin tope de pares, paginada por grupos (US1). */
class WindowDayGridApiTest extends IntermittencyApiSupport {

	private static final UUID POINT = Feature008Fixtures.BLOCKED;

	private void windowsOfFiveMinutes(UUID point, String day, int count) {
		for (int index = 0; index < count; index++) {
			String start = String.format("%02d:00", 5 + index);
			String end = String.format("%02d:05", 5 + index);
			insertWindow(point, at(day, start), at(day, end), "CONFIRMED");
		}
	}

	@Test
	void oneRowPerDayAndPointWithSevenAndTwelvePairsAndNoCapOfFive() throws Exception {
		windowsOfFiveMinutes(POINT, DAY, 7);
		windowsOfFiveMinutes(Feature008Fixtures.FREE, DAY, 12);
		insertWindow(Feature008Fixtures.SECOND_BLOCKED, at("08:00"), at("08:30"), "CONFIRMED");

		get(analyst(), "/windows/daily?from=2026-10-15&to=2026-10-16").andExpect(status().isOk())
				.andExpect(jsonPath("$.rows", hasSize(3))).andExpect(jsonPath("$.totalGroups").value(3))
				.andExpect(jsonPath("$.pairCount").value(12))
				.andExpect(jsonPath("$.rows[0].code").value(Feature008Fixtures.BLOCKED_CODE))
				.andExpect(jsonPath("$.rows[0].name").value("QA008 Punto Bloqueado"))
				.andExpect(jsonPath("$.rows[0].slices", hasSize(7)))
				.andExpect(jsonPath("$.rows[0].slices[0].pair").value(1))
				.andExpect(jsonPath("$.rows[0].slices[6].pair").value(7))
				.andExpect(jsonPath("$.rows[0].confirmedMinutes").value(35))
				.andExpect(jsonPath("$.rows[0].confirmedText").value("0:35"))
				.andExpect(jsonPath("$.rows[1].slices", hasSize(1)))
				.andExpect(jsonPath("$.rows[1].confirmedText").value("0:30"))
				.andExpect(jsonPath("$.rows[2].slices", hasSize(12)))
				.andExpect(jsonPath("$.rows[2].confirmedMinutes").value(60));
	}

	@Test
	void slicesAreInChronologicalOrderWithTheirClockTimes() throws Exception {
		insertWindow(POINT, at("10:00"), at("10:10"), "CONFIRMED");
		insertWindow(POINT, at("08:00"), at("08:30"), "CONFIRMED");

		get(analyst(), "/windows/daily?from=2026-10-15&to=2026-10-16").andExpect(status().isOk())
				.andExpect(jsonPath("$.rows[0].slices[0].startTime").value("08:00"))
				.andExpect(jsonPath("$.rows[0].slices[0].endTime").value("08:30"))
				.andExpect(jsonPath("$.rows[0].slices[0].minutes").value(30))
				.andExpect(jsonPath("$.rows[0].slices[1].startTime").value("10:00"))
				.andExpect(jsonPath("$.rows[0].slices[1].state").value("CONFIRMED"))
				.andExpect(jsonPath("$.rows[0].slices[1].provisional").value(false));
	}

	@Test
	void theRowShowsTheCurrentNameAndCodeOfInactiveDeletedAndCodelessPoints() throws Exception {
		insertWindow(Feature008Fixtures.INACTIVE, at("08:00"), at("08:10"), "CONFIRMED");
		insertWindow(Feature008Fixtures.DELETED, at("09:00"), at("09:10"), "CONFIRMED");
		insertWindow(Feature008Fixtures.FREE_WITHOUT_CODE, at("10:00"), at("10:10"), "CONFIRMED");

		get(analyst(), "/windows/daily?from=2026-10-15&to=2026-10-16").andExpect(status().isOk())
				.andExpect(jsonPath("$.rows", hasSize(3)))
				.andExpect(jsonPath("$.rows[?(@.name == 'QA008 Punto Inactivo')].code")
						.value(Feature008Fixtures.INACTIVE_CODE))
				.andExpect(jsonPath("$.rows[?(@.name == 'QA008 Punto Eliminado')].code")
						.value(Feature008Fixtures.DELETED_CODE))
				.andExpect(jsonPath("$.rows[2].name").value("QA008 Punto Libre Sin Codigo"))
				.andExpect(jsonPath("$.rows[2].code").doesNotExist());
	}

	@Test
	void paginatesWholeGroupsAndTheTotalCountsGroupsNotWindows() throws Exception {
		for (int day = 1; day <= 25; day++) {
			windowsOfFiveMinutes(POINT, LocalDate.of(2026, 10, day).toString(), 2);
		}

		get(analyst(), "/windows/daily?from=2026-10-01&to=2026-11-01&size=10&page=0").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalGroups").value(25)).andExpect(jsonPath("$.totalPages").value(3))
				.andExpect(jsonPath("$.rows", hasSize(10))).andExpect(jsonPath("$.rows[0].day").value("2026-10-01"))
				.andExpect(jsonPath("$.rows[0].slices", hasSize(2))).andExpect(jsonPath("$.pairCount").value(2));
		get(analyst(), "/windows/daily?from=2026-10-01&to=2026-11-01&size=10&page=2")
				.andExpect(jsonPath("$.rows", hasSize(5))).andExpect(jsonPath("$.rows[0].day").value("2026-10-21"))
				.andExpect(jsonPath("$.rows[4].day").value("2026-10-25"));
		get(analyst(), "/windows/daily?from=2026-10-01&to=2026-11-01&size=10&page=3")
				.andExpect(jsonPath("$.rows", hasSize(0))).andExpect(jsonPath("$.totalGroups").value(25));
	}

	@Test
	void filtersByPointAndByDayOfTheSliceAndEchoesTheRangeCutOffStatesAndZone() throws Exception {
		insertWindow(POINT, at("08:00"), at("08:30"), "CONFIRMED");
		insertWindow(Feature008Fixtures.FREE, at("08:00"), at("08:30"), "CONFIRMED");
		insertWindow(POINT, at("2026-10-16", "08:00"), at("2026-10-16", "08:30"), "CONFIRMED");

		get(analyst(), "/windows/daily?from=2026-10-15&to=2026-10-16&equipmentIds=" + POINT).andExpect(status().isOk())
				.andExpect(jsonPath("$.rows", hasSize(1))).andExpect(jsonPath("$.rows[0].day").value("2026-10-15"))
				.andExpect(jsonPath("$.from").value("2026-10-15")).andExpect(jsonPath("$.to").value("2026-10-16"))
				.andExpect(jsonPath("$.timeZone").value("America/Guayaquil")).andExpect(jsonPath("$.cutOff").isString())
				.andExpect(jsonPath("$.appliedStates", hasSize(5)));
		get(analyst(), "/windows/daily?from=2026-10-16&to=2026-10-17").andExpect(jsonPath("$.rows", hasSize(1)))
				.andExpect(jsonPath("$.rows[0].day").value("2026-10-16"));
	}

	@Test
	void anOmittedFromHasNoLowerLimitAndAnOmittedToReachesTheCutOffDay() throws Exception {
		insertWindow(POINT, at("2020-01-02", "08:00"), at("2020-01-02", "08:30"), "CONFIRMED");
		insertWindow(POINT, at("2026-10-15", "08:00"), at("2026-10-15", "08:30"), "CONFIRMED");

		get(analyst(), "/windows/daily").andExpect(status().isOk()).andExpect(jsonPath("$.rows", hasSize(2)))
				.andExpect(jsonPath("$.from").value("2020-01-02"));
	}

	@Test
	void anEditorWithoutStatesSeesEveryStateIncludingAnnulledAndWithStatesOnlyThose() throws Exception {
		insertWindow(POINT, at("09:00"), at("09:20"), "CONFIRMED");
		insertWindow(POINT, at("13:00"), at("17:30"), "REVIEW");
		insertWindow(POINT, at("18:00"), at("18:10"), "TEST");
		insertWindow(POINT, at("19:00"), at("19:05"), "ANNULLED");

		get(analyst(), "/windows/daily?from=2026-10-15&to=2026-10-16")
				.andExpect(jsonPath("$.rows[0].slices", hasSize(4)))
				.andExpect(jsonPath("$.rows[0].slices[3].state").value("ANNULLED"))
				.andExpect(jsonPath("$.rows[0].confirmedMinutes").value(20));
		get(analyst(), "/windows/daily?from=2026-10-15&to=2026-10-16&states=CONFIRMED&states=REVIEW")
				.andExpect(jsonPath("$.rows[0].slices", hasSize(2)))
				.andExpect(jsonPath("$.appliedStates", hasSize(2)));
	}

	@Test
	void itNeverExposesReviewReasonsJustificationsRevisionsOrBatchProvenance() throws Exception {
		insertWindow(POINT, at("13:00"), at("17:30"), "REVIEW");

		get(analyst(), "/windows/daily?from=2026-10-15&to=2026-10-16").andExpect(status().isOk())
				.andExpect(jsonPath("$.rows[0].slices[0].reviewReasons").doesNotExist())
				.andExpect(jsonPath("$.rows[0].slices[0].revisions").doesNotExist())
				.andExpect(jsonPath("$.rows[0].slices[0].batchId").doesNotExist());
	}

	@Test
	void rejectsAnEmptyRangeAFilterBeyondTheLimitsAndAnonymousCalls() throws Exception {
		assertProblem(get(analyst(), "/windows/daily?from=2026-10-16&to=2026-10-16"), 422, "PERIOD_INVALID");
		assertProblem(get(analyst(), "/windows/daily?from=2026-10-17&to=2026-10-16"), 422, "PERIOD_INVALID");
		get(analyst(), "/windows/daily?size=0").andExpect(status().isBadRequest());
		get(analyst(), "/windows/daily?size=101").andExpect(status().isBadRequest());
		get(analyst(), "/windows/daily?page=-1").andExpect(status().isBadRequest());
		StringBuilder many = new StringBuilder("/windows/daily?");
		for (int index = 0; index < 201; index++) {
			many.append("equipmentIds=").append(UUID.randomUUID()).append('&');
		}
		get(analyst(), many.toString()).andExpect(status().isBadRequest());
		mvc.perform(MockMvcRequestBuilders.get(BASE + "/windows/daily")).andExpect(status().isUnauthorized());
	}

	@Test
	void readOnlyRolesReceiveOnlyConfirmedSlicesWhateverTheyAsk() throws Exception {
		insertWindow(POINT, at("09:00"), at("09:20"), "CONFIRMED");
		insertWindow(POINT, at("13:00"), at("17:30"), "REVIEW");
		insertWindow(Feature008Fixtures.FREE, at("08:00"), at("08:10"), "TEST");

		for (Role role : new Role[] { Role.GERENTE, Role.SUPERVISOR, Role.ASISTENTE }) {
			get(as(role), "/windows/daily?from=2026-10-15&to=2026-10-16&states=REVIEW&states=TEST")
					.andExpect(status().isOk()).andExpect(jsonPath("$.rows", hasSize(1)))
					.andExpect(jsonPath("$.rows[0].slices", hasSize(1)))
					.andExpect(jsonPath("$.rows[0].slices[0].state").value("CONFIRMED"))
					.andExpect(jsonPath("$.appliedStates", hasSize(1)));
		}
	}
}
