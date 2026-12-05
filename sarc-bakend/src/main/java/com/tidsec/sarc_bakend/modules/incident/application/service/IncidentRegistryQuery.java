package com.tidsec.sarc_bakend.modules.incident.application.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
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
import com.tidsec.sarc_bakend.modules.incident.domain.repository.IncidentRegistryRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketNumberingRepository;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketRepository;
import com.tidsec.sarc_bakend.shared.catalog.IncidentAsset;
import com.tidsec.sarc_bakend.shared.catalog.IncidentAssetDirectory;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Consulta del Registro unificado (feature 012, FR-108 a FR-110, FR-115): una sola lista de casos, con ticket o sin
 * ticket, con filtro, busqueda, orden y pagina. La leen los cinco roles. No cambia {@code GET /tickets}, que sigue
 * sirviendo a «Control de tickets».
 */
@Service
@PreAuthorize(IncidentPermissions.READERS)
@Transactional(readOnly = true)
public class IncidentRegistryQuery {

	private final IncidentRegistryRepository registry;
	private final TicketRepository tickets;
	private final IncidentAssetDirectory assets;
	private final OperatingZone zone;
	private final TicketNumberingRepository numbering;

	IncidentRegistryQuery(IncidentRegistryRepository registry, TicketRepository tickets, IncidentAssetDirectory assets,
			OperatingZone zone, TicketNumberingRepository numbering) {
		this.registry = registry;
		this.tickets = tickets;
		this.assets = assets;
		this.zone = zone;
		this.numbering = numbering;
	}

	/** {@code from} y {@code to} son fechas del dia de operacion: desde su inicio, hasta el inicio de {@code to}. */
	public RegistryPageView list(RegistryQuery query, LocalDate from, LocalDate to) {
		RegistryQuery effective = new RegistryQuery(query.record(), query.states(), query.elementClass(),
				query.incidentType(), query.network(), query.equipmentId(), query.search(), query.priority(),
				query.responsibleId(), query.condition(), from == null ? null : zone.startOf(from),
				to == null ? null : zone.startOf(to), query.sort(), query.page(), query.size());
		IncidentRegistryRepository.Page page = registry.find(effective);
		List<RegistryPageView.Item> items = describe(page.rows());
		int totalPages = (int) ((page.total() + query.size() - 1) / query.size());
		return new RegistryPageView(items, query.page(), query.size(), page.total(), totalPages,
				beforeStart(query.search()));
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

	/** Arma cada fila de la pagina en el orden que trajo la consulta, cargando los casos en lote. */
	private List<RegistryPageView.Item> describe(List<IncidentRegistryRepository.Row> rows) {
		Map<UUID, Ticket> byId = tickets.findAllById(rows.stream().map(IncidentRegistryRepository.Row::id).toList())
				.stream().collect(Collectors.toMap(Ticket::getId, Function.identity()));
		Map<UUID, IncidentAsset> currentAssets = assetsOf(byId.values());
		return rows.stream().map(row -> item(byId.get(row.id()), currentAssets)).filter(java.util.Objects::nonNull)
				.toList();
	}

	private RegistryPageView.Item item(Ticket ticket, Map<UUID, IncidentAsset> currentAssets) {
		if (ticket == null) {
			return null;
		}
		Instant reportedAt = ticket.getEpisodes().get(0).milestone(
				com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.MilestoneKind.T0).getOccurredAt();
		return new RegistryPageView.Item(ticket.hasTicket() ? "TICKET" : "TICKETLESS", ticket.getId(),
				ticket.getTicketCode(), ticket.reference(), ticket.getState().name(),
				IncidentLabels.state(ticket.getState()), ElementLabelComposer.compose(ticket, currentAssets),
				ticket.getNetworkAtT0(), ticket.getElementClass(), ticket.getIncidentType(),
				IncidentLabels.type(ticket.getIncidentType()), reportedAt, ticket.getLastActivityAt(),
				ticket.getPriority(), ticket.getCurrentResponsibleName());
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
}
