package com.tidsec.sarc_bakend.modules.incident.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.incident.domain.IncidentErrors;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.EventType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.Ticket;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.TicketEvent;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketEventRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;

/**
 * Da numero de ticket a una incidencia registrada sin ticket (feature 012). El caso no cambia: conserva su T0, sus
 * hitos, su cronologia, sus evidencias y su estado; solo toma el siguiente numero del contador, con el mismo control de
 * ambiente y configuracion que al crear. Dos solicitudes a la vez no consumen dos numeros: la segunda llega con una
 * version vieja y se deshace, devolviendo su numero.
 */
@Service
@PreAuthorize(IncidentPermissions.EDITORS)
public class TicketNumberAssignmentService {

	private final TicketLoader loader;
	private final TicketRepository tickets;
	private final TicketEventRepository events;
	private final TicketOpening opening;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final Clock clock;

	TicketNumberAssignmentService(TicketLoader loader, TicketRepository tickets, TicketEventRepository events,
			TicketOpening opening, AuditTrail audit, CurrentActor actor, Clock clock) {
		this.loader = loader;
		this.tickets = tickets;
		this.events = events;
		this.opening = opening;
		this.audit = audit;
		this.actor = actor;
		this.clock = clock;
	}

	@Transactional
	public void assign(UUID ticketId, long version) {
		Ticket ticket = loader.load(ticketId, version);
		String before = ticket.reference();
		if (ticket.hasTicket()) {
			throw IncidentErrors.ticketAlreadyNumbered(before);
		}
		Instant now = Instant.now(clock);
		int number = opening.nextNumber();
		ticket.assignNumber(number, now);
		tickets.save(ticket);
		UUID author = actor.id().orElse(null);
		events.save(TicketEvent.record(ticket.getId(), ticket.latestEpisode().getId(), EventType.TICKET_NUMBER_ASSIGNED,
				now, now, author, false, null, null, null, Map.of("number", number, "previousReference", before), false));
		audit.record("TICKET_NUMBER_ASSIGNED", "INCIDENT_TICKET", ticket.getId(),
				Map.of("code", ticket.reference(), "previousReference", before));
	}
}
