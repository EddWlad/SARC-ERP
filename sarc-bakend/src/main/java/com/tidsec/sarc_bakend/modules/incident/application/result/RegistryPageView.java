package com.tidsec.sarc_bakend.modules.incident.application.result;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;

/**
 * Una pagina del Registro unificado (feature 012). {@code notice} avisa que un codigo buscado es anterior al numero
 * inicial configurado.
 */
public record RegistryPageView(List<Item> items, int page, int size, long totalElements, int totalPages,
		String notice) {

	/** Un codigo buscado anterior al numero inicial configurado: es de la secuencia externa anterior (010). */
	public static final String NOTICE_BEFORE_START = "TICKET_BEFORE_START";

	/** {@code kind}: {@code TICKET} o {@code TICKETLESS}; ambos abren el mismo detalle. */
	public record Item(String kind, UUID id, String code, String numberLabel, String state, String stateLabel,
			String elementLabel, String network, ElementClass elementClass, IncidentType incidentType,
			String incidentTypeLabel, Instant reportedAt, Instant lastActivityAt, Priority priority,
			String responsibleName) {
	}
}
