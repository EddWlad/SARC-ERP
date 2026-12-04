package com.tidsec.sarc_bakend.modules.uptime.api;

import static org.assertj.core.api.Assertions.assertThat;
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

import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/** Captura del «Informe semanal oficial» (FR-127): con o sin horario real, sobre una semana cerrada. */
class WeeklyReportCaptureApiTest extends UptimeApiSupport {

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

	/** El lunes de la ultima semana cerrada: su domingo ya termino. */
	private LocalDate lastClosedMonday() {
		LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
		return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
	}

	/** Cuerpo de un informe semanal; {@code schedule} es un fragmento con Desde y Hasta, o vacio. */
	private static String weekly(UUID connector, LocalDate week, String schedule, String percent) {
		return """
				{"connectorId":"%s","source":"ENERLINK","captureMode":"WEEKLY_REPORT","referenceWeek":"%s",%s
				 "exactConfirmed":false,"availableMinutes":9815,"occupiedMinutes":31,"faultMinutes":0,
				 "offlineMinutes":234,"reportedPercent":%s,"origin":"MANUAL"}
				""".formatted(connector, week, schedule, percent);
	}

	private static String schedule(LocalDate week) {
		return "\"periodStart\":\"%sT08:00:00-05:00\",\"periodEnd\":\"%sT08:00:00-05:00\",".formatted(week.plusDays(7),
				week.plusDays(14));
	}

	@Test
	void withARealScheduleItKeepsTheRangeWithSecondsAndTheReferenceWeek() throws Exception {
		// Dos semanas atras: la ventana puede terminar hasta 7 dias despues de la semana y no ser futura.
		LocalDate week = lastClosedMonday().minusWeeks(2);
		String body = weekly(JAC_1, week, "\"periodStart\":\"%sT08:00:05-05:00\",\"periodEnd\":\"%sT08:00:05-05:00\","
				.formatted(week.plusDays(7), week.plusDays(14)), "97.68");

		send(analyst, "/measurements", body).andExpect(status().isCreated())
				.andExpect(jsonPath("$.temporalPrecision").value("KNOWN_RANGE"))
				.andExpect(jsonPath("$.periodType").value("ROLLING_7D"))
				.andExpect(jsonPath("$.referenceWeek").value(week.toString()))
				.andExpect(jsonPath("$.periodStart").value(week.plusDays(7) + "T13:00:05Z"))
				.andExpect(jsonPath("$.reportedPercent").value("97.68"));
	}

	@Test
	void withoutAScheduleItKeepsOnlyTheWeekAndGeneratesNoHours() throws Exception {
		LocalDate week = lastClosedMonday();

		send(analyst, "/measurements", weekly(JAC_1, week, "", "97.68")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.temporalPrecision").value("REFERENCE_WEEK"))
				.andExpect(jsonPath("$.referenceWeek").value(week.toString()))
				.andExpect(jsonPath("$.periodStart").doesNotExist()).andExpect(jsonPath("$.periodEnd").doesNotExist())
				.andExpect(jsonPath("$.periodType").value("ROLLING_7D"));
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM upt_measurement WHERE period_start IS NOT NULL OR period_end IS NOT NULL",
				Integer.class)).isZero();
	}

	@Test
	void aWeekThatDoesNotStartOnMondayOrIsNotClosedIsRefused() throws Exception {
		LocalDate week = lastClosedMonday();

		send(analyst, "/measurements", weekly(JAC_1, week.plusDays(1), "", "97.68")).andExpect(status().is4xxClientError())
				.andExpect(jsonPath("$.code").value("UPTIME_WEEK_NOT_ALIGNED"));
		send(analyst, "/measurements", weekly(JAC_1, week.plusWeeks(1), "", "97.68")).andExpect(status().is4xxClientError())
				.andExpect(jsonPath("$.code").value("UPTIME_WEEK_NOT_CLOSED"));
		assertThat(count()).isZero();
	}

	@Test
	void theWeeklyReportNeedsItsWeekAndBothLimitsOrNone() throws Exception {
		LocalDate week = lastClosedMonday();
		String noWeek = weekly(JAC_1, week, "", "97.68").replace(",\"referenceWeek\":\"" + week + "\"", "");
		String halfSchedule = weekly(JAC_1, week, "\"periodStart\":\"%sT08:00:00-05:00\",".formatted(week.plusDays(7)),
				"97.68");

		send(analyst, "/measurements", noWeek).andExpect(status().isBadRequest());
		send(analyst, "/measurements", halfSchedule).andExpect(status().isBadRequest());
		assertThat(count()).isZero();
	}

	@Test
	void theSameIdentityIsRecognizedAndADifferentReadingIsAConflict() throws Exception {
		LocalDate week = lastClosedMonday();
		send(analyst, "/measurements", weekly(JAC_1, week, "", "97.68")).andExpect(status().isCreated());

		send(analyst, "/measurements", weekly(JAC_1, week, "", "97.68")).andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("IDENTICAL"));
		send(analyst, "/measurements", weekly(JAC_1, week, "", "90")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("UPTIME_MEASUREMENT_DIFFERS"));
		assertThat(count()).isEqualTo(1);
	}

	@Test
	void aWeekWithoutPreviousReadingsCanBeRegisteredAndValidated() throws Exception {
		LocalDate week = lastClosedMonday().minusWeeks(5);
		String created = send(analyst, "/measurements", weekly(JAC_1, week, schedule(week), "97.68"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

		validate(com.jayway.jsonpath.JsonPath.read(created, "$.id"));

		assertThat(jdbc.queryForObject("SELECT review_state FROM upt_measurement_revision", String.class))
				.isEqualTo("VALIDATED");
	}

	@Test
	void validatingAWeeklyReadingWritesALedgerRowOnlyWhileTheRecognitionIsEnabled() throws Exception {
		LocalDate week = lastClosedMonday().minusWeeks(3);
		String before = send(analyst, "/measurements", weekly(JAC_1, week, "", "97.68")).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		validate(com.jayway.jsonpath.JsonPath.read(before, "$.id"));
		assertThat(ledger()).as("sin ejecucion completada no se escribe nada").isZero();

		enableRecognition();
		String after = send(analyst, "/measurements", weekly(JAC_2, week, "", "90")).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		validate(com.jayway.jsonpath.JsonPath.read(after, "$.id"));

		var row = jdbc.queryForMap("""
				SELECT run_id, trigger, outcome, reason, reference_week, policy_version
				  FROM upt_weekly_recognition_entry
				""");
		assertThat(ledger()).isEqualTo(1);
		assertThat(row.get("run_id")).isNull();
		assertThat(row.get("trigger")).isEqualTo("VALIDATION");
		assertThat(row.get("outcome")).isEqualTo("OFFICIAL");
		assertThat(row.get("policy_version")).isEqualTo("012-WEEKLY-1");
		assertThat(row.get("reference_week").toString()).isEqualTo(week.toString());
	}

	@Test
	void a24HourReadingNeverWritesALedgerRow() throws Exception {
		enableRecognition();
		String created = send(analyst, "/measurements", measurement(JAC_1, "1440", "0")).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		validate(com.jayway.jsonpath.JsonPath.read(created, "$.id"));

		assertThat(ledger()).isZero();
	}

	private int ledger() {
		return jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry", Integer.class);
	}

	@Test
	void withoutCaptureModeTheCaptureKeepsItsCurrentBehaviour() throws Exception {
		send(analyst, "/measurements", measurement(JAC_1, "1440", "0")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.periodType").value("ROLLING_24H"))
				.andExpect(jsonPath("$.temporalPrecision").value("KNOWN_RANGE"))
				.andExpect(jsonPath("$.referenceWeek").doesNotExist());
		// Sin modo y sin Desde y Hasta sigue siendo un error de validacion.
		send(analyst, "/measurements", measurement(JAC_1, "1440", "0").replace("\"periodStart\":\"" + START + "\",", ""))
				.andExpect(status().isBadRequest());
	}

	@Test
	void the24HourCaptureKeepsItsRealIntervalWithSecondsAndStaysProvisional() throws Exception {
		String body = """
				{"connectorId":"%s","source":"ENERLINK","periodStart":"2026-11-29T08:15:00-05:00",
				 "periodEnd":"2026-11-30T08:15:00-05:00","periodType":"ROLLING_24H","exactConfirmed":false,
				 "availableMinutes":1440,"occupiedMinutes":0,"faultMinutes":0,"offlineMinutes":0,"origin":"MANUAL"}
				""".formatted(JAC_1);

		send(analyst, "/measurements", body).andExpect(status().isCreated())
				.andExpect(jsonPath("$.periodStart").value("2026-11-29T13:15:00Z"))
				.andExpect(jsonPath("$.periodEnd").value("2026-11-30T13:15:00Z"))
				.andExpect(jsonPath("$.periodType").value("ROLLING_24H"));
	}

	private int count() {
		return jdbc.queryForObject("SELECT count(*) FROM upt_measurement", Integer.class);
	}
}
