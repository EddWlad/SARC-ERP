package com.tidsec.sarc_bakend.modules.uptime.domain.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewDecision;

/** Puerto de las decisiones sobre casos semanales: una vigente por conector y semana (data-model §2.2). */
public interface WeeklyReviewDecisionRepository {

	/** Las decisiones vigentes de esos conectores. */
	List<WeeklyReviewDecision> findCurrent(Collection<UUID> connectorIds);

	Optional<WeeklyReviewDecision> findCurrent(UUID connectorId, java.time.LocalDate referenceWeek);

	/** Reemplaza la vigente del par, si hay, y guarda esta: nunca quedan dos vigentes. */
	void replaceAndSave(WeeklyReviewDecision decision, Instant now);
}
