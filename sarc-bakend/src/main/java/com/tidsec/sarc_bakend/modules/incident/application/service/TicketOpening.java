package com.tidsec.sarc_bakend.modules.incident.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.tidsec.sarc_bakend.modules.incident.application.port.IncidentSettings;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentErrors;
import com.tidsec.sarc_bakend.modules.incident.domain.model.numbering.TicketNumbering;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReferenceVersion;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.AffectedElement;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.EventType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.NewTicket;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.Ticket;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.TicketEvent;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketEventRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketNumberingRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.security.IncidentStaffDirectory;

/**
 * El nucleo de abrir un caso, con ticket (010) o sin ticket (012): ambiente y numeracion (solo con ticket), T0,
 * version de referencias, prioridad propuesta, el caso, su evento {@code TICKET_CREATED} y la auditoria. Sin ticket el
 * flujo es el mismo, con sus hitos T0 a T4, y no se toma ningun numero. Recibe el elemento ya validado y se ejecuta dentro de la transaccion del
 * llamador: si algo falla, el numero tomado vuelve y no queda hueco.
 */
@Service
class TicketOpening {

	private static final int MAX_AUDIT_VALUE = 500;

	/** Lo que decide quien abre el caso; {@code withTicket} en falso no toma numero. */
	record Request(UUID clientRequestId, AffectedElement element, IncidentType type, ReportOrigin origin,
			String originDetail, String description, Priority priority, String priorityReason, Instant t0,
			String t0Reason, String duplicateKey, String duplicateOverrideReason, boolean withTicket) {
	}

	private final TicketRepository tickets;
	private final TicketEventRepository events;
	private final TicketNumberingRepository numbering;
	private final IncidentSettings settings;
	private final IncidentStaffDirectory staff;
	private final ReferenceCatalog references;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final Clock clock;

	TicketOpening(TicketRepository tickets, TicketEventRepository events, TicketNumberingRepository numbering,
			IncidentSettings settings, IncidentStaffDirectory staff, ReferenceCatalog references, AuditTrail audit,
			CurrentActor actor, Clock clock) {
		this.tickets = tickets;
		this.events = events;
		this.numbering = numbering;
		this.settings = settings;
		this.staff = staff;
		this.references = references;
		this.audit = audit;
		this.actor = actor;
		this.clock = clock;
	}

	Ticket open(Request request) {
		// Numeracion, solo con ticket: primero el ambiente, despues la configuracion, y solo entonces el numero.
		Integer number = request.withTicket() ? nextNumber() : null;
		// T0 y version de referencias, prioridad propuesta.
		Instant now = Instant.now(clock);
		Instant t0 = request.t0() == null ? now : request.t0();
		ReferenceVersion version = references.versionAt(t0);
		Priority proposed = references.proposedPriority(version, request.type());
		Priority priority = request.priority() == null ? proposed : request.priority();
		String priorityReason = blankToNull(request.priorityReason());
		if (priority != proposed && priorityReason == null) {
			throw IncidentErrors.priorityReasonRequired();
		}
		// El responsable inicial es el autor.
		UUID author = actor.id().orElseThrow(IncidentErrors::responsibleInvalid);
		String authorName = staff.namesOf(Set.of(author)).getOrDefault(author, "Sin nombre");
		String override = request.duplicateOverrideReason();
		Ticket ticket = tickets.save(Ticket.open(new NewTicket(number, request.clientRequestId(), request.element(),
				request.type(), request.origin(), blankToNull(request.originDetail()), request.description().strip(),
				priority, author, authorName, request.duplicateKey(), override, t0, blankToNull(request.t0Reason()),
				version.getId(), author, now)));
		// El evento de creacion alimenta la campana futura (FR-096).
		events.save(TicketEvent.record(ticket.getId(), ticket.latestEpisode().getId(), EventType.TICKET_CREATED, now, now,
				author, false, null, null, null, eventDetails(number, ticket, proposed, priorityReason, override),
				EventType.TICKET_CREATED.isNotifiable(priority)));
		audit.record("TICKET_CREATED", "INCIDENT_TICKET", ticket.getId(),
				auditDetails(ticket, override != null));
		return ticket;
	}

	/** El ambiente se comprueba antes que la configuracion (research R2); despues se toma el numero. */
	int nextNumber() {
		Optional<String> expected = settings.expectedNumberingEnvironment();
		TicketNumbering current = numbering.current();
		if (expected.isEmpty() || (current.environment() != null && !expected.get().equals(current.environment()))) {
			throw IncidentErrors.numberingEnvironmentMismatchOnCreate();
		}
		if (!current.configured()) {
			throw IncidentErrors.numberingNotConfigured();
		}
		return numbering.nextNumber().orElseThrow(IncidentErrors::numberingNotConfigured);
	}

	private static Map<String, Object> eventDetails(Integer number, Ticket ticket, Priority proposed, String priorityReason,
			String override) {
		Map<String, Object> details = new HashMap<>();
		if (number != null) {
			details.put("number", number);
		}
		details.put("withTicket", number != null);
		details.put("incidentType", ticket.getIncidentType().name());
		details.put("priority", ticket.getPriority().name());
		details.put("proposedPriority", proposed.name());
		if (priorityReason != null) {
			details.put("priorityReason", cut(priorityReason));
		}
		if (override != null) {
			details.put("duplicateOverrideReason", cut(override));
		}
		return details;
	}

	private static Map<String, String> auditDetails(Ticket ticket, boolean overrodeDuplicate) {
		Map<String, String> details = new HashMap<>();
		details.put("code", ticket.reference());
		details.put("withTicket", Boolean.toString(ticket.hasTicket()));
		details.put("elementClass", ticket.getElementClass().name());
		details.put("incidentType", ticket.getIncidentType().name());
		details.put("priority", ticket.getPriority().name());
		details.put("duplicateOverride", Boolean.toString(overrodeDuplicate));
		if (overrodeDuplicate) {
			details.put("duplicateOverrideReason", cut(ticket.getDuplicateOverrideReason()));
		}
		return details;
	}

	private static String cut(String text) {
		return text == null || text.length() <= MAX_AUDIT_VALUE ? text : text.substring(0, MAX_AUDIT_VALUE);
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.strip();
	}
}
