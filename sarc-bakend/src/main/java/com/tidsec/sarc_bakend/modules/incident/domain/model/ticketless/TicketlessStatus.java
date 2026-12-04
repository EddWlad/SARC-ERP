package com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless;

/** Estado de una incidencia sin ticket; independiente del resultado, que no se pierde al anular o convertir. */
public enum TicketlessStatus {

	RECORDED,
	/** Final: se anuló con motivo. */
	ANNULLED,
	/** Final: se abrió un ticket desde ella. */
	CONVERTED;

	/** Solo una incidencia registrada admite corrección, evidencia o apertura de ticket. */
	public boolean editable() {
		return this == RECORDED;
	}
}
