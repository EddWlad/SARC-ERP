package com.tidsec.sarc_bakend.modules.uptime.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;

/** El bloque «Informe semanal oficial» de {@code GET /summary} (FR-129 a FR-134). */
class WeeklyOfficialSummaryApiTest extends UptimeApiSupport {

	private static final String SUMMARY = "/api/v1/uptime/summary";

	@Autowired
	Clock clock;

	@Autowired
	OperatingZone zone;

	@BeforeEach
	@AfterEach
	void cleanRecognition() {
		jdbc.update("DELETE FROM upt_weekly_recognition_entry");
		jdbc.update("DELETE FROM upt_weekly_recognition_run");
	}

	private void enableRecognition() {
		jdbc.update("""
				INSERT INTO upt_weekly_recognition_run (id, policy_version, request_key, status, created_at, updated_at)
				VALUES (gen_random_uuid(), '012-WEEKLY-1', 'clave-qa', 'COMPLETED', now(), now())
				""");
	}

	private LocalDate lastClosedMonday() {
		LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
		return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
	}

	/** Una lectura de solo semana con el porcentaje que informo Enerlink, validada o pendiente. */
	private void report(UUID connector, LocalDate week, String percent, boolean validated) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
				    effective_revision, period_precision, reference_week, reference_period_type, created_at,
				    updated_at, version)
				VALUES (?, ?, ?, 'ENERLINK', 'America/Guayaquil', 1, ?, 'REFERENCE_WEEK', ?::date, 'ROLLING_7D',
				    now(), now(), 0)
				""", id, connector, Feature005Fixtures.JAC_STATION, validated ? 1 : null, week.toString());
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    available_minutes, fault_minutes, offline_minutes, reported_percent, review_state, observations,
				    origin, equipment_label, connector_type_label, entered_at, validated_at, uptime_basis)
				VALUES (gen_random_uuid(), ?, 1, 'MEASURED', 'ROLLING_7D', 9815, 0, 234, ?::numeric, ?, '[]', 'FILE',
				    'Equipo', 'CCS2', now(), CASE WHEN ? THEN now() END, 'REPORTED_PERCENT')
				""", id, percent, validated ? "VALIDATED" : "PENDING", validated);
	}

	/** La misma semana capturada con horario real: otra lectura del mismo par, que termina un dia despues. */
	private void capture(UUID connector, LocalDate week, String percent) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
				    effective_revision, period_precision, reference_week, reference_period_type, period_start,
				    period_end, created_at, updated_at, version)
				VALUES (?, ?, ?, 'ENERLINK', 'America/Guayaquil', 1, 1, 'KNOWN_RANGE', ?::date, 'ROLLING_7D',
				    ?::timestamptz, ?::timestamptz, now(), now(), 0)
				""", id, connector, Feature005Fixtures.JAC_STATION, week.toString(), week.plusDays(1) + "T08:00:00-05:00",
				week.plusDays(8) + "T08:00:00-05:00");
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    available_minutes, fault_minutes, offline_minutes, reported_percent, review_state, observations,
				    origin, equipment_label, connector_type_label, entered_at, validated_at, uptime_basis)
				VALUES (gen_random_uuid(), ?, 1, 'MEASURED', 'ROLLING_7D', 9815, 0, 234, ?::numeric, 'VALIDATED', '[]',
				    'MANUAL', 'Equipo', 'CCS2', now(), now(), 'REPORTED_PERCENT')
				""", id, percent);
	}

	private ResultActions summary(String query) throws Exception {
		return mvc.perform(get(SUMMARY + "?equipmentId=" + Feature005Fixtures.JAC_STATION + query).cookie(manager))
				.andExpect(status().isOk());
	}

	@Test
	void withoutACompletedRunThereIsNoOfficialBlockAndTheViewIsTheOneOf006() throws Exception {
		report(JAC_1, lastClosedMonday().minusWeeks(1), "97.68", true);

		summary("").andExpect(jsonPath("$.weeklyOfficial").doesNotExist())
				.andExpect(jsonPath("$.selection").exists());
	}

	@Test
	void theRangeAveragesAllThePairsAndKeepsAZeroAndTheMissingWeeks() throws Exception {
		LocalDate first = lastClosedMonday().minusWeeks(3);
		report(JAC_1, first, "100", true);
		report(JAC_2, first, "90", true);
		report(JAC_1, first.plusWeeks(1), "50", true);
		report(JAC_2, first.plusWeeks(1), "0", true);
		enableRecognition();

		// Cuatro semanas: la ultima sin lecturas. Pares: 100, 90, 50 y 0 = 60,00; esperados: 3 conectores x 4 semanas.
		summary("&periodKind=OFFICIAL&from=" + first + "&to=" + first.plusWeeks(4))
				.andExpect(jsonPath("$.weeklyOfficial.enabled").value(true))
				.andExpect(jsonPath("$.weeklyOfficial.method").value("ENERLINK_WEEKLY_REPORT"))
				.andExpect(jsonPath("$.weeklyOfficial.label").value("Informe semanal oficial"))
				.andExpect(jsonPath("$.weeklyOfficial.methodLabel").value("Porcentaje informado por Enerlink"))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("60.00"))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.pairs").value(4))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.expectedPairs").value(12))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.coverage").value(33))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.inReview").value(0))
				.andExpect(jsonPath("$.weeklyOfficial.weeks.length()").value(4))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[0].value").value("95.00"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[1].value").value("25.00"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[1].status").value("MEASURED"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[2].value").doesNotExist())
				.andExpect(jsonPath("$.weeklyOfficial.weeks[2].status").value("NO_MEASUREMENT"));
	}

	@Test
	void theHundredNinetyFiftyRangeIsEightyNotSeventyTwoAndAHalf() throws Exception {
		LocalDate first = lastClosedMonday().minusWeeks(2);
		report(JAC_1, first, "100", true);
		report(JAC_2, first, "90", true);
		report(JAC_1, first.plusWeeks(1), "50", true);
		enableRecognition();

		summary("&periodKind=OFFICIAL&from=" + first + "&to=" + first.plusWeeks(2))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("80.00"))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.pairs").value(3));
	}

	@Test
	void aFullWeekOfflineIsAMeasuredZeroNotAMissingWeek() throws Exception {
		LocalDate week = lastClosedMonday().minusWeeks(1);
		report(JAC_1, week, "0", true);
		enableRecognition();

		summary("&periodType=ROLLING_7D&periodKind=PROVISIONAL&referenceWeek=" + week)
				.andExpect(jsonPath("$.weeklyOfficial.weeks[0].value").value("0.00"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[0].status").value("MEASURED"))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("0.00"));
	}

	@Test
	void aCaptureWithARealWindowShowsItsWindowAndItsRoute() throws Exception {
		LocalDate week = lastClosedMonday().minusWeeks(2);
		capture(JAC_1, week, "91.5");
		enableRecognition();

		summary("").andExpect(jsonPath("$.weeklyOfficial.connectors[0].route").value("CAPTURE"))
				.andExpect(jsonPath("$.weeklyOfficial.connectors[0].realStart").exists())
				.andExpect(jsonPath("$.weeklyOfficial.connectors[0].realEnd").exists());
	}

	@Test
	void aSingleReportIsASinglePointAndNothingElseEntersTheCountOrTheFigure() throws Exception {
		LocalDate week = lastClosedMonday().minusWeeks(2);
		report(JAC_1, week, "97.68", true);
		report(JAC_2, week, "90", false);
		enableRecognition();

		summary("").andExpect(jsonPath("$.weeklyOfficial.weeks.length()").value(1))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[0].weekStart").value(week.toString()))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("97.68"))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.pairs").value(1))
				.andExpect(jsonPath("$.weeklyOfficial.connectors.length()").value(1))
				.andExpect(jsonPath("$.weeklyOfficial.connectors[0].provenance").value("REPORTED"))
				.andExpect(jsonPath("$.weeklyOfficial.connectors[0].provenanceLabel")
						.value("Porcentaje informado por Enerlink"))
				.andExpect(jsonPath("$.weeklyOfficial.connectors[0].route").value("REPORT_FILE"))
				.andExpect(jsonPath("$.weeklyOfficial.connectors[0].realStart").doesNotExist());
	}

	@Test
	void twoReadingsOfTheSamePairAreInReviewAndNeverEnterTheFigure() throws Exception {
		LocalDate week = lastClosedMonday().minusWeeks(1);
		report(JAC_1, week, "97.68", true);
		capture(JAC_1, week, "90");
		report(JAC_2, week, "80", true);
		enableRecognition();

		// Los tres roles de consulta ven el numero de casos en revision.
		summary("&periodKind=OFFICIAL&from=" + week + "&to=" + week.plusWeeks(1))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.inReview").value(1))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.pairs").value(1))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("80.00"))
				.andExpect(jsonPath("$.weeklyOfficial.connectors.length()").value(1));
	}

	@Test
	void theOfficialWeeksWithoutARangeRunFromTheFirstOfficialReportToTheLastClosedWeek() throws Exception {
		LocalDate first = lastClosedMonday().minusWeeks(3);
		report(JAC_1, first, "99", true);
		enableRecognition();

		summary("&periodKind=OFFICIAL").andExpect(jsonPath("$.weeklyOfficial.fromWeek").value(first.toString()))
				.andExpect(jsonPath("$.weeklyOfficial.toWeek").value(lastClosedMonday().toString()))
				.andExpect(jsonPath("$.weeklyOfficial.weeks.length()").value(4))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[0].value").value("99.00"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[1].status").value("NO_MEASUREMENT"));
	}

	@Test
	void openingShowsTheMostRecentWeekWithAnOfficialFigure() throws Exception {
		LocalDate older = lastClosedMonday().minusWeeks(4);
		LocalDate newer = lastClosedMonday().minusWeeks(2);
		report(JAC_1, older, "99", true);
		report(JAC_1, newer, "95", true);
		report(JAC_1, lastClosedMonday(), "80", false);
		enableRecognition();

		summary("").andExpect(jsonPath("$.weeklyOfficial.fromWeek").value(newer.toString()))
				.andExpect(jsonPath("$.weeklyOfficial.toWeek").value(newer.toString()))
				.andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("95.00"));
	}

	@Test
	void everyRoleThatReadsTheDashboardGetsTheBlock() throws Exception {
		report(JAC_1, lastClosedMonday().minusWeeks(1), "97.68", true);
		enableRecognition();

		mvc.perform(get(SUMMARY + "?equipmentId=" + Feature005Fixtures.JAC_STATION).cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("97.68"));
		summary("").andExpect(jsonPath("$.weeklyOfficial.kpi.value").value("97.68"));
	}
}
