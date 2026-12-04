package com.tidsec.sarc_bakend.modules.incident.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.incident.application.command.CreateTicketCommand;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketCreation;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentErrors;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentLabels;
import com.tidsec.sarc_bakend.modules.incident.domain.model.numbering.TicketCode;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.AffectedElement;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.DuplicateKey;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.Ticket;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketRepository;

/**
 * Crea un ticket en una sola transaccion (FR-010 a FR-019): idempotencia, elemento validado y aviso de duplicado; el
 * resto (numero consecutivo, prioridad propuesta, T0, version de referencias, evento y auditoria) lo hace
 * {@link TicketOpening}. Si cualquier paso falla, el numero tomado vuelve: no hay huecos.
 */
@Service
@PreAuthorize(IncidentPermissions.EDITORS)
public class TicketCreationService {

	private final TicketRepository tickets;
	private final AffectedElementResolver resolver;
	private final TicketOpening opening;

	TicketCreationService(TicketRepository tickets, AffectedElementResolver resolver, TicketOpening opening) {
		this.tickets = tickets;
		this.resolver = resolver;
		this.opening = opening;
	}

	@Transactional
	public TicketCreation create(CreateTicketCommand command) {
		// 1) Un envio repetido devuelve el mismo ticket y no consume otro numero.
		Optional<Ticket> existing = tickets.findByClientRequestId(command.clientRequestId());
		if (existing.isPresent()) {
			return new TicketCreation(existing.get().getId(), false);
		}
		// 2) El elemento y el tipo.
		AffectedElement element = element(command);
		if (!command.incidentType().allowedFor(element.elementClass())) {
			throw IncidentErrors.elementInvalid("El tipo de incidencia no corresponde a este elemento");
		}
		requireOriginDetail(command.reportOrigin(), command.reportOriginDetail());
		// 3) Aviso de duplicado: no bloquea si el analista da un motivo, que se audita.
		String duplicateKey = DuplicateKey.of(element);
		String override = blankToNull(command.duplicateOverrideReason());
		if (override != null && override.length() > 300) {
			throw IncidentErrors.elementInvalid("El motivo para crear un duplicado admite hasta 300 caracteres");
		}
		List<Ticket> open = tickets.findOpenByDuplicateKey(duplicateKey);
		if (!open.isEmpty() && override == null) {
			throw IncidentErrors.openDuplicate(open.stream().map(this::openMatch).toList());
		}
		// 4) Numero, T0, prioridad, ticket, evento y auditoria.
		Ticket ticket = opening.open(new TicketOpening.Request(command.clientRequestId(), element,
				command.incidentType(), command.reportOrigin(), command.reportOriginDetail(), command.description(),
				command.priority(), command.priorityReason(), command.t0(), command.t0Reason(), duplicateKey, override,
				null));
		return new TicketCreation(ticket.getId(), true);
	}

	private AffectedElement element(CreateTicketCommand command) {
		return resolver.resolve(command.elementClass(), command.equipmentId(), command.connectorIds(),
				command.chatbotScope(), command.siteElement());
	}

	private static void requireOriginDetail(ReportOrigin origin, String detail) {
		if (origin == ReportOrigin.OTHER && blankToNull(detail) == null) {
			throw IncidentErrors.elementInvalid("«Otro» como origen del aviso exige un detalle");
		}
	}

	private Map<String, Object> openMatch(Ticket ticket) {
		Map<String, Object> match = new HashMap<>();
		match.put("id", ticket.getId().toString());
		match.put("code", new TicketCode(ticket.getTicketNumber()).text());
		match.put("incidentTypeLabel", IncidentLabels.type(ticket.getIncidentType()));
		match.put("priority", ticket.getPriority().name());
		match.put("createdAt", ticket.getCreatedAt() == null ? null : ticket.getCreatedAt().toString());
		return match;
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.strip();
	}
}
