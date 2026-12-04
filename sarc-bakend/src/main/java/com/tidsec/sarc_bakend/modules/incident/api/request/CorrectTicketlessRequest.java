package com.tidsec.sarc_bakend.modules.incident.api.request;

import java.time.Instant;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessCorrection;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessOutcome;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /ticketless/{id}/corrections}. La justificación es obligatoria; un campo ausente no cambia.
 * El elemento afectado no se corrige.
 */
public record CorrectTicketlessRequest(
		@NotNull Long version,
		@Schema(nullable = true) @Size(max = 500) String justification,
		@NotNull @Valid Changes changes) {

	public record Changes(
			@Schema(nullable = true) @Size(max = 500) String description,
			@Schema(nullable = true) ReportOrigin reportOrigin,
			@Schema(nullable = true) @Size(max = 200) String reportOriginDetail,
			@Schema(nullable = true) IncidentType incidentType,
			@Schema(nullable = true) Instant reportedAt,
			@Schema(nullable = true) TicketlessOutcome outcome,
			@Schema(nullable = true) @Size(max = 500) String actionTaken,
			@Schema(nullable = true) @Size(max = 300) String resolutionConfirmation,
			@Schema(nullable = true) Instant resolvedAt,
			@Schema(nullable = true) @Size(max = 500) String noActionReason) {

		TicketlessCorrection toCorrection() {
			return new TicketlessCorrection(description, reportOrigin, reportOriginDetail, incidentType, reportedAt,
					outcome, actionTaken, resolutionConfirmation, resolvedAt, noActionReason);
		}
	}

	public TicketlessCorrection toCorrection() {
		return changes.toCorrection();
	}
}
