package com.tidsec.sarc_bakend.support;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Datos del informe semanal oficial de la feature 012 (escenarios B de {@code quickstart.md}): lecturas de solo semana
 * (Excel de Enerlink), capturas de «Ultimos 7 dias» con horario real y la ejecucion {@code COMPLETED} que habilita la
 * presentacion oficial. Todo sintetico, sobre el inventario de {@link Feature005Fixtures}.
 */
public final class WeeklyOfficialFixture {

	private WeeklyOfficialFixture() {
	}

	/** El lunes de la ultima semana cerrada: su domingo ya termino. */
	public static LocalDate lastClosedMonday(Clock clock, ZoneId zone) {
		LocalDate today = LocalDate.now(clock.withZone(zone));
		return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
	}

	/** Vacia la ejecucion y el libro: las pruebas de uptime no los limpian solas. */
	public static void clean(JdbcTemplate jdbc) {
		jdbc.update("DELETE FROM upt_weekly_recognition_entry");
		jdbc.update("DELETE FROM upt_weekly_recognition_run");
	}

	/** Una ejecucion {@code COMPLETED}: desde aqui el tablero y los reportes presentan «Informe semanal oficial». */
	public static void enableRecognition(JdbcTemplate jdbc) {
		jdbc.update("""
				INSERT INTO upt_weekly_recognition_run (id, policy_version, request_key, status, created_at, updated_at)
				VALUES (gen_random_uuid(), '012-WEEKLY-1', 'clave-qa', 'COMPLETED', now(), now())
				""");
	}

	/** Una lectura de solo semana con el porcentaje informado, validada o pendiente. */
	public static UUID report(JdbcTemplate jdbc, UUID connector, LocalDate week, String percent, boolean validated) {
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
		return id;
	}

	/** Una lectura de solo semana en la que Enerlink informo unicamente el porcentaje: sin los cuatro estados. */
	public static UUID percentOnly(JdbcTemplate jdbc, UUID connector, LocalDate week, String percent) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
				    effective_revision, period_precision, reference_week, reference_period_type, created_at,
				    updated_at, version)
				VALUES (?, ?, ?, 'ENERLINK', 'America/Guayaquil', 1, 1, 'REFERENCE_WEEK', ?::date, 'ROLLING_7D',
				    now(), now(), 0)
				""", id, connector, Feature005Fixtures.JAC_STATION, week.toString());
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    reported_percent, review_state, observations, origin, equipment_label, connector_type_label,
				    entered_at, validated_at, uptime_basis, states_reported)
				VALUES (gen_random_uuid(), ?, 1, 'MEASURED', 'ROLLING_7D', ?::numeric, 'VALIDATED', '[]', 'FILE',
				    'Equipo', 'CCS2', now(), now(), 'REPORTED_PERCENT', false)
				""", id, percent);
		return id;
	}

	/**
	 * La misma semana capturada con horario real: empieza un dia despues del lunes y termina el lunes siguiente a las
	 * 08:00:05, dentro del margen de siete dias. Validada, con cuatro estados que suman la semana.
	 */
	public static UUID capture(JdbcTemplate jdbc, UUID connector, LocalDate week, String percent) {
		return capture(jdbc, connector, week, percent, 8, true);
	}

	/**
	 * Captura con horario real que termina {@code endDays} dias despues del lunes de la semana (8 = un dia despues de su fin); con {@code withWeek} falso
	 * no trae semana de referencia (una captura de siete dias sin semana, caso {@code NO_REFERENCE_WEEK}).
	 */
	public static UUID capture(JdbcTemplate jdbc, UUID connector, LocalDate week, String percent, int endDays,
			boolean withWeek) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO upt_measurement (id, connector_id, equipment_id, source, period_zone, latest_revision,
				    effective_revision, period_precision, reference_week, reference_period_type, period_start,
				    period_end, created_at, updated_at, version)
				VALUES (?, ?, ?, 'ENERLINK', 'America/Guayaquil', 1, 1, 'KNOWN_RANGE', ?::date, ?,
				    ?::timestamptz, ?::timestamptz, now(), now(), 0)
				""", id, connector, Feature005Fixtures.JAC_STATION, withWeek ? week.toString() : null,
				withWeek ? "ROLLING_7D" : null, week.plusDays(endDays - 7L) + "T08:00:05-05:00",
				week.plusDays(endDays) + "T08:00:05-05:00");
		jdbc.update("""
				INSERT INTO upt_measurement_revision (id, measurement_id, revision, reading_class, period_type,
				    available_minutes, occupied_minutes, fault_minutes, offline_minutes, reported_percent, review_state,
				    observations, origin, equipment_label, connector_type_label, entered_at, validated_at, uptime_basis)
				VALUES (gen_random_uuid(), ?, 1, 'MEASURED', 'ROLLING_7D', 9000, 700, 80, 300, ?::numeric, 'VALIDATED',
				    '[]', 'MANUAL', 'Equipo', 'CCS2', now(), now(), 'STATES')
				""", id, percent);
		return id;
	}
}
