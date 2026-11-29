package com.tidsec.sarc_bakend.modules.intermittency.infrastructure.report;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.intermittency.application.port.WindowDaysReportRenderer;
import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDaysReport;
import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDaysReport.StateTotal;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Row;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Slice;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.shared.report.CorporateBranding;
import com.tidsec.sarc_bakend.shared.report.CorporatePdf;
import com.tidsec.sarc_bakend.shared.report.CorporatePdf.GridCell;
import com.tidsec.sarc_bakend.shared.report.Kpi;
import com.tidsec.sarc_bakend.shared.report.ReportFormat;

/**
 * PDF apaisado de Ventanas por dia (FR-022 a FR-026): resumen, detalle por fecha y punto con pares {@code Inicio n /
 * Fin n} y notas. Cuando todos los pares no caben en una linea con letra legible, el detalle sigue en bloques de
 * continuacion: se elige el mayor tamano de 8, 7 o 6 pt que deja todos los pares en un bloque; si ninguno cabe, 7 pt
 * con tantos pares por bloque como quepan (6 pt solo si ni un par cabe a 7). La numeracion de pares es consecutiva,
 * cada bloque repite los encabezados y los datos de identificacion, cada par es un conjunto de columnas contiguas de
 * una misma fila (nunca se parte) y el total confirmado aparece una sola vez, en el ultimo bloque de cada fila.
 */
@Component
class WindowDaysPdfRenderer implements WindowDaysReportRenderer {

	static final String TITLE = "Ventanas de intermitencia KIA por día";

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	/** Tamanos de letra candidatos, de mayor a menor; 7 pt es el de los bloques de continuacion. */
	private static final float[] SIZES = { 8, 7, 6 };
	private static final float BLOCK_SIZE = 7;
	/** Relleno horizontal de una celda: 3 pt a cada lado y 2 pt de holgura, para que un texto justo no se parta. */
	private static final float PAD = 8;
	private static final float BOLD = 1.08f;
	/** Nombre de la fila: ancho a 8 pt; con letra menor se reduce en proporcion. Salta de linea si es largo. */
	private static final float NAME_AT_8 = 104;

	private final CorporateBranding branding;

	WindowDaysPdfRenderer(CorporateBranding branding) {
		this.branding = branding;
	}

	@Override
	public ReportFormat format() {
		return ReportFormat.PDF;
	}

	/** Tamano de letra y pares por bloque; {@code pairsPerBlock >= pairCount} es un solo bloque. */
	record Plan(float size, int pairsPerBlock) {
	}

	@Override
	public byte[] render(WindowDaysReport report) {
		WindowDayGrid grid = report.grid();
		CorporatePdf pdf = CorporatePdf.create(branding, TITLE, report.scope(), report.cutOff());
		pdf.section("Resumen").kpis(List.of(new Kpi("Filas (fecha y cargador)", String.valueOf(report.rows())),
				new Kpi("Ventanas", String.valueOf(grid.windowCount())),
				new Kpi("Tramos diarios", String.valueOf(grid.sliceCount())),
				new Kpi("Total inactivo confirmado", WindowDaysLabels.hoursAndMinutes(grid.confirmedMinutes()) + " ("
						+ grid.confirmedMinutes() + " min)")));
		Map<WindowState, StateTotal> nonConfirmed = report.nonConfirmed();
		if (!nonConfirmed.isEmpty()) {
			List<List<String>> rows = new ArrayList<>();
			nonConfirmed.forEach((state, total) -> rows.add(List.of(WindowDaysLabels.state(state),
					String.valueOf(total.slices()), String.valueOf(total.minutes()),
					WindowDaysLabels.hoursAndMinutes(total.minutes()))));
			pdf.section("Fuera de lo confirmado")
					.table(List.of("Estado", "Tramos", "Minutos", "Tiempo (h:mm)"), rows, new float[] { 3, 1, 1, 1 })
					.note("Estas ventanas se informan aparte y no suman al total inactivo confirmado.");
		}

		pdf.section("Detalle por fecha y cargador");
		Plan plan = plan(grid, pdf.usableWidth());
		int blocks = (grid.pairCount() + plan.pairsPerBlock() - 1) / plan.pairsPerBlock();
		for (int block = 1; block <= blocks; block++) {
			int first = (block - 1) * plan.pairsPerBlock() + 1;
			int last = Math.min(grid.pairCount(), block * plan.pairsPerBlock());
			if (block > 1) {
				pdf.ensureSpace(90);
				pdf.section("Continuación: pares " + first + " a " + last);
			}
			block(pdf, grid, plan, first, last, block);
		}
		notes(pdf, report, blocks > 1);
		return pdf.finish();
	}

	private static void block(CorporatePdf pdf, WindowDayGrid grid, Plan plan, int first, int last, int block) {
		int pairs = last - first + 1;
		List<String> headers = new ArrayList<>(List.of("Fecha", "Código", "Nombre"));
		for (int pair = first; pair <= last; pair++) {
			headers.add("Inicio " + pair);
			headers.add("Fin " + pair);
		}
		headers.add("Total confirmado");
		List<List<GridCell>> rows = new ArrayList<>();
		for (Row row : grid.rows()) {
			if (row.slices().size() < first) {
				continue;
			}
			rows.add(cells(row, first, last, block, plan.pairsPerBlock()));
		}
		pdf.gridTable(headers, rows, widths(plan, pairs, pdf.usableWidth(), grid), plan.size());
	}

	private static List<GridCell> cells(Row row, int first, int last, int block, int perBlock) {
		List<GridCell> cells = new ArrayList<>();
		cells.add(new GridCell(DAY.format(row.day())));
		cells.add(new GridCell(row.code() == null ? "—" : row.code()));
		// El comentario va solo en el primer bloque: los siguientes repiten fecha, codigo y nombre.
		String comment = block == 1 ? WindowDaysLabels.comment(row) : "";
		cells.add(new GridCell(row.name(), comment.isEmpty() ? null : comment, false));
		for (int pair = first; pair <= last; pair++) {
			if (pair <= row.slices().size()) {
				Slice slice = row.slices().get(pair - 1);
				boolean highlighted = slice.state() != WindowState.CONFIRMED;
				cells.add(new GridCell(WindowDaysLabels.clock(slice.startMinute()), startNote(slice), highlighted));
				cells.add(new GridCell(slice.endMinute() == null ? "—" : WindowDaysLabels.clock(slice.endMinute()),
						endNote(slice), highlighted));
			}
			else {
				cells.add(new GridCell(""));
				cells.add(new GridCell(""));
			}
		}
		int lastBlock = (row.slices().size() + perBlock - 1) / perBlock;
		cells.add(block >= lastBlock
				? new GridCell(WindowDaysLabels.hoursAndMinutes(row.confirmedMinutes()), row.confirmedMinutes() + " min",
						false)
				: new GridCell("continúa"));
		return cells;
	}

	private static String startNote(Slice slice) {
		List<String> lines = new ArrayList<>();
		if (slice.state() != WindowState.CONFIRMED) {
			lines.add(WindowDaysLabels.state(slice.state()));
		}
		if (slice.continuesFromPreviousDay()) {
			lines.add(WindowDaysLabels.FROM_PREVIOUS_DAY);
		}
		return lines.isEmpty() ? null : String.join("\n", lines);
	}

	private static String endNote(Slice slice) {
		if (slice.pendingClose()) {
			return WindowDaysLabels.pending(slice);
		}
		return slice.continuesIntoNextDay() ? WindowDaysLabels.INTO_NEXT_DAY : null;
	}

	// ----- Plan de bloques -----

	/** Elige tamano de letra y pares por bloque segun el ancho util (contrato de informes, algoritmo de bloques). */
	static Plan plan(WindowDayGrid grid, float usable) {
		int pairs = Math.max(1, grid.pairCount());
		Set<String> words = labelWords(grid);
		for (float size : SIZES) {
			if (identityWidth(size) + pairs * pairWidth(size, words) <= usable) {
				return new Plan(size, pairs);
			}
		}
		float size = identityWidth(BLOCK_SIZE) + pairWidth(BLOCK_SIZE, words) <= usable ? BLOCK_SIZE
				: SIZES[SIZES.length - 1];
		int capacity = (int) ((usable - identityWidth(size)) / pairWidth(size, words));
		return new Plan(size, Math.max(1, capacity));
	}

	/** Anchos relativos: identificacion, pares y total; lo que sobra del ancho util se suma a la columna del nombre. */
	private static float[] widths(Plan plan, int pairs, float usable, WindowDayGrid grid) {
		float size = plan.size();
		Set<String> words = labelWords(grid);
		float cell = cellWidth(size, words);
		float date = dateWidth(size);
		float code = codeWidth(size);
		float total = totalWidth(size);
		float name = Math.max(NAME_AT_8 * size / 8, usable - date - code - total - pairs * 2 * cell);
		float[] widths = new float[3 + pairs * 2 + 1];
		widths[0] = date;
		widths[1] = code;
		widths[2] = name;
		for (int index = 0; index < pairs * 2; index++) {
			widths[3 + index] = cell;
		}
		widths[widths.length - 1] = total;
		return widths;
	}

	private static float identityWidth(float size) {
		return dateWidth(size) + codeWidth(size) + NAME_AT_8 * size / 8 + totalWidth(size);
	}

	private static float dateWidth(float size) {
		return Math.max(CorporatePdf.textWidth("00/00/0000", size), CorporatePdf.textWidth("Fecha", size) * BOLD) + PAD;
	}

	private static float codeWidth(float size) {
		return Math.max(CorporatePdf.textWidth("000000", size), CorporatePdf.textWidth("Código", size) * BOLD) + PAD;
	}

	/** La palabra mas larga del encabezado «Total confirmado», el total (h:mm) y sus minutos. */
	private static float totalWidth(float size) {
		return Math.max(Math.max(CorporatePdf.textWidth("000:00", size), CorporatePdf.textWidth("0000 min", size)),
				CorporatePdf.textWidth("confirmado", size) * BOLD) + PAD;
	}

	private static float pairWidth(float size, Set<String> words) {
		return 2 * cellWidth(size, words);
	}

	/**
	 * Ancho de una celda de hora: lo que cabe la hora 24:00, el encabezado «Inicio 00» y la palabra mas larga de las
	 * etiquetas que aparecen en el conjunto, para que ninguna palabra se parta a mitad.
	 */
	private static float cellWidth(float size, Set<String> words) {
		float widest = Math.max(CorporatePdf.textWidth("24:00", size), CorporatePdf.textWidth("Inicio 00", size) * BOLD);
		for (String word : words) {
			widest = Math.max(widest, CorporatePdf.textWidth(word, size));
		}
		return widest + PAD;
	}

	/** Palabras de las etiquetas de estado y de limite que realmente aparecen en el conjunto. */
	private static Set<String> labelWords(WindowDayGrid grid) {
		Set<String> labels = new LinkedHashSet<>();
		for (Row row : grid.rows()) {
			for (Slice slice : row.slices()) {
				if (slice.state() != WindowState.CONFIRMED) {
					labels.add(WindowDaysLabels.state(slice.state()));
				}
				if (slice.continuesFromPreviousDay()) {
					labels.add(WindowDaysLabels.FROM_PREVIOUS_DAY);
				}
				if (slice.pendingClose()) {
					labels.add("Cierre pendiente (provisional");
				}
				else if (slice.continuesIntoNextDay()) {
					labels.add(WindowDaysLabels.INTO_NEXT_DAY);
				}
			}
		}
		Set<String> words = new LinkedHashSet<>();
		labels.forEach(label -> words.addAll(List.of(label.split("\\s+"))));
		return words;
	}

	private static void notes(CorporatePdf pdf, WindowDaysReport report, boolean continued) {
		pdf.section("Notas");
		pdf.note("Cada ventana se reparte entre los días que ocupa en la zona America/Guayaquil. Una hora de 24:00 o de"
				+ " 00:00 marcada como «Continúa al día siguiente» o «Viene del día anterior» es el límite entre dos"
				+ " días, no la hora real de inicio o de fin de la ventana.");
		pdf.note("El total inactivo confirmado suma solo los tramos de ventanas confirmadas.");
		if (report.nonConfirmed().containsKey(WindowState.OPEN)) {
			pdf.note("Las ventanas abiertas llegan hasta la fecha de corte; sus minutos son provisionales y no suman al"
					+ " total confirmado.");
		}
		if (continued) {
			pdf.note("Los pares continúan en bloques con numeración consecutiva. El total confirmado de cada fecha y"
					+ " cargador aparece una sola vez, en el último bloque de su fila.");
		}
	}
}
