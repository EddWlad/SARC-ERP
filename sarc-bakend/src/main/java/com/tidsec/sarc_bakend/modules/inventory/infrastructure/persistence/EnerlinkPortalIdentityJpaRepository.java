package com.tidsec.sarc_bakend.modules.inventory.infrastructure.persistence;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity;
import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity.State;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;

interface EnerlinkPortalIdentityJpaRepository extends JpaRepository<EnerlinkPortalIdentity, UUID> {
	List<EnerlinkPortalIdentity> findByEquipmentIdOrderByCreatedAtDesc(UUID equipmentId);
	List<EnerlinkPortalIdentity> findByPortalAndNormalizedAssetAndNormalizedChargerAndStateNot(
			EnerlinkPortal portal, String asset, String charger, State state);
	List<EnerlinkPortalIdentity> findByPortalAndStateNot(EnerlinkPortal portal, State state);
}
