package com.tidsec.sarc_bakend.modules.incident.application.command;

import java.time.Instant;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;

/**
 * Abrir un ticket desde una incidencia registrada sin ticket (FR-111, FR-113). {@code version} es la que leyo quien
 * abre; {@code clientRequestId} identifica el envio para que un reintento no consuma otro numero. Sin {@code t0} se
 * usa la hora del aviso, y sin {@code priority} la propuesta por el tipo.
 */
public record OpenTicketFromTicketlessCommand(UUID incidentId, UUID clientRequestId, long version, Priority priority,
		String priorityReason, Instant t0, String t0Reason, String duplicateOverrideReason) {
}
