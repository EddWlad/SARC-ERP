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

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;

/** Lista de semanas del selector compacto de Tablero y Captura (FR-151). */
class UptimeWeeksApiTest extends UptimeApiSupport {

	private static final String WEEKS = "/api/v1/uptime/weeks";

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

	/** Una lectura del informe semanal: solo de referencia, o con horario conocido; validada o pendiente. */
	private void reportReading(UUID connector, LocalDate monday, boolean referenceOnly, boolean validated) {
		UUID id = UUID.randomUUID();
		Integer effective = validated ? 1 : null;
		if (referenceOnly) {
			jdbc.update("""
					INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
					    effective_revision, period_precision, reference_week, reference_period_type, created_at,
					    updated_at, version)
					VALUES (?, ?, ?, 'ENERLINK', 'America/Guayaquil', 1, ?, 'REFERENCE_WEEK', ?::date, 'ROLLING_7D',
					    now(), now(), 0)
					""", id, connector, Feature005Fixtures.JAC_STATION, effective, monday.toString());
		}
		else {
			jdbc.update("""
					INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
					    effective_revision, period_precision, reference_week, reference_period_type, period_start,
					    period_end, created_at, updated_at, version)
					VALUES (?, ?, ?, 'ENERLINK', 'America/Guayaquil', 1, ?, 'KNOWN_RANGE', ?::date, 'ROLLING_7D',
					    ?::timestamptz, ?::timestamptz, now(), now(), 0)
					""", id, connector, Feature005Fixtures.JAC_STATION, effective, monday.toString(),
					monday.plusDays(7) + "T08:00:00-05:00", monday.plusDays(14) + "T08:00:00-05:00");
		}
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    available_minutes, fault_minutes, offline_minutes, reported_percent, review_state, observations,
				    origin, equipment_label, connector_type_label, entered_at, validated_at, uptime_basis)
				VALUES (gen_random_uuid(), ?, 1, 'MEASURED', 'ROLLING_7D', 9815, 0, 234, 97.68, ?, '[]', 'FILE',
				    'Equipo', 'CCS2', now(), CASE WHEN ? THEN now() END, 'REPORTED_PERCENT')
				""", id, validated ? "VALIDATED" : "PENDING", validated);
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

	/** Una lectura de semana exacta de ese lunes, validada o pendiente. */
	private void exactWeek(UUID connector, LocalDate monday, boolean validated) throws Exception {
		String body = measurement(connector, "10041", "39").replace(START, monday + "T00:00:00-05:00")
				.replace(END, monday.plusWeeks(1) + "T00:00:00-05:00").replace("ROLLING_24H", "EXACT_WEEK")
				.replace("\"exactConfirmed\":false", "\"exactConfirmed\":true");
		String created = send(analyst, "/measurements", body).andExpect(status().isCreated()).andReturn()
				.getResponse().getContentAsString();
		if (validated) {
			validate(JsonPath.read(created, "$.id"));
		}
	}

	@Test
	void dashboardListsOnlyWeeksWithReadingsNewestFirstAndDefaultsToTheFirst() throws Exception {
		LocalDate older = lastClosedMonday().minusWeeks(3);
		LocalDate newer = lastClosedMonday().minusWeeks(1);
		exactWeek(JAC_1, older, true);
		exactWeek(JAC_1, newer, false);

		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").cookie(manager)).andExpect(status().isOk())
				.andExpect(jsonPath("$.weeks.length()").value(2))
				.andExpect(jsonPath("$.weeks[0].weekStart").value(newer.toString()))
				.andExpect(jsonPath("$.weeks[0].weekEnd").value(newer.plusDays(6).toString()))
				.andExpect(jsonPath("$.weeks[0].hasReadings").value(true))
				.andExpect(jsonPath("$.weeks[0].officialStatus").value("NONE"))
				.andExpect(jsonPath("$.weeks[1].weekStart").value(older.toString()))
				.andExpect(jsonPath("$.weeks[1].officialStatus").value("NONE"))
				.andExpect(jsonPath("$.defaultWeek").value(newer.toString()));
	}

	@Test
	void aValidatedWeeklyReportIsNotOfficialUntilTheRecognitionIsEnabled() throws Exception {
		LocalDate week = lastClosedMonday().minusWeeks(1);
		reportReading(JAC_1, week, true, true);

		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").cookie(manager))
				.andExpect(jsonPath("$.weeks[0].hasReadings").value(true))
				.andExpect(jsonPath("$.weeks[0].officialStatus").value("NONE"));

		enableRecognition();
		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").cookie(manager))
				.andExpect(jsonPath("$.weeks[0].officialStatus").value("OFFICIAL"));
	}

	@Test
	void aPendingWeeklyReportIsNeverOfficialEvenWithTheRecognitionEnabled() throws Exception {
		reportReading(JAC_1, lastClosedMonday().minusWeeks(1), true, false);
		enableRecognition();

		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").cookie(manager))
				.andExpect(jsonPath("$.weeks[0].officialStatus").value("NONE"));
	}

	@Test
	void twoWeeklyReadingsOfTheSameConnectorAreInReviewNotOfficial() throws Exception {
		LocalDate week = lastClosedMonday().minusWeeks(1);
		reportReading(JAC_1, week, true, true);
		reportReading(JAC_1, week, false, true);
		enableRecognition();

		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").cookie(manager))
				.andExpect(jsonPath("$.weeks.length()").value(1))
				.andExpect(jsonPath("$.weeks[0].officialStatus").value("IN_REVIEW"));
	}

	@Test
	void dashboardWithoutDataGivesAnEmptyListAndNoDefault() throws Exception {
		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").cookie(manager)).andExpect(status().isOk())
				.andExpect(jsonPath("$.weeks.length()").value(0)).andExpect(jsonPath("$.defaultWeek").doesNotExist());
	}

	@Test
	void dashboardRespectsTheActiveFilters() throws Exception {
		exactWeek(JAC_1, lastClosedMonday().minusWeeks(1), true);

		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").param("connectorId", JAC_1.toString()).cookie(manager))
				.andExpect(jsonPath("$.weeks.length()").value(1));
		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").param("connectorId", JAC_2.toString()).cookie(manager))
				.andExpect(jsonPath("$.weeks.length()").value(0)).andExpect(jsonPath("$.defaultWeek").doesNotExist());
		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").param("network", "KIA").cookie(manager))
				.andExpect(jsonPath("$.weeks.length()").value(0));
	}

	@Test
	void captureOffersTheTwelveLastClosedWeeksWithOrWithoutReadings() throws Exception {
		LocalDate lastClosed = lastClosedMonday();
		exactWeek(JAC_1, lastClosed.minusWeeks(2), true);

		mvc.perform(get(WEEKS).param("purpose", "CAPTURE").param("connectorId", JAC_1.toString()).cookie(analyst))
				.andExpect(status().isOk()).andExpect(jsonPath("$.weeks.length()").value(12))
				.andExpect(jsonPath("$.weeks[0].weekStart").value(lastClosed.toString()))
				.andExpect(jsonPath("$.weeks[0].hasReadings").value(false))
				.andExpect(jsonPath("$.weeks[0].officialStatus").value("NONE"))
				.andExpect(jsonPath("$.weeks[2].weekStart").value(lastClosed.minusWeeks(2).toString()))
				.andExpect(jsonPath("$.weeks[2].hasReadings").value(true))
				.andExpect(jsonPath("$.weeks[2].officialStatus").value("NONE"))
				.andExpect(jsonPath("$.weeks[11].weekStart").value(lastClosed.minusWeeks(11).toString()))
				.andExpect(jsonPath("$.defaultWeek").value(lastClosed.toString()));
	}

	@Test
	void captureNeverOffersTheWeekInProgress() throws Exception {
		LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
		LocalDate currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

		String body = mvc.perform(get(WEEKS).param("purpose", "CAPTURE").cookie(analyst)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		org.assertj.core.api.Assertions.assertThat(JsonPath.<java.util.List<String>>read(body, "$.weeks[*].weekStart"))
				.doesNotContain(currentMonday.toString());
	}

	@Test
	void everyRoleCanReadAndAnonymousCannot() throws Exception {
		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").cookie(manager)).andExpect(status().isOk());
		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD").cookie(analyst)).andExpect(status().isOk());
		mvc.perform(get(WEEKS).param("purpose", "DASHBOARD")).andExpect(status().isUnauthorized());
		mvc.perform(get(WEEKS).cookie(manager)).andExpect(status().isBadRequest());
	}
}
