package com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless;

import java.time.Instant;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.AffectedElement;

/** Datos para registrar una incidencia sin ticket; el agregado los valida. */
public record NewTicketless(UUID clientRequestId, AffectedElement element, IncidentType incidentType,
		ReportOrigin reportOrigin, String reportOriginDetail, String description, Instant reportedAt,
		TicketlessOutcome outcome, String actionTaken, String resolutionConfirmation, Instant resolvedAt,
		String noActionReason, String duplicateKey, String openTicketOverrideReason, UUID author) {
}
