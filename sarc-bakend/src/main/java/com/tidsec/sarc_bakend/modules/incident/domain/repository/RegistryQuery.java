package com.tidsec.sarc_bakend.modules.incident.domain.repository;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.TicketCondition;

/**
 * Filtros, orden y pagina del Registro unificado (feature 012, FR-108 a FR-110). {@code priority},
 * {@code responsibleId} y {@code condition} solo existen en los tickets: si alguno viene, las incidencias sin ticket
 * quedan fuera. {@code from} es inclusivo y {@code to} exclusivo, sobre la hora del aviso. {@code network} es la red
 * conservada en el registro, o {@link TicketListQuery#NO_NETWORK}. {@code includeAnnulled} es solo para editores.
 */
public record RegistryQuery(RecordFilter record, Set<RegistryState> states, ElementClass elementClass,
		IncidentType incidentType, String network, UUID equipmentId, String search, Priority priority,
		UUID responsibleId, TicketCondition condition, Instant from, Instant to, Sort sort, int page, int size,
		boolean includeAnnulled) {

	/** Cuales casos se listan: todos, solo con ticket o solo sin ticket. */
	public enum RecordFilter {
		ALL, TICKET, TICKETLESS
	}

	/** El estado visible de una fila; una convertida no aparece nunca (su ticket si). */
	public enum RegistryState {
		OPEN, CLOSED, TICKETLESS_RESOLVED, TICKETLESS_NO_ACTION, ANNULLED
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

	/** Si algun filtro solo existe en los tickets. */
	public boolean ticketOnlyFilter() {
		return priority != null || responsibleId != null || condition != null;
	}
}
