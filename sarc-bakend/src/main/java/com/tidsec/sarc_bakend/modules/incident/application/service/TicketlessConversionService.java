package com.tidsec.sarc_bakend.modules.incident.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.tidsec.sarc_bakend.modules.incident.application.command.OpenTicketFromTicketlessCommand;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketCreation;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentErrors;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentLabels;
import com.tidsec.sarc_bakend.modules.incident.domain.model.numbering.TicketCode;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.EventType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.Evidence;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.EvidencePurpose;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.Ticket;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.TicketEvent;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvent;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEventType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvidence;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessIncident;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessStatus;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.EvidenceRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketEventRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketlessIncidentRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Abre un ticket desde una incidencia registrada sin ticket (feature 012, FR-111 a FR-113, research R4), una sola
 * vez y en una transaccion: bloquea la incidencia, abre el ticket con el siguiente numero, copia las evidencias sin
 * duplicar el archivo, deja la gestion previa en la cronologia y marca la incidencia como convertida. Si algo falla,
 * el numero tomado vuelve. La base impide un segundo ticket de la misma incidencia aunque fallara el bloqueo.
 */
@Service
public class TicketlessConversionService {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final TicketlessIncidentRepository incidents;
	private final TicketRepository tickets;
	private final TicketEventRepository events;
	private final EvidenceRepository evidence;
	private final TicketOpening opening;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final Clock clock;
	private final OperatingZone zone;
	private final TransactionTemplate transaction;

	TicketlessConversionService(TicketlessIncidentRepository incidents, TicketRepository tickets,
			TicketEventRepository events, EvidenceRepository evidence, TicketOpening opening, AuditTrail audit,
			CurrentActor actor, Clock clock, OperatingZone zone, PlatformTransactionManager transactionManager) {
		this.incidents = incidents;
		this.tickets = tickets;
		this.events = events;
		this.evidence = evidence;
		this.opening = opening;
		this.audit = audit;
		this.actor = actor;
		this.clock = clock;
		this.zone = zone;
		this.transaction = new TransactionTemplate(transactionManager);
	}

	@PreAuthorize(IncidentPermissions.EDITORS)
	public TicketCreation openTicket(OpenTicketFromTicketlessCommand command) {
		try {
			return transaction.execute(status -> doOpen(command));
		}
		catch (DataIntegrityViolationException ex) {
			// Otra solicitud abrio el ticket entre la lectura y el guardado: se informa cual es.
			Ticket winner = tickets.findBySourceTicketlessId(command.incidentId()).orElseThrow(() -> ex);
			throw IncidentErrors.ticketlessAlreadyConverted(winner.getId(),
					new TicketCode(winner.getTicketNumber()).text());
		}
		catch (OptimisticLockingFailureException ex) {
			throw IncidentErrors.ticketlessVersionConflict();
		}
	}

	private TicketCreation doOpen(OpenTicketFromTicketlessCommand command) {
		// 1) Un envio repetido devuelve el mismo ticket y no consume otro numero.
		var repeated = tickets.findByClientRequestId(command.clientRequestId());
		if (repeated.isPresent() && command.incidentId().equals(repeated.get().getSourceTicketlessId())) {
			return new TicketCreation(repeated.get().getId(), false);
		}
		// 2) La incidencia, bloqueada: dos aperturas simultaneas se serializan aqui.
		TicketlessIncident incident = incidents.findByIdForUpdate(command.incidentId())
				.orElseThrow(IncidentErrors::ticketlessNotFound);
		if (incident.getStatus() == TicketlessStatus.CONVERTED) {
			Ticket existing = tickets.findById(incident.getConvertedTicketId())
					.orElseThrow(IncidentErrors::ticketlessNotFound);
			if (command.clientRequestId().equals(existing.getClientRequestId())) {
				return new TicketCreation(existing.getId(), false);
			}
			throw IncidentErrors.ticketlessAlreadyConverted(existing.getId(),
					new TicketCode(existing.getTicketNumber()).text());
		}
		if (incident.getStatus() != TicketlessStatus.RECORDED) {
			throw IncidentErrors.ticketlessNotEditable();
		}
		if (incident.getVersion() != command.version()) {
			throw IncidentErrors.ticketlessVersionConflict();
		}
		// 3) Aviso de ticket abierto del mismo elemento, igual que al crear un ticket (010 FR-016).
		String override = blankToNull(command.duplicateOverrideReason());
		if (override != null && override.length() > 300) {
			throw IncidentErrors.elementInvalid("El motivo para crear un duplicado admite hasta 300 caracteres");
		}
		List<Ticket> open = tickets.findOpenByDuplicateKey(incident.getDuplicateKey());
		if (!open.isEmpty() && override == null) {
			throw IncidentErrors.openDuplicate(open.stream().map(TicketlessConversionService::openMatch).toList());
		}
		// 4) El ticket: elemento tomado de las fotos del registro, T0 = hora del aviso salvo que se indique otra.
		Instant t0 = command.t0() == null ? incident.getReportedAt() : command.t0();
		String t0Reason = command.t0() == null ? automaticReason(incident) : command.t0Reason();
		Ticket ticket = opening.open(new TicketOpening.Request(command.clientRequestId(), incident.toAffectedElement(),
				incident.getIncidentType(), incident.getReportOrigin(), incident.getReportOriginDetail(),
				incident.getDescription(), command.priority(), command.priorityReason(), t0, t0Reason,
				incident.getDuplicateKey(), override, incident.getId()));
		// 5) La gestion previa y las evidencias, con su autor y hora originales.
		List<TicketlessEvidence> files = incidents.findEvidence(incident.getId());
		TicketEvent prior = events.save(TicketEvent.record(ticket.getId(), ticket.getEpisodes().get(0).getId(),
				EventType.PRIOR_HANDLING, incident.getResolvedAt() == null ? incident.getReportedAt() : incident.getResolvedAt(),
				incident.getCreatedAt(), incident.getCreatedBy(), false, null, null, null,
				priorDetails(incident, files.size()), false));
		for (TicketlessEvidence file : files) {
			evidence.save(Evidence.of(UUID.randomUUID(), ticket.getId(), prior.getId(), null, EvidencePurpose.INITIAL,
					file.getStorageRef(), file.getFormat(), file.getSizeBytes(), file.getSha256(),
					file.getOriginalName(), file.getUploadedBy(), file.getUploadedAt()));
		}
		// 6) La incidencia queda convertida, con su historia y su auditoria.
		Instant now = Instant.now(clock);
		UUID author = actor.id().orElse(null);
		incident.markConverted(ticket.getId(), author, now);
		incidents.save(incident);
		String code = new TicketCode(ticket.getTicketNumber()).text();
		Map<String, Object> details = new LinkedHashMap<>();
		details.put("ticketId", ticket.getId().toString());
		details.put("ticketCode", code);
		incidents.saveEvent(TicketlessEvent.record(incident.getId(), TicketlessEventType.CONVERTED, now, author, null,
				details));
		audit.record("TICKETLESS_CONVERTED", "INCIDENT_TICKETLESS", incident.getId(),
				Map.of("ticketCode", code, "evidenceCopied", Integer.toString(files.size())));
		return new TicketCreation(ticket.getId(), true);
	}

	/** El motivo automatico del T0 retroactivo: la hora del aviso es un dato, no una decision (research R4). */
	private String automaticReason(TicketlessIncident incident) {
		return "Hora del aviso de la incidencia registrada sin ticket el "
				+ DATE.format(incident.getCreatedAt().atZone(zone.zone()));
	}

	private static Map<String, Object> priorDetails(TicketlessIncident incident, int evidenceCount) {
		Map<String, Object> details = new LinkedHashMap<>();
		details.put("outcome", incident.getOutcome().name());
		details.put("reportedAt", incident.getReportedAt().toString());
		if (incident.getActionTaken() != null) {
			details.put("actionTaken", incident.getActionTaken());
			details.put("resolutionConfirmation", incident.getResolutionConfirmation());
			details.put("resolvedAt", incident.getResolvedAt().toString());
		}
		if (incident.getNoActionReason() != null) {
			details.put("noActionReason", incident.getNoActionReason());
		}
		details.put("evidenceCount", evidenceCount);
		return details;
	}

	private static Map<String, Object> openMatch(Ticket ticket) {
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
