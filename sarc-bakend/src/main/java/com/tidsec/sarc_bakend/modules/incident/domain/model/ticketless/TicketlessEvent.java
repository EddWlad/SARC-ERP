package com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Una entrada de la historia de solo anexión de una incidencia sin ticket: nunca se actualiza ni se borra (FR-119). */
@Entity
@Table(name = "inc_ticketless_event")
public class TicketlessEvent {

	@Id
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID incidentId;

	@Enumerated(EnumType.STRING)
	@Column(name = "type", nullable = false, updatable = false)
	private TicketlessEventType type;

	@Column(nullable = false, updatable = false)
	private Instant recordedAt;

	@Column(updatable = false)
	private UUID recordedBy;

	@Column(updatable = false)
	private String justification;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb", updatable = false)
	private Map<String, Object> details;

	protected TicketlessEvent() {
	}

	private TicketlessEvent(UUID incidentId, TicketlessEventType type, Instant recordedAt, UUID recordedBy,
			String justification, Map<String, Object> details) {
		this.id = UUID.randomUUID();
		this.incidentId = incidentId;
		this.type = type;
		this.recordedAt = recordedAt;
		this.recordedBy = recordedBy;
		this.justification = justification;
		this.details = details;
	}

	public static TicketlessEvent record(UUID incidentId, TicketlessEventType type, Instant recordedAt,
			UUID recordedBy, String justification, Map<String, Object> details) {
		return new TicketlessEvent(incidentId, type, recordedAt, recordedBy, justification, details);
	}

	public UUID getId() {
		return id;
	}

	public UUID getIncidentId() {
		return incidentId;
	}

	public TicketlessEventType getType() {
		return type;
	}

	public Instant getRecordedAt() {
		return recordedAt;
	}

	public UUID getRecordedBy() {
		return recordedBy;
	}

	public String getJustification() {
		return justification;
	}

	public Map<String, Object> getDetails() {
		return details;
	}
}
