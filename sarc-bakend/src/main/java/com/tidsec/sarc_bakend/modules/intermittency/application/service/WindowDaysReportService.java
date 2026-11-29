package com.tidsec.sarc_bakend.modules.intermittency.application.service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.tidsec.sarc_bakend.modules.intermittency.application.port.WindowDaysReportRenderer;
import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDaysReport;
import com.tidsec.sarc_bakend.modules.intermittency.application.service.IntermittencyReportService.GeneratedReport;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.shared.catalog.KiaPointDirectory;
import com.tidsec.sarc_bakend.shared.catalog.KiaPointReference;
import com.tidsec.sarc_bakend.shared.catalog.ReportArchive;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.report.ReportContentProfile;
import com.tidsec.sarc_bakend.shared.report.ReportFile;
import com.tidsec.sarc_bakend.shared.report.ReportFormat;
import com.tidsec.sarc_bakend.shared.report.ReportPublication;

/**
 * Informe PDF o Excel de Ventanas por dia (Feature 011, FR-020 a FR-028): el conjunto completo autorizado que
 * corresponde a los filtros, leido en el servidor con la misma funcion que la vista, asi que coinciden. Antes de leer
 * se cuenta (tope de 50.000 ventanas distintas) y un conjunto sin filas se rechaza: en ambos casos no se genera ni se
 * archiva nada. Conteo y lectura ven una sola instantanea (REPEATABLE READ). Cada emision se archiva con su huella;
 * las correcciones posteriores no la modifican.
 */
@Service
public class WindowDaysReportService {

	/** Tipo del informe en el archivo de informes emitidos. */
	static final String KIND = "INTERMITTENCY_WINDOWS";

	/** Hasta este numero de puntos elegidos se nombran en el alcance; mas, solo se cuentan. */
	private static final int NAMED_POINTS = 5;

	/** Longitud maxima del alcance archivado ({@code report_issued.scope}). */
	private static final int MAX_SCOPE = 500;

	private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
			.withZone(ZoneOffset.UTC);

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	/** Estados en el orden en que se nombran en el alcance. */
	private static final List<WindowState> STATE_ORDER = List.of(WindowState.CONFIRMED, WindowState.OPEN,
			WindowState.REVIEW, WindowState.TEST, WindowState.ANNULLED);

	private static final Map<WindowState, String> STATE_NAMES = Map.of(WindowState.CONFIRMED, "Confirmada",
			WindowState.OPEN, "Abierta", WindowState.REVIEW, "Por revisar", WindowState.TEST, "Prueba",
			WindowState.ANNULLED, "Anulada");

	private final WindowDayGridService grids;
	private final KiaPointDirectory directory;
	private final Map<ReportFormat, WindowDaysReportRenderer> renderers;
	private final ReportArchive archive;
	private final TransactionTemplate snapshot;

	WindowDaysReportService(WindowDayGridService grids, KiaPointDirectory directory,
			List<WindowDaysReportRenderer> renderers, ReportArchive archive,
			PlatformTransactionManager transactionManager) {
		this.grids = grids;
		this.directory = directory;
		this.renderers = renderers.stream()
				.collect(Collectors.toMap(WindowDaysReportRenderer::format, Function.identity()));
		this.archive = archive;
		this.snapshot = new TransactionTemplate(transactionManager);
		this.snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
		this.snapshot.setReadOnly(true);
	}

	/** Cuenta y lee en una instantanea, renderiza fuera de la transaccion y archiva la copia emitida. */
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public GeneratedReport generateIssued(WindowDayGridService.Query query, ReportFormat format) {
		WindowDaysReportRenderer renderer = renderers.get(format);
		if (renderer == null) {
			throw new BusinessRuleException("REPORT_FORMAT_NOT_SUPPORTED", "Formato de informe no disponible");
		}
		WindowDaysReport report = Objects.requireNonNull(snapshot.execute(status -> read(query)));
		ReportFile file = new ReportFile("ventanas-intermitencias-" + FILE_STAMP.format(report.cutOff()) + "."
				+ format.extension(), format, renderer.render(report));
		UUID issuedId = archive.archive(new ReportArchive.IssuedReportFile(KIND, report.scope(), file,
				details(report), publication(report, query)));
		return new GeneratedReport(file, issuedId, report.cutOff());
	}

	private WindowDaysReport read(WindowDayGridService.Query query) {
		var cutOff = grids.now();
		// El tope se comprueba antes de leer: un conjunto enorme no se carga en memoria ni se archiva (FR-028).
		long windows = grids.countWindows(query, cutOff);
		IntermittencyReportService.requireWithinLimit((int) Math.min(windows, Integer.MAX_VALUE));
		WindowDayGrid grid = grids.read(query, cutOff);
		if (grid.rows().isEmpty()) {
			throw new BusinessRuleException("REPORT_NO_DATA", "No hay ventanas con estos filtros");
		}
		return new WindowDaysReport(describe(grid, query), cutOff, grid);
	}

	/** Alcance legible: periodo, zona, puntos y estados; se imprime en el encabezado y se archiva. */
	private String describe(WindowDayGrid grid, WindowDayGridService.Query query) {
		LocalDate lastDay = grid.to().minusDays(1);
		String scope = "Ventanas por día · " + DAY.format(grid.from()) + " al " + DAY.format(lastDay)
				+ " · Zona America/Guayaquil · " + points(query.equipmentIds()) + " · " + states(grid, query);
		return scope.length() <= MAX_SCOPE ? scope : scope.substring(0, MAX_SCOPE - 1) + "…";
	}

	private String points(Collection<UUID> equipmentIds) {
		if (equipmentIds.isEmpty()) {
			return "Todos los puntos KIA";
		}
		if (equipmentIds.size() > NAMED_POINTS) {
			return equipmentIds.size() + " puntos elegidos";
		}
		Map<UUID, KiaPointReference> found = directory.findByIds(equipmentIds);
		List<String> names = new ArrayList<>();
		for (UUID id : equipmentIds) {
			KiaPointReference point = found.get(id);
			// Un equipo que no es un punto KIA en alcance no se nombra: ni su nombre ni su codigo salen en el informe.
			names.add(point == null || !point.inScope() ? "no disponible"
					: point.assignedCode() == null ? point.name() : point.name() + " (" + point.assignedCode() + ")");
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		return "Puntos: " + String.join(", ", names);
	}

	private String states(WindowDayGrid grid, WindowDayGridService.Query query) {
		boolean allAllowed = query.states().isEmpty() && grid.appliedStates().size() == WindowState.values().length;
		if (allAllowed) {
			return "Estados: todos los permitidos";
		}
		return "Estados: " + STATE_ORDER.stream().filter(grid.appliedStates()::contains).map(STATE_NAMES::get)
				.collect(Collectors.joining(", "));
	}

	private static Map<String, String> details(WindowDaysReport report) {
		return Map.of("rows", String.valueOf(report.rows()), "windows", String.valueOf(report.grid().windowCount()),
				"slices", String.valueOf(report.grid().sliceCount()), "pairs",
				String.valueOf(report.grid().pairCount()));
	}

	/**
	 * Perfil de acceso por el contenido real: con algun tramo no confirmado (y por tanto su comentario) el informe es
	 * operativo y solo lo vuelve a abrir quien lee lo operativo; si todo es de ventanas confirmadas, lo abren todos.
	 */
	private static ReportPublication publication(WindowDaysReport report, WindowDayGridService.Query query) {
		WindowDayGrid grid = report.grid();
		Map<String, String> criteria = new HashMap<>();
		criteria.put("from", grid.from().toString());
		criteria.put("to", grid.to().toString());
		criteria.put("timeZone", ReportPublication.TIME_ZONE);
		if (!query.equipmentIds().isEmpty()) {
			criteria.put("equipmentIds", query.equipmentIds().stream().map(UUID::toString).sorted()
					.collect(Collectors.joining(",")));
		}
		criteria.put("windowStates", grid.appliedStates().stream().map(WindowState::name)
				.sorted(Comparator.naturalOrder()).collect(Collectors.joining(",")));
		ReportContentProfile profile = report.hasNonConfirmed() ? ReportContentProfile.WITH_OPERATIONS
				: ReportContentProfile.OFFICIAL_ONLY;
		return new ReportPublication(profile, report.cutOff(), criteria);
	}
}
