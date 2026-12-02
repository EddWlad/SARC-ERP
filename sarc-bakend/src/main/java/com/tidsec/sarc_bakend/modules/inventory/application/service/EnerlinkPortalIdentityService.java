package com.tidsec.sarc_bakend.modules.inventory.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity;
import com.tidsec.sarc_bakend.modules.inventory.domain.repository.EnerlinkPortalIdentityRepository;
import com.tidsec.sarc_bakend.modules.inventory.domain.repository.EquipmentRepository;
import com.tidsec.sarc_bakend.modules.inventory.domain.repository.ExternalIdentityRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.catalog.ExternalKey;
import com.tidsec.sarc_bakend.shared.domain.ExternalPlatform;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.error.NotFoundException;
import com.tidsec.sarc_bakend.shared.persistence.AdvisoryLocks;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;

import jakarta.persistence.EntityManager;

@Service
@Transactional
public class EnerlinkPortalIdentityService {
	private final EnerlinkPortalIdentityRepository identities;
	private final EquipmentRepository equipment;
	private final ExternalIdentityRepository legacy;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final Clock clock;
	private final EntityManager entityManager;

	EnerlinkPortalIdentityService(EnerlinkPortalIdentityRepository identities, EquipmentRepository equipment,
			ExternalIdentityRepository legacy, AuditTrail audit, CurrentActor actor, Clock clock, EntityManager entityManager) {
		this.identities = identities; this.equipment = equipment; this.legacy = legacy; this.audit = audit;
		this.actor = actor; this.clock = clock; this.entityManager = entityManager;
	}

	@Transactional(readOnly = true)
	public List<EnerlinkPortalIdentity> list(UUID equipmentId) {
		requireEquipment(equipmentId);
		return identities.findByEquipment(equipmentId);
	}

	@PreAuthorize(InventoryPermissions.EDITORS)
	public EnerlinkPortalIdentity propose(UUID equipmentId, EnerlinkPortal portal, String asset, String charger, UUID legacyId) {
		var owner = requireEquipment(equipmentId);
		if (owner.isDeleted()) throw new BusinessRuleException("EQUIPMENT_DELETED", "El equipo esta eliminado");
		EnerlinkPortalIdentity proposed = EnerlinkPortalIdentity.propose(equipmentId, portal, asset, charger, legacyId);
		lock(proposed);
		if (legacyId != null) {
			var reference = legacy.findById(legacyId).orElseThrow(() -> new NotFoundException(
					"EXTERNAL_IDENTITY_NOT_FOUND", "La identidad heredada no existe"));
			if (!reference.getEquipmentId().equals(equipmentId) || reference.getPlatform() != ExternalPlatform.ENERLINK
					|| !new ExternalKey(reference.getScope(), reference.getExternalId()).comparable()
							.equals(new ExternalKey(asset, charger).comparable())) {
				throw new BusinessRuleException("ENERLINK_LEGACY_EVIDENCE_MISMATCH", "La evidencia no corresponde al par y equipo");
			}
		}
		var existing = identities.findActivePair(portal, proposed.getNormalizedAsset(), proposed.getNormalizedCharger())
				.stream().filter(i -> i.getEquipmentId().equals(equipmentId)).findFirst();
		if (existing.isPresent()) {
			var found = existing.get();
			if (!found.getAssetName().equals(proposed.getAssetName()) || !found.getChargerName().equals(proposed.getChargerName())
					|| !Objects.equals(found.getLegacyIdentityId(), legacyId)) {
				throw new ConflictException("ENERLINK_IDENTITY_EXISTS", "Ya existe una asociacion activa para el equipo y par");
			}
			return found;
		}
		identities.save(proposed);
		audit.record("ENERLINK_IDENTITY_PROPOSED", "ENERLINK_PORTAL_IDENTITY", proposed.getId(),
				Map.of("equipmentId", equipmentId.toString(), "portal", portal.name()));
		return proposed;
	}

	@PreAuthorize(InventoryPermissions.EDITORS)
	public EnerlinkPortalIdentity verify(UUID equipmentId, UUID id, long version, String reason) {
		var item = lockedIdentity(equipmentId, id, version);
		var pair = identities.findActivePair(item.getPortal(), item.getNormalizedAsset(), item.getNormalizedCharger());
		if (pair.stream().anyMatch(other -> !other.getEquipmentId().equals(equipmentId))) {
			throw new ConflictException("ENERLINK_IDENTITY_AMBIGUOUS", "Retire los candidatos de otros equipos antes de verificar");
		}
		item.verify(actor.id().orElseThrow(), Instant.now(clock), reason);
		identities.save(item);
		audit.record("ENERLINK_IDENTITY_VERIFIED", "ENERLINK_PORTAL_IDENTITY", id,
				Map.of("equipmentId", equipmentId.toString(), "portal", item.getPortal().name(), "reason", reason.strip()));
		return item;
	}

	@PreAuthorize(InventoryPermissions.EDITORS)
	public EnerlinkPortalIdentity retire(UUID equipmentId, UUID id, long version, String reason) {
		var item = lockedIdentity(equipmentId, id, version);
		item.retire(reason);
		identities.save(item);
		audit.record("ENERLINK_IDENTITY_RETIRED", "ENERLINK_PORTAL_IDENTITY", id,
				Map.of("equipmentId", equipmentId.toString(), "portal", item.getPortal().name(), "reason", reason.strip()));
		return item;
	}

	private EnerlinkPortalIdentity lockedIdentity(UUID equipmentId, UUID id, long version) {
		requireEquipment(equipmentId);
		var item = identities.findById(id).filter(i -> i.getEquipmentId().equals(equipmentId)).orElseThrow(
				() -> new NotFoundException("ENERLINK_IDENTITY_NOT_FOUND", "La asociacion no existe para el equipo"));
		lock(item);
		entityManager.refresh(item);
		item.requireVersion(version);
		return item;
	}
	private void lock(EnerlinkPortalIdentity item) {
		AdvisoryLocks.lockOrdered(entityManager, List.of(AdvisoryLocks.portalPair(item.getPortal(),
				new ExternalKey(item.getNormalizedAsset(), item.getNormalizedCharger()))));
	}
	private com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.Equipment requireEquipment(UUID id) {
		return equipment.findById(id).orElseThrow(() -> new NotFoundException("EQUIPMENT_NOT_FOUND", "El equipo no existe"));
	}
}
