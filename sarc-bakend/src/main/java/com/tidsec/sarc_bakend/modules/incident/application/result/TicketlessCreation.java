package com.tidsec.sarc_bakend.modules.incident.application.result;

import java.util.UUID;

/** Resultado de registrar una incidencia sin ticket; {@code created} es falso en un reintento con el mismo envío. */
public record TicketlessCreation(UUID incidentId, boolean created) {
}
