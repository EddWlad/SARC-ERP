package com.tidsec.sarc_bakend.modules.incident.application.command;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.application.command.CreateTicketCommand.SiteElementInput;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ChatbotScope;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessOutcome;

/**
 * Registrar una incidencia sin ticket (FR-103 a FR-107). Elemento, tipo y descripción como en un ticket; la hora del
 * aviso y el resultado son obligatorios. {@code openTicketOverrideReason} permite registrar aunque haya un ticket
 * abierto del mismo elemento.
 */
public record RegisterTicketlessCommand(UUID clientRequestId, ElementClass elementClass, UUID equipmentId,
		List<UUID> connectorIds, ChatbotScope chatbotScope, SiteElementInput siteElement, IncidentType incidentType,
		String description, ReportOrigin reportOrigin, String reportOriginDetail, Instant reportedAt,
		TicketlessOutcome outcome, String actionTaken, String resolutionConfirmation, Instant resolvedAt,
		String noActionReason, String openTicketOverrideReason) {
}
