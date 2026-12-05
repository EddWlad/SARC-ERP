package com.tidsec.sarc_bakend.modules.uptime.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;
import com.tidsec.sarc_bakend.support.WeeklyOfficialFixture;
import com.tidsec.sarc_bakend.support.WebSessions;

/** Reconocimiento del historico: simulacion, aplicacion idempotente, reversion y huellas (FR-121, FR-122, FR-126; SC-105, SC-107). */
class WeeklyRecognitionApiTest extends UptimeReportSupport {

	private static final String BASE = "/api/v1/uptime/weekly-official/recognition";

	@Autowired
	Clock clock;

	@Autowired
	OperatingZone zone;

	@BeforeEach
	@AfterEach
	void clean() {
		jdbc.update("DELETE FROM upt_weekly_review_decision");
		WeeklyOfficialFixture.clean(jdbc);
	}

	@BeforeEach
	void seed() {
		LocalDate week = WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone()).minusWeeks(3);
		WeeklyOfficialFixture.report(jdbc, JAC_1, week, "97.68", true);
		WeeklyOfficialFixture.report(jdbc, JAC_2, week, "0", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_1, week.plusWeeks(1), "91");
		WeeklyOfficialFixture.report(jdbc, JAC_1, week.plusWeeks(2), "90", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_1, week.plusWeeks(2), "80");
		WeeklyOfficialFixture.report(jdbc, JAC_2, week.plusWeeks(2), "88", false);
	}

	private ResultActions preview() throws Exception {
		return mvc.perform(get(BASE + "/preview").cookie(admin));
	}

	private ResultActions apply(String key) throws Exception {
		var request = post(BASE).cookie(admin).with(WebSessions.xsrf());
		return mvc.perform(key == null ? request : request.header("Idempotency-Key", key));
	}

	private ResultActions revoke(String runId, String body) throws Exception {
		return mvc.perform(post(BASE + "/" + runId + "/revoke").cookie(admin).with(WebSessions.xsrf())
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private String checksum() {
		return jdbc.queryForObject("""
				SELECT encode(sha256(convert_to(string_agg(row::text, '|' ORDER BY id::text), 'UTF8')), 'hex')
				  FROM (SELECT id, connector_id, version, latest_revision, effective_revision, excluded,
				               period_start, period_end, reference_week FROM upt_measurement) row
				""", String.class);
	}

	@Test
	void thePreviewWritesNothingAndReportsByWeekByReasonAndTheMargin() throws Exception {
		int ledger = jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry", Integer.class);
		int runs = jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_run", Integer.class);

		String body = preview().andExpect(status().isOk()).andExpect(jsonPath("$.policyVersion").value("012-WEEKLY-1"))
				.andExpect(jsonPath("$.evaluatedMeasurements").value(6))
				.andExpect(jsonPath("$.measurementsChecksum").isNotEmpty()).andReturn().getResponse().getContentAsString();

		assertThat(JsonPath.<Integer>read(body, "$.byReason.OFFICIAL")).isEqualTo(3);
		assertThat(JsonPath.<Integer>read(body, "$.byReason.DUPLICATE")).isEqualTo(2);
		assertThat(JsonPath.<Integer>read(body, "$.byReason.NOT_VALIDATED")).isEqualTo(1);
		assertThat(JsonPath.<List<Object>>read(body, "$.byWeek")).hasSize(3);
		// Las dos capturas con horario terminan un dia despues de la semana: caen en el tramo de 1 a 3 dias.
		assertThat(JsonPath.<Integer>read(body, "$.marginHistogram['1-3']")).isEqualTo(2);
		assertThat(JsonPath.<Integer>read(body, "$.marginSensitivity['3']")).isGreaterThanOrEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry", Integer.class)).isEqualTo(ledger);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_run", Integer.class)).isEqualTo(runs);
	}

	@Test
	void applyingNeedsAKeyCreatesACompletedRunAndLeavesTheMeasurementsUntouched() throws Exception {
		apply(null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("UPTIME_RECOGNITION_KEY_INVALID"));
		String before = checksum();
		int measurements = jdbc.queryForObject("SELECT count(*) FROM upt_measurement", Integer.class);
		int revisions = jdbc.queryForObject("SELECT count(*) FROM upt_measurement_revision", Integer.class);
		String key = UUID.randomUUID().toString();

		String body = apply(key).andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("COMPLETED"))
				.andReturn().getResponse().getContentAsString();

		assertThat(JsonPath.<String>read(body, "$.afterChecksum")).isEqualTo(JsonPath.<String>read(body, "$.beforeChecksum"));
		assertThat(JsonPath.<Integer>read(body, "$.processed")).isEqualTo(6);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry WHERE trigger = 'HISTORICAL_RUN'",
				Integer.class)).isEqualTo(6);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_measurement", Integer.class)).isEqualTo(measurements);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_measurement_revision", Integer.class)).isEqualTo(revisions);
		assertThat(checksum()).isEqualTo(before);
		// La misma clave devuelve la misma ejecucion y no escribe otra vez.
		apply(key).andExpect(status().isAccepted())
				.andExpect(jsonPath("$.runId").value((String) JsonPath.read(body, "$.runId")));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_run", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry", Integer.class)).isEqualTo(6);
	}

	@Test
	void anotherKeyWhileARunIsActiveIsAConflictAndTheViewIsEnabled() throws Exception {
		apply(UUID.randomUUID().toString()).andExpect(status().isAccepted());

		apply(UUID.randomUUID().toString()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("UPTIME_RECOGNITION_ALREADY_ACTIVE"));

		mvc.perform(get("/api/v1/uptime/summary").cookie(manager).param("equipmentId",
				Feature005Fixtures.JAC_STATION.toString())).andExpect(status().isOk())
				.andExpect(jsonPath("$.weeklyOfficial.enabled").value(true));
	}

	@Test
	void revokingKeepsTheFiguresAndAnotherKeyAppliesAgainKeepingTheOldRows() throws Exception {
		String first = apply(UUID.randomUUID().toString()).andReturn().getResponse().getContentAsString();
		String runId = JsonPath.read(first, "$.runId");
		String figure = mvc.perform(get("/api/v1/uptime/summary").cookie(manager)
				.param("equipmentId", Feature005Fixtures.JAC_STATION.toString()).param("periodKind", "OFFICIAL"))
				.andReturn().getResponse().getContentAsString();

		revoke(runId, "{\"reason\":\"Se vuelve a aplicar con otro alcance\"}").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REVOKED"));
		// Revocar no apaga el bloque: lo validado es oficial con o sin reconocimiento del historico.
		mvc.perform(get("/api/v1/uptime/summary").cookie(manager).param("equipmentId",
				Feature005Fixtures.JAC_STATION.toString()).param("periodKind", "OFFICIAL"))
				.andExpect(jsonPath("$.weeklyOfficial.kpi").value(JsonPath.<Object>read(figure, "$.weeklyOfficial.kpi")));
		mvc.perform(get(BASE + "/current").cookie(admin)).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REVOKED")).andExpect(jsonPath("$.runId").value(runId));

		String second = apply(UUID.randomUUID().toString()).andExpect(status().isAccepted())
				.andExpect(jsonPath("$.status").value("COMPLETED")).andReturn().getResponse().getContentAsString();

		assertThat((String) JsonPath.read(second, "$.runId")).isNotEqualTo(runId);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry WHERE run_id = ?::uuid",
				Integer.class, runId)).isEqualTo(6);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry", Integer.class)).isEqualTo(12);
		String again = mvc.perform(get("/api/v1/uptime/summary").cookie(manager)
				.param("equipmentId", Feature005Fixtures.JAC_STATION.toString()).param("periodKind", "OFFICIAL"))
				.andReturn().getResponse().getContentAsString();
		assertThat(JsonPath.<Object>read(again, "$.weeklyOfficial.kpi")).isEqualTo(JsonPath.<Object>read(figure, "$.weeklyOfficial.kpi"));
	}

	@Test
	void currentIs204WithoutRunsAndRevokingNeedsAReason() throws Exception {
		mvc.perform(get(BASE + "/current").cookie(admin)).andExpect(status().isNoContent());
		String runId = JsonPath.read(apply(UUID.randomUUID().toString()).andReturn().getResponse().getContentAsString(),
				"$.runId");

		revoke(runId, "{\"reason\":\"\"}").andExpect(status().isBadRequest());
		mvc.perform(get(BASE + "/" + runId).cookie(admin)).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("COMPLETED"));
		mvc.perform(get(BASE + "/" + UUID.randomUUID()).cookie(admin)).andExpect(status().isNotFound());
	}
}
