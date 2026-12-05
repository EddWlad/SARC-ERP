package com.tidsec.sarc_bakend.modules.incident.domain.repository;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.TicketCondition;

/**
 * Filtros, orden y pagina del Registro unificado (feature 012, FR-108 a FR-110). Con ticket o sin ticket, cada caso
 * tiene el mismo flujo, asi que todos los filtros valen para ambos. {@code from} es inclusivo y {@code to} exclusivo,
 * sobre la hora del aviso (T0 del primer episodio). {@code network} es la red conservada en T0, o
 * {@link TicketListQuery#NO_NETWORK}.
 */
public record RegistryQuery(RecordFilter record, Set<RegistryState> states, ElementClass elementClass,
		IncidentType incidentType, String network, UUID equipmentId, String search, Priority priority,
		UUID responsibleId, TicketCondition condition, Instant from, Instant to, Sort sort, int page, int size) {

	/** Cuales casos se listan: todos, solo con ticket o solo sin ticket. */
	public enum RecordFilter {
		ALL, TICKET, TICKETLESS
	}

	/** El estado de una fila: el mismo con ticket o sin ticket. */
	public enum RegistryState {
		OPEN, CLOSED
	}

	public enum SortField {
		REPORTED_AT, CODE, STATE, TYPE, NETWORK, PRIORITY, RESPONSIBLE, LAST_ACTIVITY
	}

	public record Sort(SortField field, boolean descending) {

		/** Por defecto: la hora del aviso, la mas reciente primero. */
		public static Sort byDefault() {
			return new Sort(SortField.REPORTED_AT, true);
		}
	}
}
