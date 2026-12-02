package com.tidsec.sarc_bakend.modules.inventory.domain.model.equipment;

import java.time.Instant;
import java.util.UUID;

import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.catalog.ExternalKey;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.persistence.BaseAuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Candidato independiente por portal para el par completo de Enerlink. */
@Entity
@Table(name = "asset_enerlink_portal_identity")
public class EnerlinkPortalIdentity extends BaseAuditableEntity {
	public enum State { PROPOSED, VERIFIED, RETIRED }
	@Enumerated(EnumType.STRING) @Column(nullable = false, updatable = false, length = 20)
	private EnerlinkPortal portal;
	@Column(nullable = false, updatable = false) private UUID equipmentId;
	@Column(nullable = false, updatable = false, length = 100) private String assetName;
	@Column(nullable = false, updatable = false, length = 150) private String chargerName;
	@Column(nullable = false, updatable = false, length = 300) private String normalizedAsset;
	@Column(nullable = false, updatable = false, length = 450) private String normalizedCharger;
	@Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private State state;
	@Column(updatable = false) private UUID legacyIdentityId;
	private UUID verifiedBy;
	private Instant verifiedAt;
	@Column(length = 500) private String verificationReason;

	protected EnerlinkPortalIdentity() { }
	private EnerlinkPortalIdentity(UUID id) { super(id); }

	public static EnerlinkPortalIdentity propose(UUID equipmentId, EnerlinkPortal portal, String asset, String charger,
			UUID legacyIdentityId) {
		if (equipmentId == null || portal == null) throw invalid();
		EnerlinkPortalIdentity item = new EnerlinkPortalIdentity(UUID.randomUUID());
		item.equipmentId = equipmentId;
		item.portal = portal;
		item.assetName = required(asset, 100);
		item.chargerName = required(charger, 150);
		item.normalizedAsset = required(ExternalKey.normalizeComponent(item.assetName), 300);
		item.normalizedCharger = required(ExternalKey.normalizeComponent(item.chargerName), 450);
		item.state = State.PROPOSED;
		item.legacyIdentityId = legacyIdentityId;
		return item;
	}

	public void verify(UUID actor, Instant at, String reason) {
		if (state != State.PROPOSED) throw invalid();
		this.verifiedBy = java.util.Objects.requireNonNull(actor);
		this.verifiedAt = java.util.Objects.requireNonNull(at);
		this.verificationReason = required(reason, 500);
		this.state = State.VERIFIED;
	}
	public void retire(String reason) {
		required(reason, 500);
		if (state == State.RETIRED) throw invalid();
		state = State.RETIRED;
	}
	private static String required(String value, int max) {
		String text = value == null ? "" : value.strip();
		if (text.isEmpty() || text.length() > max) throw invalid();
		return text;
	}
	private static BusinessRuleException invalid() {
		return new BusinessRuleException("INVALID_PORTAL_IDENTITY", "La asociacion o su evidencia no es valida");
	}
	public EnerlinkPortal getPortal() { return portal; }
	public UUID getEquipmentId() { return equipmentId; }
	public String getAssetName() { return assetName; }
	public String getChargerName() { return chargerName; }
	public String getNormalizedAsset() { return normalizedAsset; }
	public String getNormalizedCharger() { return normalizedCharger; }
	public State getState() { return state; }
	public UUID getLegacyIdentityId() { return legacyIdentityId; }
	public UUID getVerifiedBy() { return verifiedBy; }
	public Instant getVerifiedAt() { return verifiedAt; }
	public String getVerificationReason() { return verificationReason; }
}
