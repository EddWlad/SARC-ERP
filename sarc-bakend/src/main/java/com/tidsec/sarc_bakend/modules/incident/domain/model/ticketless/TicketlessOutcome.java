package com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless;

/** Resultado de una incidencia que se guarda sin ticket (FR-104). */
public enum TicketlessOutcome {

	/** «Resuelta»: exige la acción realizada, cómo se confirmó la solución y la hora de la solución. */
	RESOLVED,
	/** «Sin acción requerida»: exige el motivo y no lleva acción, confirmación ni hora de solución. */
	NO_ACTION_REQUIRED
}
