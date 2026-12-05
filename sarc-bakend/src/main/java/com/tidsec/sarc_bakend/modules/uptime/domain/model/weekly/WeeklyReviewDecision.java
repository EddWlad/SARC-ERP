package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Decision del analista sobre un caso semanal. Vale mientras las candidatas actuales, con su revision validada
 * vigente, sean iguales a {@code candidateSnapshot} (data-model §2.2).
 */
public record WeeklyReviewDecision(UUID id, UUID connectorId, LocalDate referenceWeek, WeeklyReviewReason reason,
		DecisionAction action, UUID chosenMeasurementId, WeeklyRoute chosenRoute,
		List<CandidateSnapshot> candidateSnapshot, String justification, UUID batchId, Instant decidedAt,
		UUID decidedBy) {
}
