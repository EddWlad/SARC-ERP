package com.tidsec.sarc_bakend.modules.intermittency.api;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.support.Feature008Fixtures;

/** Reparto de las ventanas por los dias que ocupan, con sus limites de dia (US2). */
class WindowDayMidnightApiTest extends IntermittencyApiSupport {

	private static final UUID POINT = Feature008Fixtures.BLOCKED;

	@Test
	void aWindowCrossingMidnightAppearsWith10And20MinutesOnItsTwoDays() throws Exception {
		UUID id = insertWindow(POINT, at("2026-10-25", "23:50"), at("2026-10-26", "00:20"), "CONFIRMED");

		get(analyst(), "/windows/daily?from=2026-10-25&to=2026-10-27").andExpect(status().isOk())
				.andExpect(jsonPath("$.rows", hasSize(2))).andExpect(jsonPath("$.rows[0].day").value("2026-10-25"))
				.andExpect(jsonPath("$.rows[0].slices[0].startTime").value("23:50"))
				.andExpect(jsonPath("$.rows[0].slices[0].endTime").value("24:00"))
				.andExpect(jsonPath("$.rows[0].slices[0].minutes").value(10))
				.andExpect(jsonPath("$.rows[0].slices[0].continuesIntoNextDay").value(true))
				.andExpect(jsonPath("$.rows[0].slices[0].continuesFromPreviousDay").value(false))
				.andExpect(jsonPath("$.rows[0].confirmedMinutes").value(10))
				.andExpect(jsonPath("$.rows[1].day").value("2026-10-26"))
				.andExpect(jsonPath("$.rows[1].slices[0].startTime").value("00:00"))
				.andExpect(jsonPath("$.rows[1].slices[0].endTime").value("00:20"))
				.andExpect(jsonPath("$.rows[1].slices[0].minutes").value(20))
				.andExpect(jsonPath("$.rows[1].slices[0].continuesFromPreviousDay").value(true))
				.andExpect(jsonPath("$.rows[1].slices[0].continuesIntoNextDay").value(false))
				.andExpect(jsonPath("$.rows[1].confirmedMinutes").value(20))
				// Es una sola ventana: los dos tramos comparten identidad.
				.andExpect(jsonPath("$.rows[0].slices[0].windowId").value(id.toString()))
				.andExpect(jsonPath("$.rows[1].slices[0].windowId").value(id.toString()));
	}

	@Test
	void filteringOnlyTheSecondDayShowsItsTwentyMinutesAndNoRowForTheFirst() throws Exception {
		insertWindow(POINT, at("2026-10-25", "23:50"), at("2026-10-26", "00:20"), "CONFIRMED");

		get(analyst(), "/windows/daily?from=2026-10-26&to=2026-10-27").andExpect(jsonPath("$.rows", hasSize(1)))
				.andExpect(jsonPath("$.rows[0].day").value("2026-10-26"))
				.andExpect(jsonPath("$.rows[0].slices[0].minutes").value(20))
				.andExpect(jsonPath("$.rows[0].slices[0].continuesFromPreviousDay").value(true));
	}

	@Test
	void filteringOnlyTheFirstDayShowsItsTenMinutesAndNoRowForTheSecond() throws Exception {
		insertWindow(POINT, at("2026-10-25", "23:50"), at("2026-10-26", "00:20"), "CONFIRMED");

		get(analyst(), "/windows/daily?from=2026-10-25&to=2026-10-26").andExpect(jsonPath("$.rows", hasSize(1)))
				.andExpect(jsonPath("$.rows[0].day").value("2026-10-25"))
				.andExpect(jsonPath("$.rows[0].slices[0].minutes").value(10))
				.andExpect(jsonPath("$.rows[0].slices[0].continuesIntoNextDay").value(true));
	}

	@Test
	void aWindowEndingExactlyAtMidnightHasNoRowTheNextDayAndNoContinuesMark() throws Exception {
		insertWindow(POINT, at("2026-10-25", "23:00"), at("2026-10-26", "00:00"), "CONFIRMED");

		get(analyst(), "/windows/daily?from=2026-10-25&to=2026-10-27").andExpect(jsonPath("$.rows", hasSize(1)))
				.andExpect(jsonPath("$.rows[0].slices[0].startTime").value("23:00"))
				.andExpect(jsonPath("$.rows[0].slices[0].endTime").value("24:00"))
				.andExpect(jsonPath("$.rows[0].slices[0].minutes").value(60))
				.andExpect(jsonPath("$.rows[0].slices[0].continuesIntoNextDay").value(false));
	}

	@Test
	void aThreeDayWindowHasFullIntermediateDaysAndTheSliceMinutesAddUpToItsDuration() throws Exception {
		insertWindow(POINT, at("2026-10-24", "22:00"), at("2026-10-27", "02:00"), "REVIEW");

		get(analyst(), "/windows/daily?from=2026-10-24&to=2026-10-28").andExpect(jsonPath("$.rows", hasSize(4)))
				.andExpect(jsonPath("$.rows[0].slices[0].minutes").value(120))
				.andExpect(jsonPath("$.rows[1].slices[0].minutes").value(1440))
				.andExpect(jsonPath("$.rows[1].slices[0].startTime").value("00:00"))
				.andExpect(jsonPath("$.rows[1].slices[0].endTime").value("24:00"))
				.andExpect(jsonPath("$.rows[2].slices[0].minutes").value(1440))
				.andExpect(jsonPath("$.rows[3].slices[0].minutes").value(120));
		get(analyst(), "/windows/daily?from=2026-10-26&to=2026-10-27").andExpect(jsonPath("$.rows", hasSize(1)))
				.andExpect(jsonPath("$.rows[0].slices[0].minutes").value(1440));
	}

	@Test
	void nonConfirmedSlicesKeepTheirStateAndNeverAddToTheConfirmedTotal() throws Exception {
		insertWindow(POINT, at("2026-10-25", "23:50"), at("2026-10-26", "04:30"), "REVIEW");

		get(analyst(), "/windows/daily?from=2026-10-25&to=2026-10-27").andExpect(jsonPath("$.rows", hasSize(2)))
				.andExpect(jsonPath("$.rows[0].slices[0].state").value("REVIEW"))
				.andExpect(jsonPath("$.rows[0].confirmedMinutes").value(0))
				.andExpect(jsonPath("$.rows[0].confirmedText").value("0:00"))
				.andExpect(jsonPath("$.rows[1].slices[0].state").value("REVIEW"))
				.andExpect(jsonPath("$.rows[1].confirmedMinutes").value(0));
	}

	@Test
	void anOpenWindowRunsUpToTheCutOffDayWithThePendingCloseOnlyOnThatDay() throws Exception {
		LocalDate today = LocalDate.now(ZoneId.of("America/Guayaquil"));
		LocalDate start = today.minusDays(2);
		insertWindow(POINT, at(start.toString(), "18:00"), null, "OPEN");

		get(analyst(), "/windows/daily?from=" + start + "&to=" + today.plusDays(1)).andExpect(status().isOk())
				.andExpect(jsonPath("$.rows", hasSize(3)))
				.andExpect(jsonPath("$.rows[0].slices[0].endTime").value("24:00"))
				.andExpect(jsonPath("$.rows[0].slices[0].provisional").value(true))
				.andExpect(jsonPath("$.rows[0].slices[0].pendingClose").value(false))
				.andExpect(jsonPath("$.rows[1].slices[0].minutes").value(1440))
				.andExpect(jsonPath("$.rows[2].day").value(today.toString()))
				.andExpect(jsonPath("$.rows[2].slices[0].pendingClose").value(true))
				.andExpect(jsonPath("$.rows[2].slices[0].endTime").doesNotExist())
				.andExpect(jsonPath("$.rows[2].slices[0].provisional").value(true))
				.andExpect(jsonPath("$.rows[2].confirmedMinutes").value(0));
	}

	@Test
	void aFilterEndingBeforeTheCutOffDayLeavesTheLastSliceContinuingWithoutPendingClose() throws Exception {
		LocalDate today = LocalDate.now(ZoneId.of("America/Guayaquil"));
		LocalDate start = today.minusDays(2);
		insertWindow(POINT, at(start.toString(), "18:00"), null, "OPEN");

		get(analyst(), "/windows/daily?from=" + start + "&to=" + today).andExpect(jsonPath("$.rows", hasSize(2)))
				.andExpect(jsonPath("$.rows[1].slices[0].endTime").value("24:00"))
				.andExpect(jsonPath("$.rows[1].slices[0].continuesIntoNextDay").value(true))
				.andExpect(jsonPath("$.rows[1].slices[0].pendingClose").value(false));
	}

	@Test
	void anOpenWindowThatStartedBeforeTheFilterShowsItsFirstDayFromMidnight() throws Exception {
		LocalDate today = LocalDate.now(ZoneId.of("America/Guayaquil"));
		insertWindow(POINT, at(today.minusDays(3).toString(), "10:00"), null, "OPEN");

		get(analyst(), "/windows/daily?from=" + today.minusDays(1) + "&to=" + today).andExpect(jsonPath("$.rows", hasSize(1)))
				.andExpect(jsonPath("$.rows[0].slices[0].startTime").value("00:00"))
				.andExpect(jsonPath("$.rows[0].slices[0].continuesFromPreviousDay").value(true));
	}
}
