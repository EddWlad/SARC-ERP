package com.tidsec.sarc_bakend.modules.incident.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.incident.application.command.RegisterTicketlessCommand;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessCreation;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessDetailView;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessDetailView.AnnulmentView;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessDetailView.ConvertedView;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessDetailView.ElementView;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessDetailView.EvidenceView;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessDetailView.HistoryView;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentErrors;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentLabels;
import com.tidsec.sarc_bakend.modules.incident.domain.model.numbering.TicketCode;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ReportOrigin;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.AffectedElement;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.DuplicateKey;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.Ticket;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.NewTicketless;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessConnector;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessCorrection;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvent;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEventType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessIncident;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketlessIncidentRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.security.IncidentStaffDirectory;

/**
 * Incidencias que se guardan sin abrir ticket (feature 012, FR-101 a FR-107, FR-114, FR-119): registro idempotente
 * por {@code clientRequestId}, corrección con justificación, anulación con motivo y consulta. Nunca toca la
 * numeración de tickets, así que funciona aunque no esté configurada. Cada cambio deja su entrada en la historia de
 * solo anexión y su auditoría en la misma transacción.
 */
@Service
public class TicketlessIncidentService {

	private final TicketlessIncidentRepository incidents;
	private final TicketRepository tickets;
	private final AffectedElementResolver resolver;
	private final IncidentStaffDirectory staff;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final Clock clock;
	private final TransactionTemplate transaction;

	TicketlessIncidentService(TicketlessIncidentRepository incidents, TicketRepository tickets,
			AffectedElementResolver resolver, IncidentStaffDirectory staff, AuditTrail audit, CurrentActor actor,
			Clock clock, PlatformTransactionManager transactionManager) {
		this.incidents = incidents;
		this.tickets = tickets;
		this.resolver = resolver;
		this.staff = staff;
		this.audit = audit;
		this.actor = actor;
		this.clock = clock;
		this.transaction = new TransactionTemplate(transactionManager);
	}

	/**
	 * Registra la incidencia en su propia transacción. Si otra solicitud con el mismo {@code clientRequestId} ganó la
	 * carrera y la base rechazó esta por la clave única, se devuelve el registro de la ganadora en vez de un error:
	 * el envío repetido o simultáneo es idempotente (FR-106).
	 */
	@PreAuthorize(IncidentPermissions.EDITORS)
	public TicketlessCreation register(RegisterTicketlessCommand command) {
		try {
			return transaction.execute(status -> doRegister(command));
		}
		catch (DataIntegrityViolationException ex) {
			return incidents.findByClientRequestId(command.clientRequestId())
					.map(existing -> new TicketlessCreation(existing.getId(), false)).orElseThrow(() -> ex);
		}
	}

	private TicketlessCreation doRegister(RegisterTicketlessCommand command) {
		// Un envío repetido devuelve la misma incidencia.
		Optional<TicketlessIncident> existing = incidents.findByClientRequestId(command.clientRequestId());
		if (existing.isPresent()) {
			return new TicketlessCreation(existing.get().getId(), false);
		}
		AffectedElement element = resolver.resolve(command.elementClass(), command.equipmentId(),
				command.connectorIds(), command.chatbotScope(), command.siteElement());
		String duplicateKey = DuplicateKey.of(element);
		String override = blankToNull(command.openTicketOverrideReason());
		// Aviso de ticket abierto del mismo elemento: no bloquea si el analista da un motivo, que se audita.
		List<Ticket> open = tickets.findOpenByDuplicateKey(duplicateKey);
		if (!open.isEmpty() && override == null) {
			throw IncidentErrors.openDuplicate(open.stream().map(this::openMatch).toList());
		}
		UUID author = actor.id().orElseThrow(IncidentErrors::responsibleInvalid);
		Instant now = Instant.now(clock);
		ReportOrigin origin = command.reportOrigin() == null ? ReportOrigin.proposed() : command.reportOrigin();
		TicketlessIncident incident = incidents.save(TicketlessIncident.register(new NewTicketless(
				command.clientRequestId(), element, command.incidentType(), origin, command.reportOriginDetail(),
				command.description(), command.reportedAt(), command.outcome(), command.actionTaken(),
				command.resolutionConfirmation(), command.resolvedAt(), command.noActionReason(), duplicateKey,
				override, author), now));
		Map<String, Object> details = new LinkedHashMap<>();
		details.put("outcome", incident.getOutcome().name());
		details.put("incidentType", incident.getIncidentType().name());
		details.put("elementClass", incident.getElementClass().name());
		if (override != null) {
			// Solo la marca: el motivo vive en la incidencia y se muestra a quien edita.
			details.put("openTicketOverride", true);
		}
		incidents.saveEvent(TicketlessEvent.record(incident.getId(), TicketlessEventType.REGISTERED, now, author, null,
				details));
		Map<String, String> auditDetails = new HashMap<>();
		auditDetails.put("outcome", incident.getOutcome().name());
		auditDetails.put("incidentType", incident.getIncidentType().name());
		auditDetails.put("elementClass", incident.getElementClass().name());
		auditDetails.put("openTicketOverride", Boolean.toString(override != null));
		audit.record("TICKETLESS_REGISTERED", "INCIDENT_TICKETLESS", incident.getId(), auditDetails);
		return new TicketlessCreation(incident.getId(), true);
	}

	@PreAuthorize(IncidentPermissions.EDITORS)
	@Transactional
	public void correct(UUID id, long version, String justification, TicketlessCorrection changes) {
		TicketlessIncident incident = load(id, version);
		Instant now = Instant.now(clock);
		Map<String, Object> diff = incident.correct(changes, justification, now);
		if (diff.isEmpty()) {
			return;
		}
		save(incident);
		incidents.saveEvent(TicketlessEvent.record(id, TicketlessEventType.DATA_CORRECTED, now,
				actor.id().orElse(null), justification.strip(), diff));
		audit.record("TICKETLESS_CORRECTED", "INCIDENT_TICKETLESS", id,
				Map.of("fields", String.join(",", diff.keySet())));
	}

	@PreAuthorize(IncidentPermissions.EDITORS)
	@Transactional
	public void annul(UUID id, long version, String reason) {
		TicketlessIncident incident = load(id, version);
		Instant now = Instant.now(clock);
		UUID author = actor.id().orElse(null);
		incident.annul(reason, author, now);
		save(incident);
		incidents.saveEvent(TicketlessEvent.record(id, TicketlessEventType.ANNULLED, now, author, reason.strip(),
				Map.of()));
		audit.record("TICKETLESS_ANNULLED", "INCIDENT_TICKETLESS", id, Map.of("outcome", incident.getOutcome().name()));
	}

	/** Detalle para los cinco roles; una anulada solo la ven quienes pueden editar (FR-119). */
	@PreAuthorize(IncidentPermissions.READERS)
	@Transactional(readOnly = true)
	public TicketlessDetailView detail(UUID id) {
		TicketlessIncident incident = incidents.findById(id).orElseThrow(IncidentErrors::ticketlessNotFound);
		boolean writer = actor.hasAnyRole("ADMINISTRADOR", "ANALISTA");
		if (incident.getStatus() == com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessStatus.ANNULLED
				&& !writer) {
			throw IncidentErrors.ticketlessNotFound();
		}
		var events = incidents.findEvents(id);
		var evidence = incidents.findEvidence(id);
		Set<UUID> people = new HashSet<>();
		events.forEach(event -> addIfPresent(people, event.getRecordedBy()));
		evidence.forEach(item -> addIfPresent(people, item.getUploadedBy()));
		addIfPresent(people, incident.getAnnulledBy());
		addIfPresent(people, incident.getConvertedBy());
		Map<UUID, String> names = people.isEmpty() ? Map.of() : staff.namesOf(people);

		ConvertedView converted = null;
		if (incident.getConvertedTicketId() != null) {
			converted = tickets.findById(incident.getConvertedTicketId())
					.map(ticket -> new ConvertedView(ticket.getId(), new TicketCode(ticket.getTicketNumber()).text(),
							ticket.getCreatedAt(), name(names, incident.getConvertedBy())))
					.orElse(null);
		}
		AnnulmentView annulment = incident.getAnnulledAt() == null ? null
				: new AnnulmentView(incident.getAnnulledAt(), name(names, incident.getAnnulledBy()),
						incident.getAnnulReason());
		boolean editable = writer && incident.getStatus().editable();
		return new TicketlessDetailView(incident.getId(), incident.getStatus(), incident.getOutcome(),
				IncidentLabels.ticketlessState(incident.getStatus(), incident.getOutcome()), element(incident),
				incident.getIncidentType(), IncidentLabels.type(incident.getIncidentType()), incident.getReportOrigin(),
				incident.getReportOriginDetail(), incident.getDescription(), incident.getReportedAt(),
				incident.getActionTaken(), incident.getResolutionConfirmation(), incident.getResolvedAt(),
				incident.getNoActionReason(), writer ? incident.getOpenTicketOverrideReason() : null, converted,
				annulment,
				evidence.stream().map(item -> new EvidenceView(item.getId(), item.getFormat(), item.getOriginalName(),
						item.getDescription(), item.getUploadedAt(), name(names, item.getUploadedBy()))).toList(),
				events.stream().map(event -> new HistoryView(event.getType(), event.getRecordedAt(),
						name(names, event.getRecordedBy()), event.getJustification(), event.getDetails())).toList(),
				incident.getVersion(), editable, editable);
	}

	private TicketlessIncident load(UUID id, long version) {
		TicketlessIncident incident = incidents.findById(id).orElseThrow(IncidentErrors::ticketlessNotFound);
		if (incident.getVersion() != version) {
			throw IncidentErrors.ticketlessVersionConflict();
		}
		return incident;
	}

	private void save(TicketlessIncident incident) {
		try {
			incidents.save(incident);
		}
		catch (OptimisticLockingFailureException ex) {
			throw IncidentErrors.ticketlessVersionConflict();
		}
	}

	private ElementView element(TicketlessIncident incident) {
		AffectedElement element = incident.toAffectedElement();
		List<Integer> positions = incident.getConnectors().stream().map(TicketlessConnector::getPositionAtReport)
				.sorted().toList();
		String label = ElementLabelComposer.atReport(element, positions);
		return new ElementView(element.elementClass(), label,
				element.networkAtT0() == null ? null : IncidentLabels.network(element.networkAtT0()),
				new ArrayList<>(positions));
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

	private static void addIfPresent(Set<UUID> ids, UUID id) {
		if (id != null) {
			ids.add(id);
		}
	}

	private static String name(Map<UUID, String> names, UUID id) {
		return id == null ? null : names.getOrDefault(id, "Sin nombre");
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.strip();
	}
}
