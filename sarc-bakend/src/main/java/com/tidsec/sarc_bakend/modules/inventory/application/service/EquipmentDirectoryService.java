package com.tidsec.sarc_bakend.modules.inventory.application.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.Equipment;
import com.tidsec.sarc_bakend.modules.inventory.domain.model.externalidentity.ExternalIdentity;
import com.tidsec.sarc_bakend.modules.inventory.domain.repository.EquipmentRepository;
import com.tidsec.sarc_bakend.modules.inventory.domain.repository.EnerlinkPortalIdentityRepository;
import com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment.EnerlinkPortalIdentity;
import com.tidsec.sarc_bakend.modules.inventory.domain.repository.ExternalIdentityRepository;
import com.tidsec.sarc_bakend.shared.catalog.EquipmentDirectory;
import com.tidsec.sarc_bakend.shared.catalog.EquipmentReference;
import com.tidsec.sarc_bakend.shared.catalog.ExternalKey;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkIdentityMatch;
import com.tidsec.sarc_bakend.shared.catalog.IdentityMatch;
import com.tidsec.sarc_bakend.shared.domain.ExternalPlatform;

/** Implementacion del puerto publico {@link EquipmentDirectory} con los datos del inventario. */
@Service
@Transactional(readOnly = true)
class EquipmentDirectoryService implements EquipmentDirectory {

	private final EquipmentRepository equipment;
	private final ExternalIdentityRepository identities;
	private final EnerlinkPortalIdentityRepository portalIdentities;

	EquipmentDirectoryService(EquipmentRepository equipment, ExternalIdentityRepository identities,
			EnerlinkPortalIdentityRepository portalIdentities) {
		this.equipment = equipment;
		this.identities = identities;
		this.portalIdentities = portalIdentities;
	}

	@Override
	public Map<ExternalKey, EnerlinkIdentityMatch> matchEnerlinkIdentities(EnerlinkPortal portal, Collection<ExternalKey> keys) {
		if (keys.isEmpty()) return Map.of();
		java.util.Objects.requireNonNull(portal);
		Map<String, List<EnerlinkPortalIdentity>> byKey = portalIdentities.findActiveByPortal(portal).stream()
				.collect(Collectors.groupingBy(i -> new ExternalKey(i.getNormalizedAsset(), i.getNormalizedCharger()).comparable()));
		Map<UUID, EquipmentReference> references = findByIds(byKey.values().stream().flatMap(List::stream)
				.map(EnerlinkPortalIdentity::getEquipmentId).distinct().toList());
		Map<ExternalKey, EnerlinkIdentityMatch> result = new HashMap<>();
		for (ExternalKey key : keys) {
			if (!key.isComplete()) {
				result.put(key, new EnerlinkIdentityMatch(EnerlinkIdentityMatch.Status.INCOMPLETE, null, null));
				continue;
			}
			var matches = byKey.getOrDefault(key.comparable(), List.of());
			var owners = matches.stream().map(EnerlinkPortalIdentity::getEquipmentId).distinct().toList();
			if (owners.size() > 1) result.put(key, new EnerlinkIdentityMatch(EnerlinkIdentityMatch.Status.AMBIGUOUS, null, null));
			else if (matches.isEmpty()) result.put(key, new EnerlinkIdentityMatch(EnerlinkIdentityMatch.Status.NOT_REGISTERED, null, null));
			else if (matches.getFirst().getState() != EnerlinkPortalIdentity.State.VERIFIED)
				result.put(key, new EnerlinkIdentityMatch(EnerlinkIdentityMatch.Status.NOT_VERIFIED, null, null));
			else {
				var item = matches.getFirst();
				var reference = references.get(item.getEquipmentId());
				if (reference == null) throw new IllegalStateException("Asociacion sin equipo");
				result.put(key, new EnerlinkIdentityMatch(EnerlinkIdentityMatch.Status.UNIQUE, reference, item.getId()));
			}
		}
		return result;
	}

	@Override
	public Map<String, EquipmentReference> findBySerials(Collection<String> serials) {
		Map<String, String> requestedByNormalized = new HashMap<>();
		for (String serial : serials) {
			String normalized = Equipment.normalizeIdentifier(serial);
			if (normalized != null) {
				requestedByNormalized.putIfAbsent(normalized, serial);
			}
		}
		if (requestedByNormalized.isEmpty()) {
			return Map.of();
		}
		return equipment.findBySerials(requestedByNormalized.keySet()).stream()
				.collect(Collectors.toMap(found -> requestedByNormalized.get(found.getSerial()),
						EquipmentDirectoryService::reference));
	}

	@Override
	public Map<ExternalKey, EquipmentReference> findByVerifiedIdentities(ExternalPlatform platform,
			Collection<ExternalKey> keys) {
		// La comparacion ignora tildes, y PostgreSQL no lo hace sin la extension unaccent: por eso se
		// cargan las verificadas de la plataforma (cientos), pero solo si hay algo que buscar.
		if (keys.isEmpty()) {
			return Map.of();
		}
		Map<String, UUID> equipmentByKey = new HashMap<>();
		for (ExternalIdentity identity : identities.findVerified(platform)) {
			equipmentByKey.put(new ExternalKey(identity.getScope(), identity.getExternalId()).comparable(),
					identity.getEquipmentId());
		}
		Map<ExternalKey, UUID> matched = new HashMap<>();
		for (ExternalKey key : keys) {
			UUID equipmentId = equipmentByKey.get(key.comparable());
			if (equipmentId != null) {
				matched.put(key, equipmentId);
			}
		}
		Map<UUID, EquipmentReference> references = findByIds(matched.values());
		Map<ExternalKey, EquipmentReference> result = new HashMap<>();
		matched.forEach((key, id) -> result.put(key, references.get(id)));
		return result;
	}

	@Override
	public Map<ExternalKey, IdentityMatch> matchIdentities(ExternalPlatform platform, Collection<ExternalKey> keys) {
		return match(platform, keys, ExternalKey::comparable,
				identity -> new ExternalKey(identity.getScope(), identity.getExternalId()).comparable());
	}

	@Override
	public Map<String, IdentityMatch> matchExternalIds(ExternalPlatform platform, Collection<String> externalIds) {
		return match(platform, externalIds, id -> new ExternalKey("", id).comparable(),
				identity -> new ExternalKey("", identity.getExternalId()).comparable());
	}

	/** Una clave es confiable si sus identidades verificadas apuntan a un solo equipo. */
	private <K> Map<K, IdentityMatch> match(ExternalPlatform platform, Collection<K> keys,
			Function<K, String> comparable, Function<ExternalIdentity, String> identityKey) {
		if (keys.isEmpty()) {
			return Map.of();
		}
		Map<String, List<ExternalIdentity>> byKey = identities.findByPlatform(platform).stream()
				.collect(Collectors.groupingBy(identityKey));
		Map<K, Set<UUID>> verified = new HashMap<>();
		for (K key : keys) {
			verified.put(key, byKey.getOrDefault(comparable.apply(key), List.of()).stream()
					.filter(ExternalIdentity::isVerified).map(ExternalIdentity::getEquipmentId)
					.collect(Collectors.toSet()));
		}
		Map<UUID, EquipmentReference> references = findByIds(verified.values().stream()
				.filter(owners -> owners.size() == 1).flatMap(Set::stream).distinct().toList());
		Map<K, IdentityMatch> matches = new HashMap<>();
		verified.forEach((key, owners) -> {
			if (owners.size() == 1) {
				matches.put(key, new IdentityMatch(IdentityMatch.Status.UNIQUE, references.get(owners.iterator().next())));
			}
			else if (owners.size() > 1) {
				matches.put(key, new IdentityMatch(IdentityMatch.Status.AMBIGUOUS, null));
			}
			else {
				matches.put(key, new IdentityMatch(byKey.containsKey(comparable.apply(key))
						? IdentityMatch.Status.NOT_VERIFIED : IdentityMatch.Status.NOT_REGISTERED, null));
			}
		});
		return matches;
	}

	@Override
	public Map<UUID, EquipmentReference> findByIds(Collection<UUID> ids) {
		if (ids.isEmpty()) {
			return Map.of();
		}
		List<Equipment> found = equipment.findAllById(Set.copyOf(ids));
		return found.stream().map(EquipmentDirectoryService::reference)
				.collect(Collectors.toMap(EquipmentReference::id, Function.identity()));
	}

	private static EquipmentReference reference(Equipment item) {
		return new EquipmentReference(item.getId(), item.getNetwork(), item.getType(), item.getName(),
				item.getAssignedCode());
	}
}
