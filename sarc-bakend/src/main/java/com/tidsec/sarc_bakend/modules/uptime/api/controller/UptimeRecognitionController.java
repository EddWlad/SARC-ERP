package com.tidsec.sarc_bakend.modules.uptime.api.controller;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tidsec.sarc_bakend.modules.uptime.api.request.RevokeRecognitionRequest;
import com.tidsec.sarc_bakend.modules.uptime.api.response.RecognitionResponse;
import com.tidsec.sarc_bakend.modules.uptime.application.service.WeeklyRecognitionService;

import jakarta.validation.Valid;

/**
 * Reconocimiento del historico como informe semanal oficial (feature 012): simulacion, aplicacion con
 * {@code Idempotency-Key}, reintento, reversion y estado. Todo es del Administrador, tambien las lecturas.
 */
@RestController
@RequestMapping("/api/v1/uptime/weekly-official/recognition")
class UptimeRecognitionController {

	private final WeeklyRecognitionService recognition;

	UptimeRecognitionController(WeeklyRecognitionService recognition) {
		this.recognition = recognition;
	}

	@GetMapping("/preview")
	RecognitionResponse.RecognitionPreview preview(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromWeek,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toWeek) {
		return RecognitionResponse.RecognitionPreview.from(recognition.preview(fromWeek, toWeek));
	}

	@PostMapping
	ResponseEntity<RecognitionResponse.RecognitionRun> apply(
			@RequestHeader(value = "Idempotency-Key", required = false) String key,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromWeek,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toWeek) {
		return ResponseEntity.status(HttpStatus.ACCEPTED)
				.body(RecognitionResponse.RecognitionRun.from(recognition.run(key, fromWeek, toWeek)));
	}

	/** La ejecucion que gobierna el panel; 204 si nunca hubo ninguna. */
	@GetMapping("/current")
	ResponseEntity<RecognitionResponse.RecognitionRun> current() {
		return recognition.current().map(run -> ResponseEntity.ok(RecognitionResponse.RecognitionRun.from(run)))
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	@GetMapping("/{runId}")
	RecognitionResponse.RecognitionRun get(@PathVariable UUID runId) {
		return RecognitionResponse.RecognitionRun.from(recognition.get(runId));
	}

	@PostMapping("/{runId}/retry")
	RecognitionResponse.RecognitionRun retry(@PathVariable UUID runId) {
		return RecognitionResponse.RecognitionRun.from(recognition.retry(runId));
	}

	@PostMapping("/{runId}/revoke")
	RecognitionResponse.RecognitionRun revoke(@PathVariable UUID runId, @Valid @RequestBody RevokeRecognitionRequest request) {
		return RecognitionResponse.RecognitionRun.from(recognition.revoke(runId, request.reason()));
	}
}
