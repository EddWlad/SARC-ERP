package com.tidsec.sarc_bakend.modules.inventory.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity;
import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity.State;
import com.tidsec.sarc_bakend.modules.inventory.domain.repository.EnerlinkPortalIdentityRepository;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;

@Component
class EnerlinkPortalIdentityRepositoryAdapter implements EnerlinkPortalIdentityRepository {
	private final EnerlinkPortalIdentityJpaRepository jpa;
	EnerlinkPortalIdentityRepositoryAdapter(EnerlinkPortalIdentityJpaRepository jpa) { this.jpa = jpa; }
	@Override public EnerlinkPortalIdentity save(EnerlinkPortalIdentity identity) { return jpa.saveAndFlush(identity); }
	@Override public Optional<EnerlinkPortalIdentity> findById(UUID id) { return jpa.findById(id); }
	@Override public List<EnerlinkPortalIdentity> findByEquipment(UUID equipmentId) {
		return jpa.findByEquipmentIdOrderByCreatedAtDesc(equipmentId);
	}
	@Override public List<EnerlinkPortalIdentity> findActivePair(EnerlinkPortal portal, String asset, String charger) {
		return jpa.findByPortalAndNormalizedAssetAndNormalizedChargerAndStateNot(portal, asset, charger, State.RETIRED);
	}
	@Override public List<EnerlinkPortalIdentity> findActiveByPortal(EnerlinkPortal portal) {
		return jpa.findByPortalAndStateNot(portal, State.RETIRED);
	}
}
