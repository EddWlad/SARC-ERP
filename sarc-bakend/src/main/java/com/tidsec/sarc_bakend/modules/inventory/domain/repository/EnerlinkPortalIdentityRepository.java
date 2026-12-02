package com.tidsec.sarc_bakend.modules.inventory.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;

public interface EnerlinkPortalIdentityRepository {
	EnerlinkPortalIdentity save(EnerlinkPortalIdentity identity);
	Optional<EnerlinkPortalIdentity> findById(UUID id);
	List<EnerlinkPortalIdentity> findByEquipment(UUID equipmentId);
	List<EnerlinkPortalIdentity> findActivePair(EnerlinkPortal portal, String asset, String charger);
	List<EnerlinkPortalIdentity> findActiveByPortal(EnerlinkPortal portal);
}
