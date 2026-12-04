package com.tidsec.sarc_bakend.modules.uptime.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.WeeklyOfficialFixture;
import com.tidsec.sarc_bakend.support.WebSessions;

/**
 * Interrupcion y reintento del reconocimiento (FR-126, research R9): una ejecucion interrumpida se continua con la
 * misma ejecucion sin duplicar filas; una huella distinta la deja fallida y no se continua; un error si se continua.
 */
class WeeklyRecognitionInterruptionTest extends UptimeReportSupport {

	private static final String BASE = "/api/v1/uptime/weekly-official/recognition";

	@Autowired
	Clock clock;

	@Autowired
	OperatingZone zone;

	@BeforeEach
	@AfterEach
	void clean() {
		WeeklyOfficialFixture.clean(jdbc);
	}

	@BeforeEach
	void seed() {
		LocalDate week = WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone()).minusWeeks(2);
		WeeklyOfficialFixture.report(jdbc, JAC_1, week, "97.68", true);
		WeeklyOfficialFixture.report(jdbc, JAC_2, week, "0", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_1, week.plusWeeks(1), "91");
	}

	private String checksum() throws Exception {
		return JsonPath.read(mvc.perform(get(BASE + "/preview").cookie(admin)).andReturn().getResponse()
				.getContentAsString(), "$.measurementsChecksum");
	}

	/** Una ejecucion que quedo a medias: con esa huella inicial y en ese estado. */
	private UUID run(String status, String reason, String before) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO upt_weekly_recognition_run (id, policy_version, request_key, status, attempt, before_checksum,
				    failure_reason, started_at, finished_at, created_at, updated_at, version)
				VALUES (?, '012-WEEKLY-1', ?, ?, 1, ?, ?, now(), CASE WHEN ? = 'RUNNING' THEN NULL ELSE now() END,
				    now(), now(), 0)
				""", id, UUID.randomUUID().toString(), status, before, reason, status);
		return id;
	}

	private ResultActions retry(UUID runId) throws Exception {
		return mvc.perform(post(BASE + "/" + runId + "/retry").cookie(admin).with(WebSessions.xsrf()));
	}

	private int rows(UUID runId) {
		return jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry WHERE run_id = ?", Integer.class,
				runId);
	}

	@Test
	void anInterruptedRunContinuesWithTheSameRunWithoutDuplicatingRows() throws Exception {
		UUID runId = run("INTERRUPTED", null, checksum());
		// Quedaron escritas dos lecturas antes del corte.
		jdbc.update("""
				INSERT INTO upt_weekly_recognition_entry (id, run_id, measurement_id, measurement_version, revision, connector_id,
				    reference_week, policy_version, outcome, trigger, recorded_at)
				SELECT gen_random_uuid(), ?, m.id, m.version, 1, m.connector_id, m.reference_week, '012-WEEKLY-1',
				       'OFFICIAL', 'HISTORICAL_RUN', now()
				  FROM upt_measurement m ORDER BY m.id LIMIT 2
				""", runId);
		assertThat(rows(runId)).isEqualTo(2);

		retry(runId).andExpect(status().isOk()).andExpect(jsonPath("$.runId").value(runId.toString()))
				.andExpect(jsonPath("$.status").value("COMPLETED")).andExpect(jsonPath("$.attempt").value(2));

		assertThat(rows(runId)).isEqualTo(3);
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM (SELECT run_id, measurement_id, measurement_version FROM upt_weekly_recognition_entry
				 GROUP BY 1, 2, 3 HAVING count(*) > 1) d
				""", Integer.class)).isZero();
	}

	@Test
	void aChangedChecksumFailsTheRunAndItIsNotContinuedButCanBeRevokedAndAppliedAgain() throws Exception {
		UUID runId = run("INTERRUPTED", null, "0".repeat(64));

		retry(runId).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("UPTIME_RECOGNITION_CHECKSUM_CHANGED"));
		mvc.perform(get(BASE + "/" + runId).cookie(admin)).andExpect(jsonPath("$.status").value("FAILED"))
				.andExpect(jsonPath("$.failureReason").value("CHECKSUM_CHANGED"));
		// No habilita la vista.
		mvc.perform(get("/api/v1/uptime/summary").cookie(manager)).andExpect(jsonPath("$.weeklyOfficial").doesNotExist());

		retry(runId).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("UPTIME_RECOGNITION_RETRY_NOT_ALLOWED"));
		mvc.perform(post(BASE + "/" + runId + "/revoke").cookie(admin).with(WebSessions.xsrf())
				.contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Se cambiaron mediciones durante la ejecución\"}"))
				.andExpect(status().isOk());
		mvc.perform(post(BASE).cookie(admin).with(WebSessions.xsrf()).header("Idempotency-Key", UUID.randomUUID().toString()))
				.andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("COMPLETED"));
	}

	@Test
	void aRunFailedByAnErrorCanBeContinued() throws Exception {
		UUID runId = run("FAILED", "ERROR", checksum());

		retry(runId).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
				.andExpect(jsonPath("$.failureReason").doesNotExist());
	}

	@Test
	void aRunInProgressCannotBeAppliedAgainWithAnotherKeyAndIsCoveredByTheActiveRule() throws Exception {
		run("INTERRUPTED", null, checksum());

		mvc.perform(post(BASE).cookie(admin).with(WebSessions.xsrf()).header("Idempotency-Key", UUID.randomUUID().toString()))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("UPTIME_RECOGNITION_ALREADY_ACTIVE"));
	}
}
