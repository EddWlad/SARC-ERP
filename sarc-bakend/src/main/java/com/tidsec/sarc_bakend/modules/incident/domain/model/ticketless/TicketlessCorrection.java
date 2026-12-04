package com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless;

import java.time.Instant;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;

/**
 * Cambios de una corrección (FR-114). Un campo nulo no cambia. El elemento afectado no se corrige: se anula y se
 * registra otra incidencia. Cambiar el resultado reinicia los campos de la otra rama antes de validar.
 */
public record TicketlessCorrection(String description, ReportOrigin reportOrigin, String reportOriginDetail,
		IncidentType incidentType, Instant reportedAt, TicketlessOutcome outcome, String actionTaken,
		String resolutionConfirmation, Instant resolvedAt, String noActionReason) {
}
