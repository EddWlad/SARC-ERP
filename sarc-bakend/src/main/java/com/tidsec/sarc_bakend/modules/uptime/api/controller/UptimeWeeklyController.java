package com.tidsec.sarc_bakend.modules.uptime.api.controller;

import java.time.LocalDate;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tidsec.sarc_bakend.modules.uptime.api.request.UptimeFilterParams;
import com.tidsec.sarc_bakend.modules.uptime.api.request.WeeklyDecisionRequest;
import com.tidsec.sarc_bakend.modules.uptime.api.response.WeeklyBatchResponse;
import com.tidsec.sarc_bakend.modules.uptime.api.response.WeeklyCasesResponse;
import com.tidsec.sarc_bakend.modules.uptime.application.service.WeeklyReviewService;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewReason;
import com.tidsec.sarc_bakend.shared.domain.ChargingNetwork;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import com.tidsec.sarc_bakend.modules.uptime.api.response.WeeksResponse;
import com.tidsec.sarc_bakend.modules.uptime.application.service.UptimeWeeksQuery;
import com.tidsec.sarc_bakend.modules.uptime.application.service.UptimeWeeksQuery.Purpose;

/** Informe semanal oficial (feature 012): lista de semanas para Tablero y Captura, abierta a los cinco roles. */
@RestController
@RequestMapping("/api/v1/uptime")
class UptimeWeeklyController {

	private final UptimeWeeksQuery weeks;
	private final WeeklyReviewService review;

	UptimeWeeklyController(UptimeWeeksQuery weeks, WeeklyReviewService review) {
		this.weeks = weeks;
		this.review = review;
	}

	/** Casos semanales por revisar; Administrador y Analista, tambien antes de aplicar el reconocimiento. */
	@GetMapping("/weekly-cases")
	WeeklyCasesResponse cases(@RequestParam(required = false) WeeklyReviewReason reason,
			@RequestParam(required = false) Boolean samePercent,
			@RequestParam(required = false) ChargingNetwork network,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromWeek,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toWeek,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
		return WeeklyCasesResponse.from(review.cases(new WeeklyReviewService.CaseFilter(reason, samePercent,
				network == null ? null : network.name(), fromWeek, toWeek, page, size)));
	}

	@PostMapping("/weekly-cases/decisions")
	ResponseEntity<Void> decide(@Valid @RequestBody WeeklyDecisionRequest.WeeklySingleDecision request) {
		review.decide(request.toDecision());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/weekly-cases/decisions/batch")
	WeeklyBatchResponse decideBatch(@Valid @RequestBody WeeklyDecisionRequest.WeeklyBatchDecision request) {
		return WeeklyBatchResponse.from(review.decideBatch(request.route(), request.justification(), request.toCases()));
	}

	@GetMapping("/weeks")
	WeeksResponse weeks(@RequestParam Purpose purpose, @ParameterObject UptimeFilterParams filter) {
		return WeeksResponse.from(weeks.weeks(purpose, filter.toFilter()));
	}
}
