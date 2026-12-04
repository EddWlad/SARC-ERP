package com.tidsec.sarc_bakend.modules.incident.api.request;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.api.request.CreateTicketRequest.SiteElementRequest;
import com.tidsec.sarc_bakend.modules.incident.application.command.CreateTicketCommand.SiteElementInput;
import com.tidsec.sarc_bakend.modules.incident.application.command.RegisterTicketlessCommand;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ChatbotScope;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessOutcome;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /ticketless}. El elemento, el tipo y la descripción son los de un ticket; la hora del aviso y
 * el resultado son obligatorios. «Resuelta» exige acción, confirmación y hora de solución; «Sin acción requerida»
 * exige el motivo.
 */
public record RegisterTicketlessRequest(
		@NotNull UUID clientRequestId,
		@NotNull ElementClass elementClass,
		@Schema(nullable = true) UUID equipmentId,
		@Schema(nullable = true) @Size(max = 3) List<UUID> connectorIds,
		@Schema(nullable = true) ChatbotScope chatbotScope,
		@Schema(nullable = true) @Valid SiteElementRequest siteElement,
		@NotNull IncidentType incidentType,
		@NotBlank @Size(max = 500) String description,
		@Schema(nullable = true) ReportOrigin reportOrigin,
		@Schema(nullable = true) @Size(max = 200) String reportOriginDetail,
		@NotNull Instant reportedAt,
		@NotNull TicketlessOutcome outcome,
		@Schema(nullable = true) @Size(max = 500) String actionTaken,
		@Schema(nullable = true) @Size(max = 300) String resolutionConfirmation,
		@Schema(nullable = true) Instant resolvedAt,
		@Schema(nullable = true) @Size(max = 500) String noActionReason,
		@Schema(nullable = true) @Size(max = 300) String openTicketOverrideReason) {

	public RegisterTicketlessCommand toCommand() {
		SiteElementInput site = siteElement == null ? null
				: new SiteElementInput(siteElement.kind(), siteElement.elementName(), siteElement.referenceEquipmentId(),
						siteElement.manualSiteName(), siteElement.manualLocation(), siteElement.manualMapsUrl());
		return new RegisterTicketlessCommand(clientRequestId, elementClass, equipmentId, connectorIds, chatbotScope,
				site, incidentType, description, reportOrigin, reportOriginDetail, reportedAt, outcome, actionTaken,
				resolutionConfirmation, resolvedAt, noActionReason, openTicketOverrideReason);
	}
}
