package com.tidsec.sarc_bakend.modules.inventory.api.response;

import java.time.Instant;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity;
import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity.State;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;

public record EnerlinkPortalIdentityResponse(UUID id, UUID equipmentId, EnerlinkPortal portal, String assetName,
		String chargerName, State state, Long version, UUID legacyIdentityId, UUID verifiedBy, Instant verifiedAt,
		String verificationReason, Instant createdAt, Instant updatedAt) {
	public static EnerlinkPortalIdentityResponse from(EnerlinkPortalIdentity item, boolean showEvidence) {
		return new EnerlinkPortalIdentityResponse(item.getId(), item.getEquipmentId(), item.getPortal(), item.getAssetName(),
				item.getChargerName(), item.getState(), item.getVersion(), showEvidence ? item.getLegacyIdentityId() : null,
				showEvidence ? item.getVerifiedBy() : null, item.getVerifiedAt(),
				showEvidence ? item.getVerificationReason() : null, item.getCreatedAt(), item.getUpdatedAt());
	}
}
