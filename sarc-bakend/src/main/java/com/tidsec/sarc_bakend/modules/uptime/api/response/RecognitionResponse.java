package com.tidsec.sarc_bakend.modules.uptime.api.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.uptime.application.service.WeeklyRecognitionService;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionFailureReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionRunStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** Respuestas del reconocimiento del historico (contracts/uptime-weekly-official-api.md §5). */
public final class RecognitionResponse {

	private RecognitionResponse() {
	}

	public record RecognitionWeek(LocalDate weekStart, int official, Map<String, Integer> inReview,
			Map<String, Integer> notApplicable) {
	}

	/** Resumen de la simulacion o de una ejecucion terminada: por semana y motivo, margen y huella. */
	public record RecognitionPreview(String policyVersion, int evaluatedMeasurements, List<RecognitionWeek> byWeek,
			Map<String, Integer> byReason, Map<String, Integer> marginHistogram, Map<String, Integer> marginSensitivity,
			String measurementsChecksum) {

		public static RecognitionPreview from(WeeklyRecognitionService.Summary summary) {
			return new RecognitionPreview(summary.policyVersion(), summary.evaluatedMeasurements(),
					summary.byWeek().stream().map(w -> new RecognitionWeek(w.weekStart(), w.official(), w.inReview(), w.notApplicable()))
							.toList(),
					summary.byReason(), summary.marginHistogram(), summary.marginSensitivity(),
					summary.measurementsChecksum());
		}
	}

	public record RecognitionRun(UUID runId, RecognitionRunStatus status, @Schema(nullable = true) RecognitionFailureReason failureReason,
			int attempt, @Schema(nullable = true) Map<String, Object> summary,
			@Schema(nullable = true) String beforeChecksum, @Schema(nullable = true) String afterChecksum,
			@Schema(nullable = true) Instant startedAt, @Schema(nullable = true) Instant finishedAt, long processed,
			@Schema(nullable = true) Instant revokedAt, @Schema(nullable = true) String revokeReason) {

		public static RecognitionRun from(WeeklyRecognitionService.RunView view) {
			return new RecognitionRun(view.id(), view.status(), view.failureReason(), view.attempt(), view.summary(),
					view.beforeChecksum(), view.afterChecksum(), view.startedAt(), view.finishedAt(), view.processed(),
					view.revokedAt(), view.revokeReason());
		}
	}
}
