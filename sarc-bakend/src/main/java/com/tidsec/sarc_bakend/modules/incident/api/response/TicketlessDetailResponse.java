package com.tidsec.sarc_bakend.modules.incident.api.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessDetailView;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.EvidenceFormat;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEventType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessOutcome;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** Detalle de una incidencia sin ticket (contracts/incidents-registry-api.md §4). */
public record TicketlessDetailResponse(UUID id, TicketlessStatus status, TicketlessOutcome outcome,
		String stateLabel, Element element, IncidentType incidentType, String incidentTypeLabel,
		ReportOrigin reportOrigin, @Schema(nullable = true) String reportOriginDetail, String description,
		Instant reportedAt, @Schema(nullable = true) String actionTaken,
		@Schema(nullable = true) String resolutionConfirmation, @Schema(nullable = true) Instant resolvedAt,
		@Schema(nullable = true) String noActionReason, @Schema(nullable = true) String openTicketOverrideReason,
		@Schema(nullable = true) ConvertedTicket convertedTicket, @Schema(nullable = true) Annulment annulment,
		List<Evidence> evidence, List<History> history, long version, Permissions permissions) {

	public record Element(ElementClass elementClass, String label, @Schema(nullable = true) String network,
			List<Integer> connectors) {
	}

	public record ConvertedTicket(UUID id, String code, Instant openedAt, @Schema(nullable = true) String openedBy) {
	}

	public record Annulment(Instant annulledAt, @Schema(nullable = true) String annulledBy, String reason) {
	}

	public record Evidence(UUID id, EvidenceFormat format, String originalName,
			@Schema(nullable = true) String description, Instant uploadedAt,
			@Schema(nullable = true) String uploadedBy) {
	}

	public record History(TicketlessEventType type, Instant recordedAt, @Schema(nullable = true) String recordedBy,
			@Schema(nullable = true) String justification, @Schema(nullable = true) Map<String, Object> details) {
	}

	public record Permissions(boolean canEdit, boolean canOpenTicket) {
	}

	public static TicketlessDetailResponse from(TicketlessDetailView view) {
		var element = view.element();
		var converted = view.convertedTicket();
		var annulment = view.annulment();
		return new TicketlessDetailResponse(view.id(), view.status(), view.outcome(), view.stateLabel(),
				new Element(element.elementClass(), element.label(), element.network(), element.connectors()),
				view.incidentType(), view.incidentTypeLabel(), view.reportOrigin(), view.reportOriginDetail(),
				view.description(), view.reportedAt(), view.actionTaken(), view.resolutionConfirmation(),
				view.resolvedAt(), view.noActionReason(), view.openTicketOverrideReason(),
				converted == null ? null
						: new ConvertedTicket(converted.id(), converted.code(), converted.openedAt(),
								converted.openedBy()),
				annulment == null ? null
						: new Annulment(annulment.annulledAt(), annulment.annulledBy(), annulment.reason()),
				view.evidence().stream().map(item -> new Evidence(item.id(), item.format(), item.originalName(),
						item.description(), item.uploadedAt(), item.uploadedBy())).toList(),
				view.history().stream().map(item -> new History(item.type(), item.recordedAt(), item.recordedBy(),
						item.justification(), item.details())).toList(),
				view.version(), new Permissions(view.canEdit(), view.canOpenTicket()));
	}
}
