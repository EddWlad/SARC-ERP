package com.tidsec.sarc_bakend.modules.intermittency.infrastructure.report;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.intermittency.application.port.WindowDaysReportRenderer;
import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDaysReport;
import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDaysReport.StateTotal;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Row;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Slice;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.shared.report.CorporateBranding;
import com.tidsec.sarc_bakend.shared.report.CorporateWorkbook;
import com.tidsec.sarc_bakend.shared.report.CorporateWorkbook.SheetOptions;
import com.tidsec.sarc_bakend.shared.report.ReportFormat;

/**
 * Excel de Ventanas por dia (FR-025): una fila por fecha y punto con tantos pares {@code Inicio n / Fin n} como el
 * maximo real del conjunto, un estado y un limite por par, y el total confirmado. Fechas, horas y duraciones son
 * valores de Excel, no texto, para filtrar, ordenar y calcular: las horas son fracciones de dia con formato
 * {@code [hh]:mm}, asi que 24:00 es 1 y se distingue de 00:00, y la duracion acumula mas de 24 h con {@code [h]:mm}.
 * Las tres primeras columnas y la fila de encabezados quedan fijas al desplazarse.
 */
@Component
class WindowDaysExcelRenderer implements WindowDaysReportRenderer {

	static final String SUMMARY_SHEET = "Resumen";
	static final String WINDOWS_SHEET = "Ventanas";

	private static final int MINUTES_PER_DAY = 1_440;
	private static final int FIXED_COLUMNS = 3;
	/** Columnas de identificacion: fecha, codigo, nombre y comentario. */
	private static final int ID_COLUMNS = 4;
	private static final int COLUMNS_PER_PAIR = 4;
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final CorporateBranding branding;

	WindowDaysExcelRenderer(CorporateBranding branding) {
		this.branding = branding;
	}

	@Override
	public ReportFormat format() {
		return ReportFormat.XLSX;
	}

	@Override
	public byte[] render(WindowDaysReport report) {
		WindowDayGrid grid = report.grid();
		int pairs = grid.pairCount();
		List<String> headers = new ArrayList<>(List.of("Fecha", "Código", "Nombre", "Comentario"));
		Map<Integer, String> formats = new HashMap<>();
		formats.put(0, "dd/mm/yyyy");
		for (int pair = 1; pair <= pairs; pair++) {
			int first = ID_COLUMNS + (pair - 1) * COLUMNS_PER_PAIR;
			headers.addAll(List.of("Inicio " + pair, "Fin " + pair, "Estado " + pair, "Límite " + pair));
			formats.put(first, "[hh]:mm");
			formats.put(first + 1, "[hh]:mm");
		}
		headers.add("Total inactivo confirmado (h:mm)");
		headers.add("Minutos confirmados");
		formats.put(ID_COLUMNS + pairs * COLUMNS_PER_PAIR, "[h]:mm");

		List<List<Object>> rows = new ArrayList<>();
		for (Row row : grid.rows()) {
			rows.add(row(row, pairs));
		}
		return CorporateWorkbook.create(branding, report.scope(), report.cutOff())
				.sheet(SUMMARY_SHEET, "Ventanas de intermitencia KIA por día - resumen",
						List.of("Sección", "Concepto", "Valor", "Detalle"), summary(report))
				.sheet(WINDOWS_SHEET, "Ventanas de intermitencia KIA por día", headers, rows,
						new SheetOptions(FIXED_COLUMNS, formats))
				.finish();
	}

	private static List<Object> row(Row row, int pairs) {
		List<Object> values = new ArrayList<>();
		values.add(row.day());
		values.add(row.code());
		values.add(row.name());
		String comment = WindowDaysLabels.comment(row);
		values.add(comment.isEmpty() ? null : comment);
		for (int index = 0; index < pairs; index++) {
			if (index < row.slices().size()) {
				Slice slice = row.slices().get(index);
				values.add(slice.startMinute() / (double) MINUTES_PER_DAY);
				values.add(slice.endMinute() == null ? null : slice.endMinute() / (double) MINUTES_PER_DAY);
				values.add(WindowDaysLabels.state(slice.state()));
				String limit = WindowDaysLabels.limit(slice);
				values.add(limit.isEmpty() ? null : limit);
			}
			else {
				for (int empty = 0; empty < COLUMNS_PER_PAIR; empty++) {
					values.add(null);
				}
			}
		}
		values.add(row.confirmedMinutes() / (double) MINUTES_PER_DAY);
		values.add(row.confirmedMinutes());
		return values;
	}

	private static List<List<Object>> summary(WindowDaysReport report) {
		WindowDayGrid grid = report.grid();
		List<List<Object>> rows = new ArrayList<>();
		rows.add(List.of("Período", "Primer día", DAY.format(grid.from()), ""));
		rows.add(List.of("Período", "Último día (incluido)", DAY.format(grid.to().minusDays(1)), ""));
		rows.add(List.of("Período", "Zona horaria", "America/Guayaquil", ""));
		rows.add(List.of("Conjunto", "Filas (fecha y cargador)", report.rows(), ""));
		rows.add(List.of("Conjunto", "Ventanas", grid.windowCount(), ""));
		rows.add(List.of("Conjunto", "Tramos diarios", grid.sliceCount(), ""));
		rows.add(List.of("Conjunto", "Pares por fila (máximo)", grid.pairCount(), ""));
		rows.add(List.of("Confirmado", "Total inactivo confirmado (minutos)", grid.confirmedMinutes(),
				"Solo tramos de ventanas confirmadas"));
		rows.add(List.of("Confirmado", "Total inactivo confirmado (h:mm)",
				WindowDaysLabels.hoursAndMinutes(grid.confirmedMinutes()), ""));
		for (Map.Entry<WindowState, StateTotal> entry : report.nonConfirmed().entrySet()) {
			StateTotal total = entry.getValue();
			rows.add(List.of("Fuera de lo confirmado", WindowDaysLabels.state(entry.getKey()) + " (tramos)",
					total.slices(), "No suma al total confirmado"));
			rows.add(List.of("Fuera de lo confirmado", WindowDaysLabels.state(entry.getKey()) + " (minutos)",
					total.minutes(), entry.getKey() == WindowState.OPEN ? "Provisional hasta el corte" : ""));
		}
		return rows;
	}
}
