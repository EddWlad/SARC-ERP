package com.tidsec.sarc_bakend.modules.intermittency.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDayPage;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.IntermittencyWindow;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.PeriodSlicer;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.WindowDayGridBuilder;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.WindowDayGridBuilder.PointInfo;
import com.tidsec.sarc_bakend.modules.intermittency.domain.repository.WindowRepository;
import com.tidsec.sarc_bakend.shared.catalog.KiaPointDirectory;
import com.tidsec.sarc_bakend.shared.catalog.KiaPointReference;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.pagination.PageQuery;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Lectura unica de ventanas por dia y punto (Feature 011): la vista toma una pagina de grupos y el PDF y el Excel
 * toman el conjunto completo, con el mismo reparto, orden y permisos, asi que no pueden diferir (FR-019, FR-028).
 * Los estados efectivos se deciden aqui, en el servidor, con los roles vigentes de cada peticion: quien no es editor
 * recibe solo CONFIRMED, pida lo que pida (FR-029, FR-031).
 */
@Service
@Transactional(readOnly = true)
public class WindowDayGridService {

	/** Filtros de la lectura; {@code to} es exclusivo y los nulos significan sin limite. */
	public record Query(LocalDate from, LocalDate to, Collection<UUID> equipmentIds,
			Collection<WindowState> states) {

		public Query {
			equipmentIds = equipmentIds == null ? List.of() : List.copyOf(equipmentIds);
			states = states == null ? List.of() : List.copyOf(states);
		}
	}

	private final WindowRepository windows;
	private final KiaPointDirectory points;
	private final IntermittencyReadAccess access;
	private final OperatingZone zone;
	private final Clock clock;
	private final WindowDayGridBuilder builder;

	WindowDayGridService(WindowRepository windows, KiaPointDirectory points, IntermittencyReadAccess access,
			OperatingZone zone, Clock clock) {
		this.windows = windows;
		this.points = points;
		this.access = access;
		this.zone = zone;
		this.clock = clock;
		this.builder = new WindowDayGridBuilder(new PeriodSlicer(zone.zone()));
	}

	/** Una pagina de grupos completos para la vista (FR-007). */
	public WindowDayPage page(Query query, PageQuery page) {
		Instant cutOff = Instant.now(clock);
		// La vista lee el conjunto del filtro en memoria para agrupar; un rango sin acotar sobre mucha historia se pide
		// acotar, con el mismo tope de ventanas que los informes, en vez de cargar toda la base.
		if (countWindows(query, cutOff) > IntermittencyReportService.MAX_WINDOWS) {
			throw new BusinessRuleException("WINDOWS_RANGE_TOO_LARGE", "El filtro abarca más de "
					+ IntermittencyReportService.MAX_WINDOWS + " ventanas; acote el período o elija menos puntos");
		}
		WindowDayGrid grid = read(query, cutOff);
		List<WindowDayGrid.Row> rows = grid.pageOfRows(page.page(), page.size());
		int pairCount = rows.stream().mapToInt(row -> row.slices().size()).max().orElse(0);
		return new WindowDayPage(grid, rows, pairCount, page.page(), page.size(), grid.rows().size(),
				grid.totalPages(page.size()));
	}

	/** Todo el conjunto autorizado que corresponde a los filtros: la fuente de los informes (FR-021). */
	public WindowDayGrid read(Query query) {
		return read(query, Instant.now(clock));
	}

	/** Igual que {@link #read(Query)} con un corte dado: el informe cuenta y lee con el mismo instante. */
	public WindowDayGrid read(Query query, Instant cutOff) {
		Range range = range(query, cutOff);
		List<WindowState> applied = appliedStates(query.states());
		List<IntermittencyWindow> found = windows.findInRange(query.equipmentIds(), range.from(), range.to(), cutOff,
				applied);
		return builder.build(found, pointInfo(found), range.from(), range.to(), cutOff, applied);
	}

	/** Cuenta las ventanas distintas del conjunto sin leerlas: el tope por informe (FR-028). */
	public long countWindows(Query query, Instant cutOff) {
		Range range = range(query, cutOff);
		return windows.countInRange(query.equipmentIds(), range.from(), range.to(), cutOff,
				appliedStates(query.states()));
	}

	/** Estados efectivos: un editor, los que pida (todos si no pide ninguno); los demas, solo CONFIRMED (FR-029). */
	public List<WindowState> appliedStates(Collection<WindowState> requested) {
		if (!access.canReadOperational()) {
			return List.of(WindowState.CONFIRMED);
		}
		Set<WindowState> chosen = requested == null || requested.isEmpty() ? EnumSet.allOf(WindowState.class)
				: EnumSet.copyOf(requested);
		return List.copyOf(chosen);
	}

	/** Instante de la lectura, que fija tambien el cierre de las ventanas abiertas. */
	public Instant now() {
		return Instant.now(clock);
	}

	private Range range(Query query, Instant cutOff) {
		Instant from = query.from() == null ? Instant.EPOCH : zone.startOf(query.from());
		Instant to = query.to() == null ? zone.startOf(zone.dateOf(cutOff).plusDays(1)) : zone.startOf(query.to());
		if (query.from() != null && query.to() != null && !query.to().isAfter(query.from())) {
			throw new BusinessRuleException("PERIOD_INVALID", "El rango debe tener al menos un dia: el fin es exclusivo");
		}
		return new Range(from, to);
	}

	private Map<UUID, PointInfo> pointInfo(Collection<IntermittencyWindow> found) {
		Set<UUID> ids = new HashSet<>();
		found.forEach(window -> ids.add(window.getEquipmentId()));
		Map<UUID, PointInfo> info = new HashMap<>();
		for (Map.Entry<UUID, KiaPointReference> entry : points.findByIds(ids).entrySet()) {
			info.put(entry.getKey(), new PointInfo(entry.getValue().assignedCode(), entry.getValue().name()));
		}
		return info;
	}

	private record Range(Instant from, Instant to) {
	}
}
