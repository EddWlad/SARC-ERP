package com.tidsec.sarc_bakend.modules.uptime.api.request;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.uptime.application.service.WeeklyReviewService;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.DecisionAction;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Peticiones de la revision de casos semanales (contracts/uptime-weekly-official-api.md §4). */
public final class WeeklyDecisionRequest {

	private WeeklyDecisionRequest() {
	}

	/**
	 * Decision individual. {@code candidateRevisions} es lo que la persona vio: lectura y su revision validada vigente.
	 * {@code measurementId} lo piden {@code ASSIGN_WEEK} y {@code KEEP_PROVISIONAL}; {@code assignedWeek}, solo el primero.
	 */
	public record WeeklySingleDecision(@Schema(nullable = true) UUID connectorId, @Schema(nullable = true) LocalDate referenceWeek,
			@NotNull DecisionAction action, @Schema(nullable = true) UUID chosenMeasurementId,
			@Schema(nullable = true) UUID measurementId, @Schema(nullable = true) LocalDate assignedWeek,
			@NotNull Map<UUID, UUID> candidateRevisions,
			@Schema(nullable = true) @Size(max = 500) String justification) {

		public WeeklyReviewService.Decision toDecision() {
			return new WeeklyReviewService.Decision(connectorId, referenceWeek, action, chosenMeasurementId, measurementId,
					assignedWeek, candidateRevisions, justification);
		}
	}

	public record WeeklyCaseRef(@NotNull UUID connectorId, @NotNull LocalDate referenceWeek,
			@NotNull Map<UUID, UUID> candidateRevisions) {
	}

	/** Lote de casos con el mismo porcentaje, resuelto por via (FR-124). */
	public record WeeklyBatchDecision(@NotNull WeeklyRoute route, @Schema(nullable = true) @Size(max = 500) String justification,
			@NotEmpty @Size(max = 200) List<@Valid WeeklyCaseRef> cases) {

		public List<WeeklyReviewService.CaseRef> toCases() {
			return cases.stream().map(c -> new WeeklyReviewService.CaseRef(c.connectorId(), c.referenceWeek(),
					c.candidateRevisions())).toList();
		}
	}
}
