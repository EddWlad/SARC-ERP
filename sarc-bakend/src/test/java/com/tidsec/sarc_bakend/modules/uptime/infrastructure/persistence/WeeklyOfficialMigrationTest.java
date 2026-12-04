package com.tidsec.sarc_bakend.modules.uptime.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;

/** Esquema de V024 sobre PostgreSQL 18: lo que la base garantiza por si sola (feature 012, FR-121 a FR-126). */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@Import(TestcontainersConfiguration.class)
class WeeklyOfficialMigrationTest {

	private static final String MONDAY = "2026-11-16";
	private static final String TUESDAY = "2026-11-17";
	private static final String POLICY = "012-WEEKLY-1";

	@MockitoBean
	FileStorage fileStorage;

	@Autowired
	JdbcTemplate jdbc;

	private UUID connector;
	private UUID equipment;

	@BeforeEach
	void seed() {
		clean();
		Feature005Fixtures.seedInventory(jdbc);
		equipment = Feature005Fixtures.JAC_STATION;
		connector = Feature005Fixtures.connectorId(equipment, 1);
	}

	@AfterEach
	void clean() {
		for (String table : List.of("upt_weekly_recognition_entry", "upt_weekly_recognition_run",
				"upt_weekly_review_decision", "upt_measurement_revision", "upt_measurement")) {
			jdbc.update("DELETE FROM " + table);
		}
		jdbc.execute("TRUNCATE upt_import_row, upt_import_batch, asset_equipment CASCADE");
	}

	@Test
	void createsTheWeeklyTablesAndLeavesPreviousRowsWithStatesReported() {
		assertThat(jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE version = '024' AND success",
				Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForList(
				"SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class))
				.contains("upt_weekly_review_decision", "upt_weekly_recognition_run",
						"upt_weekly_recognition_entry");
		for (String table : List.of("upt_measurement_revision", "upt_import_row")) {
			assertThat(jdbc.queryForObject("""
					SELECT column_default || ':' || is_nullable FROM information_schema.columns
					WHERE table_name = ? AND column_name = 'states_reported'""", String.class, table))
					.isEqualTo("true:NO");
		}
		UUID measurement = measurement();
		revision(measurement, 1, true, 100, 0, null, "STATES");
		assertThat(jdbc.queryForObject("SELECT states_reported FROM upt_measurement_revision", Boolean.class))
				.isTrue();
	}

	@Test
	void statesCanBeMissingOnlyWhenOnlyThePercentIsReported() {
		UUID measurement = measurement();
		// 0 % informado sin duraciones: los cuatro estados nulos y el porcentaje presente.
		revision(measurement, 1, false, null, null, "0.0000", "REPORTED_PERCENT");

		UUID other = measurement();
		assertRejected(() -> revision(other, 1, false, 100, null, "0.0000", "REPORTED_PERCENT"));
		assertRejected(() -> revision(other, 1, false, null, null, null, "REPORTED_PERCENT"));
		assertRejected(() -> revision(other, 1, false, null, null, "0.0000", "STATES"));

		jdbc.update("""
				INSERT INTO upt_import_batch (id, source, origin, checksum, original_ref, status,
				    declared_period_type, created_at, updated_at, version)
				VALUES ('00000000-0000-4000-8000-0000000000b1', 'ENERLINK', 'PASTE', 'abc', 'ref', 'READY',
				    'ROLLING_7D', now(), now(), 0)""");
		assertRejected(() -> importRow(false, 60, null, "STATES"));
		importRow(false, null, "0.0000", "REPORTED_PERCENT");
		importRow(true, 60, null, "STATES");
		jdbc.update("DELETE FROM upt_import_row");
		jdbc.update("DELETE FROM upt_import_batch WHERE id = '00000000-0000-4000-8000-0000000000b1'");
	}

	@Test
	void reviewDecisionsNeedAMondayAndHaveOneCurrentDecisionPerPair() {
		UUID measurement = measurement();
		decision(MONDAY, "DUPLICATE", "CHOOSE", measurement, "CAPTURE", null);

		assertRejected(() -> decision(TUESDAY, "DUPLICATE", "CHOOSE", measurement, "CAPTURE", null));
		assertRejected(() -> decision(MONDAY, "DUPLICATE", "CHOOSE", measurement, "CAPTURE", null));
		assertRejected(() -> decision("2026-11-23", "OTRO", "CHOOSE", measurement, "CAPTURE", null));
		assertRejected(() -> decision("2026-11-23", "DUPLICATE", "CHOOSE", null, "CAPTURE", null));
		assertRejected(() -> decision("2026-11-23", "DUPLICATE", "KEEP_PROVISIONAL", null, "OTRA", null));

		// Una decision reemplazada deja el lugar a la siguiente del mismo par.
		jdbc.update("UPDATE upt_weekly_review_decision SET superseded_at = now() WHERE reference_week = ?::date",
				MONDAY);
		decision(MONDAY, "DUPLICATE", "KEEP_PROVISIONAL", null, null, null);
	}

	@Test
	void recognitionRunsAllowOneNonRevokedRunPerPolicyAndRequireTheFailureReason() {
		UUID first = run("clave-1", "QUEUED", null);
		assertRejected(() -> run("clave-2", "QUEUED", null));
		assertRejected(() -> run("clave-1", "REVOKED", null));

		// Ocupan el lugar tambien INTERRUPTED y FAILED.
		jdbc.update("UPDATE upt_weekly_recognition_run SET status = 'INTERRUPTED' WHERE id = ?", first);
		assertRejected(() -> run("clave-3", "RUNNING", null));
		jdbc.update("UPDATE upt_weekly_recognition_run SET status = 'FAILED', failure_reason = 'CHECKSUM_CHANGED' WHERE id = ?",
				first);
		assertRejected(() -> run("clave-4", "QUEUED", null));

		// FAILED sin motivo o un motivo en otro estado se rechazan.
		assertRejected(() -> jdbc.update("UPDATE upt_weekly_recognition_run SET failure_reason = NULL WHERE id = ?",
				first));
		assertRejected(() -> jdbc.update("UPDATE upt_weekly_recognition_run SET failure_reason = 'ERROR', status = 'RUNNING' WHERE id = ?",
				first));
		assertRejected(() -> jdbc.update("UPDATE upt_weekly_recognition_run SET failure_reason = 'OTRO' WHERE id = ?",
				first));

		// Revocada la primera, otra ejecucion puede empezar; una sola no revocada a la vez.
		jdbc.update("UPDATE upt_weekly_recognition_run SET status = 'REVOKED', failure_reason = NULL, revoked_at = now() WHERE id = ?",
				first);
		run("clave-5", "QUEUED", null);
		assertRejected(() -> run("clave-6", "QUEUED", null));
	}

	@Test
	void ledgerRowsAreUniquePerRunMeasurementAndVersionButDailyRowsAreNot() {
		UUID measurement = measurement();
		UUID revoked = run("clave-a", "REVOKED", null);
		UUID current = run("clave-b", "RUNNING", null);

		entry(revoked, measurement, 3, "OFFICIAL", null, "HISTORICAL_RUN");
		assertRejected(() -> entry(revoked, measurement, 3, "OFFICIAL", null, "HISTORICAL_RUN"));
		// La misma lectura en otra ejecucion, y otra version en la misma, conviven.
		entry(current, measurement, 3, "OFFICIAL", null, "HISTORICAL_RUN");
		entry(current, measurement, 4, "IN_REVIEW", "DUPLICATE", "HISTORICAL_RUN");
		// Las filas de la operacion diaria (run_id nulo) pueden repetir la misma version.
		entry(null, measurement, 4, "OFFICIAL", null, "VALIDATION");
		entry(null, measurement, 4, "OFFICIAL", null, "REVIEW_DECISION");

		assertRejected(() -> entry(current, measurement, 5, "OTRO", null, "HISTORICAL_RUN"));
		assertRejected(() -> entry(current, measurement, 5, "IN_REVIEW", "INVENTADO", "HISTORICAL_RUN"));
		assertRejected(() -> entry(current, measurement, 5, "OFFICIAL", null, "OTRO"));
	}

	@Test
	void measurementValuesAreNotTouchedByTheMigration() {
		UUID measurement = measurement();
		revision(measurement, 1, true, 100, 5, "97.5000", "REPORTED_PERCENT");
		assertThat(jdbc.queryForObject("SELECT reported_percent FROM upt_measurement_revision", java.math.BigDecimal.class))
				.isEqualByComparingTo("97.5");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_measurement", Integer.class)).isEqualTo(1);
	}

	// ---- ayudas ----

	private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOf(DataIntegrityViolationException.class);
	}

	private UUID measurement() {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
				    effective_revision, period_precision, reference_week, reference_period_type, created_at, updated_at,
				    version)
				VALUES (?, ?, ?, 'ENERLINK', 'America/Guayaquil', 1, 1, 'REFERENCE_WEEK', ?::date, 'ROLLING_7D',
				    now(), now(), 0)""", id, connector, equipment, referenceWeekFor());
		return id;
	}

	/** Cada lectura usa un lunes distinto para respetar el indice unico de la semana de referencia. */
	private String referenceWeekFor() {
		int existing = jdbc.queryForObject("SELECT count(*) FROM upt_measurement", Integer.class);
		return java.time.LocalDate.parse(MONDAY).minusWeeks(existing).toString();
	}

	private void revision(UUID measurement, int revision, boolean statesReported, Integer available, Integer offline,
			String percent, String basis) {
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    available_minutes, offline_minutes, reported_percent, review_state, observations, origin,
				    equipment_label, connector_type_label, entered_at, validated_at, uptime_basis, states_reported)
				VALUES (?, ?, ?, 'MEASURED', 'ROLLING_7D', ?, ?, ?::numeric, 'VALIDATED', '[]', 'FILE', 'Equipo',
				    'CCS2', now(), now(), ?, ?)""", UUID.randomUUID(), measurement, revision, available, offline, percent,
				basis, statesReported);
	}

	private void importRow(boolean statesReported, Integer available, String percent, String basis) {
		jdbc.update("""
				INSERT INTO upt_import_row (id, batch_id, row_number, classification, issues, observations, approved,
				    version, available_minutes, reported_percent, uptime_basis, states_reported)
				VALUES (?, '00000000-0000-4000-8000-0000000000b1',
				    (SELECT coalesce(max(row_number), 0) + 1 FROM upt_import_row), 'NEW', '[]', '[]', FALSE, 0, ?,
				    ?::numeric, ?, ?)""", UUID.randomUUID(), available, percent, basis, statesReported);
	}

	private void decision(String week, String reason, String action, UUID chosen, String route, UUID batch) {
		jdbc.update("""
				INSERT INTO upt_weekly_review_decision (id, connector_id, reference_week, case_reason, action,
				    chosen_measurement_id, chosen_route, candidate_snapshot, justification, decision_batch_id,
				    decided_at)
				VALUES (?, ?, ?::date, ?, ?, ?, ?, '[]'::jsonb, 'Justificacion de prueba', ?, now())""",
				UUID.randomUUID(), connector, week, reason, action, chosen, route, batch);
	}

	private UUID run(String key, String status, String failureReason) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO upt_weekly_recognition_run (id, policy_version, request_key, status, failure_reason,
				    revoked_at, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, CASE WHEN ? = 'REVOKED' THEN now() END, now(), now())""", id, POLICY, key,
				status, failureReason, status);
		return id;
	}

	private void entry(UUID run, UUID measurement, long version, String outcome, String reason, String trigger) {
		jdbc.update("""
				INSERT INTO upt_weekly_recognition_entry (id, run_id, measurement_id, measurement_version, revision,
				    connector_id, reference_week, policy_version, outcome, reason, trigger, recorded_at)
				VALUES (?, ?, ?, ?, 1, ?, ?::date, ?, ?, ?, ?, now())""", UUID.randomUUID(), run, measurement, version,
				connector, MONDAY, POLICY, outcome, reason, trigger);
	}
}
