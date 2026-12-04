package com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Conector o puesto afectado por una incidencia sin ticket, por identidad (D06) y con su posición al registrar. */
@Embeddable
public class TicketlessConnector {

	@Column(name = "connector_id", nullable = false, updatable = false)
	private UUID connectorId;

	@Column(name = "position_at_report", nullable = false, updatable = false)
	private short positionAtReport;

	protected TicketlessConnector() {
	}

	public TicketlessConnector(UUID connectorId, int positionAtReport) {
		this.connectorId = connectorId;
		this.positionAtReport = (short) positionAtReport;
	}

	public UUID getConnectorId() {
		return connectorId;
	}

	public int getPositionAtReport() {
		return positionAtReport;
	}
}
