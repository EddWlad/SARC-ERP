package com.tidsec.sarc_bakend.modules.uptime.api.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.uptime.application.service.WeeklyReviewService;

/** Resultado de un lote: cuantos casos se resolvieron, cuales siguen en revision y cuales se rechazaron (contrato §4). */
public record WeeklyBatchResponse(UUID batchId, int applied, List<WeeklyBatchCase> keptInReview, List<WeeklyBatchCase> rejected) {

	public record WeeklyBatchCase(UUID connectorId, LocalDate referenceWeek, String reason) {
	}

	public static WeeklyBatchResponse from(WeeklyReviewService.BatchResult result) {
		return new WeeklyBatchResponse(result.batchId(), result.applied(),
				result.keptInReview().stream().map(i -> new WeeklyBatchCase(i.connectorId(), i.referenceWeek(), i.reason())).toList(),
				result.rejected().stream().map(i -> new WeeklyBatchCase(i.connectorId(), i.referenceWeek(), i.reason())).toList());
	}
}
