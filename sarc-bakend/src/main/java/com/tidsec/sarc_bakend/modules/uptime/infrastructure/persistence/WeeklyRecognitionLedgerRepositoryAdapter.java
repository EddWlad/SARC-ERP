package com.tidsec.sarc_bakend.modules.uptime.infrastructure.persistence;

import java.sql.Timestamp;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionEntry;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionLedgerRepository;

/** Libro del reconocimiento con JDBC: una insercion por fila, en la transaccion de quien la escribe. */
@Repository
class WeeklyRecognitionLedgerRepositoryAdapter implements WeeklyRecognitionLedgerRepository {

	private final JdbcTemplate jdbc;

	WeeklyRecognitionLedgerRepositoryAdapter(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public boolean appendIfAbsent(RecognitionEntry entry) {
		return jdbc.update("""
				INSERT INTO upt_weekly_recognition_entry (id, run_id, measurement_id, measurement_version, revision,
				    connector_id, reference_week, policy_version, outcome, reason, margin_days, trigger, recorded_at,
				    recorded_by)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				ON CONFLICT (run_id, measurement_id, measurement_version) WHERE run_id IS NOT NULL DO NOTHING
				""", UUID.randomUUID(), entry.runId(), entry.measurementId(), entry.measurementVersion(),
				entry.revision(), entry.connectorId(), entry.referenceWeek(), entry.policyVersion(),
				entry.outcome().name(), entry.reason() == null ? null : entry.reason().name(), entry.marginDays(),
				entry.trigger().name(), Timestamp.from(entry.recordedAt()), entry.recordedBy()) > 0;
	}

	@Override
	public java.util.Map<UUID, Integer> currentRevisions(java.util.Collection<UUID> measurementIds) {
		if (measurementIds.isEmpty()) {
			return java.util.Map.of();
		}
		java.util.Map<UUID, Integer> revisions = new java.util.HashMap<>();
		new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc).query(
				"SELECT id, coalesce(effective_revision, latest_revision) AS revision FROM upt_measurement WHERE id IN (:ids)",
				java.util.Map.of("ids", measurementIds),
				rs -> {
					revisions.put(rs.getObject("id", UUID.class), rs.getInt("revision"));
				});
		return revisions;
	}

	@Override
	public long countByRun(UUID runId) {
		Long count = jdbc.queryForObject("SELECT count(*) FROM upt_weekly_recognition_entry WHERE run_id = ?",
				Long.class, runId);
		return count == null ? 0 : count;
	}

	@Override
	public String measurementsChecksum() {
		return jdbc.queryForObject("""
				SELECT encode(sha256(convert_to(coalesce(string_agg(t.row_text, E'\\n' ORDER BY t.id), ''), 'UTF8')), 'hex')
				  FROM (
				    SELECT m.id,
				           concat_ws('|', m.id, m.version, m.connector_id, m.equipment_id, m.source, m.period_precision,
				               m.period_start, m.period_end, m.reference_week, m.reference_period_type, m.latest_revision,
				               m.effective_revision, m.excluded)
				           || '#' || coalesce((SELECT string_agg(concat_ws('|', r.revision, r.reading_class, r.period_type,
				                   r.available_minutes, r.occupied_minutes, r.fault_minutes, r.offline_minutes,
				                   r.reported_percent, r.review_state, r.entered_at, r.validated_at, r.states_reported,
				                   r.uptime_basis), ';' ORDER BY r.revision)
				                 FROM upt_measurement_revision r WHERE r.measurement_id = m.id), '') AS row_text
				      FROM upt_measurement m) t
				""", String.class);
	}

	@Override
	public void append(RecognitionEntry entry) {
		jdbc.update("""
				INSERT INTO upt_weekly_recognition_entry (id, run_id, measurement_id, measurement_version, revision,
				    connector_id, reference_week, policy_version, outcome, reason, margin_days, trigger, recorded_at,
				    recorded_by)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				""", UUID.randomUUID(), entry.runId(), entry.measurementId(), entry.measurementVersion(),
				entry.revision(), entry.connectorId(), entry.referenceWeek(), entry.policyVersion(),
				entry.outcome().name(), entry.reason() == null ? null : entry.reason().name(), entry.marginDays(),
				entry.trigger().name(), Timestamp.from(entry.recordedAt()), entry.recordedBy());
	}
}
