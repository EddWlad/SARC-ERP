package com.tidsec.sarc_bakend.modules.incident.application.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.incident.application.result.RegistryPageView;
import com.tidsec.sarc_bakend.modules.incident.domain.IncidentLabels;
import com.tidsec.sarc_bakend.modules.incident.domain.model.numbering.TicketCode;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.Ticket;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessConnector;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessIncident;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.IncidentRegistryRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery.RecordFilter;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery.RegistryState;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketNumberingRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketlessIncidentRepository;
import com.tidsec.sarc_bakend.shared.catalog.IncidentAsset;
import com.tidsec.sarc_bakend.shared.catalog.IncidentAssetDirectory;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Consulta del Registro unificado (feature 012, FR-108 a FR-110, FR-115): una sola lista de tickets e incidencias sin
 * ticket con filtro, busqueda, orden y pagina. La leen los cinco roles; las anuladas solo las ven quienes pueden
 * editar. No cambia {@code GET /tickets}, que sigue sirviendo a «Control de tickets».
 */
@Service
@PreAuthorize(IncidentPermissions.READERS)
@Transactional(readOnly = true)
public class IncidentRegistryQuery {

	private final IncidentRegistryRepository registry;
	private final TicketRepository tickets;
	private final TicketlessIncidentRepository ticketless;
	private final IncidentAssetDirectory assets;
	private final CurrentActor actor;
	private final OperatingZone zone;
	private final TicketNumberingRepository numbering;

	IncidentRegistryQuery(IncidentRegistryRepository registry, TicketRepository tickets,
			TicketlessIncidentRepository ticketless, IncidentAssetDirectory assets, CurrentActor actor,
			OperatingZone zone, TicketNumberingRepository numbering) {
		this.registry = registry;
		this.tickets = tickets;
		this.ticketless = ticketless;
		this.assets = assets;
		this.actor = actor;
		this.zone = zone;
		this.numbering = numbering;
	}

	/** {@code from} y {@code to} son fechas del dia de operacion: desde su inicio, hasta el inicio de {@code to}. */
	public RegistryPageView list(RegistryQuery query, LocalDate from, LocalDate to) {
		boolean writer = actor.hasAnyRole("ADMINISTRADOR", "ANALISTA");
		Set<RegistryState> states = query.states();
		if (!writer && states != null && states.contains(RegistryState.ANNULLED)) {
			states = states.stream().filter(state -> state != RegistryState.ANNULLED).collect(Collectors.toSet());
			if (states.isEmpty()) {
				return new RegistryPageView(List.of(), query.page(), query.size(), 0, 0, null);
			}
		}
		RegistryQuery effective = new RegistryQuery(query.record(), states, query.elementClass(), query.incidentType(),
				query.network(), query.equipmentId(), query.search(), query.priority(), query.responsibleId(),
				query.condition(), from == null ? null : zone.startOf(from), to == null ? null : zone.startOf(to),
				query.sort(), query.page(), query.size(), writer);
		IncidentRegistryRepository.Page page = registry.find(effective);
		List<RegistryPageView.Item> items = describe(page.rows());
		String notice = query.ticketOnlyFilter() && query.record() != RecordFilter.TICKET
				? RegistryPageView.NOTICE_TICKET_ONLY_FILTER : beforeStart(query.search());
		int totalPages = (int) ((page.total() + query.size() - 1) / query.size());
		return new RegistryPageView(items, query.page(), query.size(), page.total(), totalPages, notice);
	}

	/** Un codigo buscado anterior al numero inicial es de la secuencia externa anterior, no de SARC (010). */
	private String beforeStart(String search) {
		java.util.Optional<TicketCode> code = TicketCode.parse(search);
		if (code.isEmpty()) {
			return null;
		}
		Integer start = numbering.current().startNumber();
		return start != null && code.get().number() < start ? RegistryPageView.NOTICE_BEFORE_START : null;
	}

	/** Arma cada fila de la pagina en el orden que trajo la consulta, cargando ambos lados en lote. */
	private List<RegistryPageView.Item> describe(List<IncidentRegistryRepository.Row> rows) {
		Set<UUID> ticketIds = ids(rows, IncidentRegistryRepository.Kind.TICKET);
		Set<UUID> ticketlessIds = ids(rows, IncidentRegistryRepository.Kind.TICKETLESS);
		Map<UUID, Ticket> ofTickets = tickets.findAllById(ticketIds).stream()
				.collect(Collectors.toMap(Ticket::getId, Function.identity()));
		Map<UUID, TicketlessIncident> ofTicketless = ticketlessIds.stream()
				.map(ticketless::findById).flatMap(java.util.Optional::stream)
				.collect(Collectors.toMap(TicketlessIncident::getId, Function.identity()));
		Map<UUID, IncidentAsset> currentAssets = assetsOf(ofTickets.values());
		return rows.stream().map(row -> switch (row.kind()) {
			case TICKET -> ticketItem(ofTickets.get(row.id()), currentAssets);
			case TICKETLESS -> ticketlessItem(ofTicketless.get(row.id()));
		}).filter(java.util.Objects::nonNull).toList();
	}

	private RegistryPageView.Item ticketItem(Ticket ticket, Map<UUID, IncidentAsset> currentAssets) {
		if (ticket == null) {
			return null;
		}
		String code = new TicketCode(ticket.getTicketNumber()).text();
		Instant reportedAt = ticket.getEpisodes().get(0).milestone(
				com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.MilestoneKind.T0).getOccurredAt();
		return new RegistryPageView.Item("TICKET", ticket.getId(), code, code, ticket.getState().name(),
				IncidentLabels.state(ticket.getState()), ElementLabelComposer.compose(ticket, currentAssets),
				ticket.getNetworkAtT0(), ticket.getElementClass(), ticket.getIncidentType(),
				IncidentLabels.type(ticket.getIncidentType()), reportedAt, ticket.getLastActivityAt(),
				ticket.getPriority(), ticket.getCurrentResponsibleName());
	}

	private RegistryPageView.Item ticketlessItem(TicketlessIncident incident) {
		if (incident == null) {
			return null;
		}
		List<Integer> positions = incident.getConnectors().stream().map(TicketlessConnector::getPositionAtReport)
				.sorted().toList();
		boolean annulled = incident.getStatus()
				== com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessStatus.ANNULLED;
		String state = annulled ? "ANNULLED"
				: incident.getOutcome() == com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessOutcome.RESOLVED
						? "TICKETLESS_RESOLVED" : "TICKETLESS_NO_ACTION";
		return new RegistryPageView.Item("TICKETLESS", incident.getId(), null, "Sin ticket", state,
				IncidentLabels.ticketlessState(incident.getStatus(), incident.getOutcome()),
				ElementLabelComposer.atReport(incident.toAffectedElement(), positions),
				incident.toAffectedElement().networkAtT0(), incident.getElementClass(), incident.getIncidentType(),
				IncidentLabels.type(incident.getIncidentType()), incident.getReportedAt(), incident.getUpdatedAt(), null,
				null);
	}

	private Map<UUID, IncidentAsset> assetsOf(java.util.Collection<Ticket> ofTickets) {
		Set<UUID> ids = new HashSet<>();
		for (Ticket ticket : ofTickets) {
			if (ticket.getEquipmentId() != null) {
				ids.add(ticket.getEquipmentId());
			}
			if (ticket.getReferenceEquipmentId() != null) {
				ids.add(ticket.getReferenceEquipmentId());
			}
		}
		return ids.isEmpty() ? Map.of() : assets.findByIds(ids);
	}

	private static Set<UUID> ids(List<IncidentRegistryRepository.Row> rows, IncidentRegistryRepository.Kind kind) {
		return rows.stream().filter(row -> row.kind() == kind).map(IncidentRegistryRepository.Row::id)
				.collect(Collectors.toSet());
	}
}
