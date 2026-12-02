package com.tidsec.sarc_bakend.modules.inventory.api.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tidsec.sarc_bakend.modules.inventory.api.response.EnerlinkPortalIdentityResponse;
import com.tidsec.sarc_bakend.modules.inventory.application.service.EnerlinkPortalIdentityService;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/equipment/{equipmentId}/enerlink-portal-identities")
class EnerlinkPortalIdentityController {
	private final EnerlinkPortalIdentityService service;
	EnerlinkPortalIdentityController(EnerlinkPortalIdentityService service) { this.service = service; }

	record Proposal(@NotNull EnerlinkPortal portal, @NotBlank @Size(max = 100) String assetName,
			@NotBlank @Size(max = 150) String chargerName, UUID legacyIdentityId) { }
	record Decision(@NotNull Long version, @NotBlank String reason) { }

	@GetMapping
	List<EnerlinkPortalIdentityResponse> list(@PathVariable UUID equipmentId) {
		boolean evidence = canSeeEvidence();
		return service.list(equipmentId).stream().map(item -> EnerlinkPortalIdentityResponse.from(item, evidence)).toList();
	}
	@PostMapping
	EnerlinkPortalIdentityResponse propose(@PathVariable UUID equipmentId, @Valid @RequestBody Proposal body) {
		return EnerlinkPortalIdentityResponse.from(service.propose(equipmentId, body.portal(), body.assetName(),
				body.chargerName(), body.legacyIdentityId()), true);
	}
	@PostMapping("/{id}/verify")
	EnerlinkPortalIdentityResponse verify(@PathVariable UUID equipmentId, @PathVariable UUID id,
			@Valid @RequestBody Decision body) {
		return EnerlinkPortalIdentityResponse.from(service.verify(equipmentId, id, body.version(), body.reason()), true);
	}
	@PostMapping("/{id}/retire")
	EnerlinkPortalIdentityResponse retire(@PathVariable UUID equipmentId, @PathVariable UUID id,
			@Valid @RequestBody Decision body) {
		return EnerlinkPortalIdentityResponse.from(service.retire(equipmentId, id, body.version(), body.reason()), true);
	}
	private boolean canSeeEvidence() {
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication != null && authentication.getAuthorities().stream().anyMatch(authority ->
				authority.getAuthority().equals("ROLE_ADMINISTRADOR") || authority.getAuthority().equals("ROLE_ANALISTA"));
	}
}
