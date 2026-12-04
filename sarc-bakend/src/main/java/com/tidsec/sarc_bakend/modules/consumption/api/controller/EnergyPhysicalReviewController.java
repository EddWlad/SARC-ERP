package com.tidsec.sarc_bakend.modules.consumption.api.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tidsec.sarc_bakend.modules.consumption.application.service.PhysicalReviewDecisionService;
import com.tidsec.sarc_bakend.modules.consumption.application.service.PhysicalReviewDecisionService.Decision;
import com.tidsec.sarc_bakend.modules.consumption.application.service.PhysicalReviewDecisionService.View;
import com.tidsec.sarc_bakend.shared.pagination.PageResult;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/v1/energy/physical-reviews")
class EnergyPhysicalReviewController {
	private final PhysicalReviewDecisionService reviews;
	EnergyPhysicalReviewController(PhysicalReviewDecisionService reviews) { this.reviews = reviews; }
	record DecisionRequest(@NotNull Long version, @NotNull Decision decision, @NotBlank String reason, UUID originalSessionId) { }
	record RefreshRequest(@NotNull Long version) { }

	@GetMapping
	PageResult<View> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
			@RequestParam(required = false) String status, @RequestParam(required = false) UUID batchId) {
		return reviews.list(page, size, status, batchId);
	}
	@GetMapping("/{id}")
	View get(@PathVariable UUID id) { return reviews.get(id); }
	@PostMapping("/{id}/refresh")
	View refresh(@PathVariable UUID id, @Valid @RequestBody RefreshRequest body) {
		return reviews.refresh(id, body.version());
	}
	@PostMapping("/{id}/decision")
	View decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest body) {
		return reviews.decide(id, body.version(), body.decision(), body.reason(), body.originalSessionId());
	}
}
