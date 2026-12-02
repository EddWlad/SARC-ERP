package com.tidsec.sarc_bakend.modules.consumption.domain.model.batch;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Una peticion aceptada crea exactamente una arista inmutable del linaje. */
@Entity
@Table(name = "energy_import_succession")
public class ImportBatchSuccession {

	public enum Reason { PORTAL_CHANGED, LEGACY_CONTINUATION }

	@Id
	@Column(name = "successor_id", nullable = false, updatable = false)
	private UUID successorId;
	@Column(name = "root_id", nullable = false, updatable = false)
	private UUID rootId;
	@Column(name = "predecessor_id", nullable = false, updatable = false, unique = true)
	private UUID predecessorId;
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 30)
	private Reason reason;
	@Column(name = "predecessor_version", nullable = false, updatable = false)
	private long predecessorVersion;
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private EnerlinkPortal portal;
	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected ImportBatchSuccession() { }

	public ImportBatchSuccession(UUID successorId, UUID rootId, UUID predecessorId, Reason reason,
			long predecessorVersion, EnerlinkPortal portal, UUID createdBy, Instant createdAt) {
		this.successorId = Objects.requireNonNull(successorId);
		this.rootId = Objects.requireNonNull(rootId);
		this.predecessorId = Objects.requireNonNull(predecessorId);
		if (successorId.equals(predecessorId)) throw new IllegalArgumentException("Un lote no puede sucederse a si mismo");
		this.reason = Objects.requireNonNull(reason);
		this.predecessorVersion = predecessorVersion;
		this.portal = Objects.requireNonNull(portal);
		this.createdBy = Objects.requireNonNull(createdBy);
		this.createdAt = Objects.requireNonNull(createdAt);
	}

	public UUID getSuccessorId() { return successorId; }
	public UUID getRootId() { return rootId; }
	public UUID getPredecessorId() { return predecessorId; }
	public Reason getReason() { return reason; }
	public long getPredecessorVersion() { return predecessorVersion; }
	public EnerlinkPortal getPortal() { return portal; }
	public UUID getCreatedBy() { return createdBy; }
	public Instant getCreatedAt() { return createdAt; }
}
