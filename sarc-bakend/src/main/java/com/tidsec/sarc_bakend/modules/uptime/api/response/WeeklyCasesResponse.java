package com.tidsec.sarc_bakend.modules.uptime.api.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.uptime.application.service.WeeklyReviewService;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.DecisionAction;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;

import io.swagger.v3.oas.annotations.media.Schema;

/** Casos semanales por revisar, con sus candidatas y los totales por motivo (contrato §4). */
public record WeeklyCasesResponse(List<WeeklyCaseItem> items, WeeklyCaseTotals totals, int page, int size, long totalElements) {

	public record WeeklyCaseItem(String caseId, UUID connectorId, String connectorLabel,
			@Schema(nullable = true) LocalDate referenceWeek, WeeklyReviewReason reason, boolean samePercent,
			List<WeeklyCandidate> candidates, @Schema(nullable = true) WeeklyPreviousDecision previousDecision) {
	}

	public record WeeklyCandidate(UUID measurementId, @Schema(nullable = true) UUID validatedRevisionId, WeeklyRoute route,
			@Schema(nullable = true) BigDecimal percent, @Schema(nullable = true) Instant realStart,
			@Schema(nullable = true) Instant realEnd) {
	}

	public record WeeklyPreviousDecision(DecisionAction action, String justification, Instant decidedAt) {
	}

	public record WeeklyCaseTotals(int duplicate, int noReferenceWeek, int incoherentWeek) {
	}

	public static WeeklyCasesResponse from(WeeklyReviewService.Cases cases) {
		return new WeeklyCasesResponse(cases.items().stream().map(c -> new WeeklyCaseItem(c.caseId(), c.connectorId(),
				c.connectorLabel(), c.referenceWeek(), c.reason(), c.samePercent(),
				c.candidates().stream().map(k -> new WeeklyCandidate(k.measurementId(), k.validatedRevisionId(), k.route(),
						k.percent(), k.realStart(), k.realEnd())).toList(),
				c.previousDecision() == null ? null : new WeeklyPreviousDecision(c.previousDecision().action(),
						c.previousDecision().justification(), c.previousDecision().decidedAt()))).toList(),
				new WeeklyCaseTotals(cases.totals().get(WeeklyReviewReason.DUPLICATE),
						cases.totals().get(WeeklyReviewReason.NO_REFERENCE_WEEK),
						cases.totals().get(WeeklyReviewReason.INCOHERENT_WEEK)),
				cases.page(), cases.size(), cases.totalElements());
	}
}
