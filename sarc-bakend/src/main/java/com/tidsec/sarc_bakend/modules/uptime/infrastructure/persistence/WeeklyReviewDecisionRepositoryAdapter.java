package com.tidsec.sarc_bakend.modules.uptime.infrastructure.persistence;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.CandidateSnapshot;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.DecisionAction;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewDecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyReviewDecisionRepository;

/**
 * Decisiones de revision semanal con JDBC. La instantanea de candidatas va como JSONB armado con valores que son
 * UUID y numeros, y se lee con {@code jsonb_array_elements}; asi no depende de un mapeador de JSON.
 */
@Repository
class WeeklyReviewDecisionRepositoryAdapter implements WeeklyReviewDecisionRepository {

	private static final String COLUMNS = """
			SELECT id, connector_id, reference_week, case_reason, action, chosen_measurement_id, chosen_route,
			       justification, decision_batch_id, decided_at, decided_by
			  FROM upt_weekly_review_decision
			""";

	private final JdbcTemplate jdbc;

	WeeklyReviewDecisionRepositoryAdapter(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<WeeklyReviewDecision> findCurrent(Collection<UUID> connectorIds) {
		if (connectorIds.isEmpty()) {
			return List.of();
		}
		return new NamedParameterJdbcTemplate(jdbc).query(COLUMNS + " WHERE superseded_at IS NULL AND connector_id IN (:ids)",
				java.util.Map.of("ids", connectorIds), (rs, row) -> map(rs)).stream().map(this::withSnapshot).toList();
	}

	@Override
	public Optional<WeeklyReviewDecision> findCurrent(UUID connectorId, LocalDate referenceWeek) {
		return jdbc.query(COLUMNS + " WHERE superseded_at IS NULL AND connector_id = ? AND reference_week = ?",
				(rs, row) -> map(rs), connectorId, java.sql.Date.valueOf(referenceWeek)).stream().findFirst()
				.map(this::withSnapshot);
	}

	@Override
	public void replaceAndSave(WeeklyReviewDecision decision, Instant now) {
		jdbc.update("""
				UPDATE upt_weekly_review_decision SET superseded_at = ?
				 WHERE connector_id = ? AND reference_week = ? AND superseded_at IS NULL
				""", Timestamp.from(now), decision.connectorId(), java.sql.Date.valueOf(decision.referenceWeek()));
		jdbc.update("""
				INSERT INTO upt_weekly_review_decision (id, connector_id, reference_week, case_reason, action,
				    chosen_measurement_id, chosen_route, candidate_snapshot, justification, decision_batch_id,
				    decided_at, decided_by)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)
				""", decision.id(), decision.connectorId(), java.sql.Date.valueOf(decision.referenceWeek()),
				decision.reason().name(), decision.action().name(), decision.chosenMeasurementId(),
				decision.chosenRoute() == null ? null : decision.chosenRoute().name(), json(decision.candidateSnapshot()),
				decision.justification(), decision.batchId(), Timestamp.from(decision.decidedAt()), decision.decidedBy());
	}

	private static String json(List<CandidateSnapshot> snapshot) {
		return snapshot.stream().map(c -> "{\"measurementId\":\"%s\",\"validatedRevisionId\":%s,\"revision\":%d,\"percent\":%s}"
				.formatted(c.measurementId(), c.validatedRevisionId() == null ? "null" : "\"" + c.validatedRevisionId() + "\"",
						c.revision(), c.percent() == null ? "null" : c.percent().toPlainString()))
				.collect(Collectors.joining(",", "[", "]"));
	}

	private static Row map(java.sql.ResultSet rs) throws java.sql.SQLException {
		return new Row(rs.getObject("id", UUID.class), rs.getObject("connector_id", UUID.class),
				rs.getDate("reference_week").toLocalDate(), WeeklyReviewReason.valueOf(rs.getString("case_reason")),
				DecisionAction.valueOf(rs.getString("action")), rs.getObject("chosen_measurement_id", UUID.class),
				rs.getString("chosen_route") == null ? null : WeeklyRoute.valueOf(rs.getString("chosen_route")),
				rs.getString("justification"), rs.getObject("decision_batch_id", UUID.class),
				rs.getTimestamp("decided_at").toInstant(), rs.getObject("decided_by", UUID.class));
	}

	private WeeklyReviewDecision withSnapshot(Row row) {
		List<CandidateSnapshot> snapshot = new ArrayList<>(jdbc.query("""
				SELECT e->>'measurementId' AS m, e->>'validatedRevisionId' AS r, (e->>'revision')::int AS rev,
				       (e->>'percent')::numeric AS p
				  FROM upt_weekly_review_decision d, jsonb_array_elements(d.candidate_snapshot) e
				 WHERE d.id = ?
				""", (rs, i) -> new CandidateSnapshot(UUID.fromString(rs.getString("m")),
				rs.getString("r") == null ? null : UUID.fromString(rs.getString("r")), rs.getInt("rev"),
				(BigDecimal) rs.getBigDecimal("p")), row.id()));
		return new WeeklyReviewDecision(row.id(), row.connector(), row.week(), row.reason(), row.action(), row.chosen(),
				row.route(), snapshot, row.justification(), row.batch(), row.at(), row.by());
	}

	private record Row(UUID id, UUID connector, LocalDate week, WeeklyReviewReason reason, DecisionAction action,
			UUID chosen, WeeklyRoute route, String justification, UUID batch, Instant at, UUID by) {
	}
}
