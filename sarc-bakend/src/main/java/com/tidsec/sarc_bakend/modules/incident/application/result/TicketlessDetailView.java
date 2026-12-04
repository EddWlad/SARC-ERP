package com.tidsec.sarc_bakend.modules.incident.application.result;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.EvidenceFormat;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEventType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessOutcome;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessStatus;

/** Detalle de una incidencia sin ticket tal como se muestra (contracts/incidents-registry-api.md §4). */
public record TicketlessDetailView(UUID id, TicketlessStatus status, TicketlessOutcome outcome, String stateLabel,
		ElementView element, IncidentType incidentType, String incidentTypeLabel, ReportOrigin reportOrigin,
		String reportOriginDetail, String description, Instant reportedAt, String actionTaken,
		String resolutionConfirmation, Instant resolvedAt, String noActionReason, String openTicketOverrideReason,
		ConvertedView convertedTicket, AnnulmentView annulment, List<EvidenceView> evidence,
		List<HistoryView> history, long version, boolean canEdit, boolean canOpenTicket) {

	public record ElementView(ElementClass elementClass, String label, String network, List<Integer> connectors) {
	}

	public record ConvertedView(UUID id, String code, Instant openedAt, String openedBy) {
	}

	public record AnnulmentView(Instant annulledAt, String annulledBy, String reason) {
	}

	public record EvidenceView(UUID id, EvidenceFormat format, String originalName, String description,
			Instant uploadedAt, String uploadedBy) {
	}

	public record HistoryView(TicketlessEventType type, Instant recordedAt, String recordedBy, String justification,
			Map<String, Object> details) {
	}
}
