package com.tidsec.sarc_bakend.modules.incident.application.result;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;

/**
 * Una pagina del Registro unificado (feature 012). {@code notice} avisa que un filtro de solo tickets deja fuera las
 * incidencias sin ticket: ellas no tienen prioridad, responsable ni condicion.
 */
public record RegistryPageView(List<Item> items, int page, int size, long totalElements, int totalPages,
		String notice) {

	/** Un codigo buscado anterior al numero inicial configurado: es de la secuencia externa anterior (010). */
	public static final String NOTICE_BEFORE_START = "TICKET_BEFORE_START";

	public static final String NOTICE_TICKET_ONLY_FILTER = "Las incidencias sin ticket no tienen prioridad ni responsable";

	/** {@code kind}: {@code TICKET} o {@code TICKETLESS}; el estado y su etiqueta distinguen cada caso. */
	public record Item(String kind, UUID id, String code, String numberLabel, String state, String stateLabel,
			String elementLabel, String network, ElementClass elementClass, IncidentType incidentType,
			String incidentTypeLabel, Instant reportedAt, Instant lastActivityAt, Priority priority,
			String responsibleName) {
	}
}
