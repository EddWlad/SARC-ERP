package com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.EvidenceFormat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Evidencia de una incidencia sin ticket. Una evidencia no se borra; al abrir el ticket se enlaza sin copiar el archivo. */
@Entity
@Table(name = "inc_ticketless_evidence")
public class TicketlessEvidence {

	@Id
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID incidentId;

	@Column(nullable = false, updatable = false)
	private String storageRef;

	@Enumerated(EnumType.STRING)
	@Column(name = "format", nullable = false, updatable = false)
	private EvidenceFormat format;

	@Column(nullable = false, updatable = false)
	private long sizeBytes;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "sha256", nullable = false, updatable = false, length = 64)
	private String sha256;

	@Column(nullable = false, updatable = false)
	private String originalName;

	@Column(updatable = false)
	private String description;

	@Column(updatable = false)
	private UUID uploadedBy;

	@Column(nullable = false, updatable = false)
	private Instant uploadedAt;

	protected TicketlessEvidence() {
	}

	private TicketlessEvidence(UUID id, UUID incidentId, String storageRef, EvidenceFormat format, long sizeBytes,
			String sha256, String originalName, String description, UUID uploadedBy, Instant uploadedAt) {
		this.id = id;
		this.incidentId = incidentId;
		this.storageRef = storageRef;
		this.format = format;
		this.sizeBytes = sizeBytes;
		this.sha256 = sha256;
		this.originalName = originalName;
		this.description = description;
		this.uploadedBy = uploadedBy;
		this.uploadedAt = uploadedAt;
	}

	public static TicketlessEvidence of(UUID id, UUID incidentId, String storageRef, EvidenceFormat format,
			long sizeBytes, String sha256, String originalName, String description, UUID uploadedBy,
			Instant uploadedAt) {
		return new TicketlessEvidence(id, incidentId, storageRef, format, sizeBytes, sha256, originalName,
				description, uploadedBy, uploadedAt);
	}

	public UUID getId() {
		return id;
	}

	public UUID getIncidentId() {
		return incidentId;
	}

	public String getStorageRef() {
		return storageRef;
	}

	public EvidenceFormat getFormat() {
		return format;
	}

	public long getSizeBytes() {
		return sizeBytes;
	}

	public String getSha256() {
		return sha256;
	}

	public String getOriginalName() {
		return originalName;
	}

	public String getDescription() {
		return description;
	}

	public UUID getUploadedBy() {
		return uploadedBy;
	}

	public Instant getUploadedAt() {
		return uploadedAt;
	}
}
