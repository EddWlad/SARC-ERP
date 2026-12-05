package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Resultado de la politica para un par conector-semana (data-model §2.5). {@code measurementId}, {@code route},
 * {@code percent} y {@code provenance} solo vienen con {@link WeeklyStatus#OFFICIAL}; {@code reviewReason} solo con
 * {@link WeeklyStatus#IN_REVIEW}. {@code percent} tiene escala 4.
 */
public record WeeklyPair(UUID connectorId, LocalDate referenceWeek, WeeklyStatus status,
		WeeklyReviewReason reviewReason, UUID measurementId, WeeklyRoute route, BigDecimal percent,
		PercentProvenance provenance, StateMinutes states) {
}
