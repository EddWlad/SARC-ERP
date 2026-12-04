package com.tidsec.sarc_bakend.modules.incident.api.request;

import java.time.Instant;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.application.command.OpenTicketFromTicketlessCommand;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /ticketless/{id}/open-ticket}. {@code t0} nulo usa la hora del aviso; {@code priority} nula,
 * la prioridad propuesta por el tipo; un valor distinto exige su motivo, igual que al crear un ticket.
 */
public record OpenTicketFromTicketlessRequest(
		@NotNull UUID clientRequestId,
		@NotNull Long version,
		@Schema(nullable = true) Priority priority,
		@Schema(nullable = true) @Size(max = 500) String priorityReason,
		@Schema(nullable = true) Instant t0,
		@Schema(nullable = true) @Size(max = 500) String t0Reason,
		@Schema(nullable = true) @Size(max = 300) String duplicateOverrideReason) {

	public OpenTicketFromTicketlessCommand toCommand(UUID incidentId) {
		return new OpenTicketFromTicketlessCommand(incidentId, clientRequestId, version, priority, priorityReason, t0,
				t0Reason, duplicateOverrideReason);
	}
}
