package com.tidsec.sarc_bakend.modules.intermittency.domain.policy;

import java.text.Collator;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.IntermittencyWindow;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Comment;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Row;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Slice;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;

/**
 * Convierte ventanas en filas por dia operativo y punto (FR-001 a FR-007, FR-013 a FR-019, FR-023). Es la unica
 * funcion de reparto, agrupacion y orden de la feature, asi que la vista, el PDF y el Excel no pueden diferir.
 * Puro: no conoce repositorios ni autorizacion; recibe solo las ventanas que quien consulta puede ver.
 */
public final class WindowDayGridBuilder {

	/** Nombre y codigo actuales de un punto (D12); {@code code} es nulo si no tiene. */
	public record PointInfo(String code, String name) {
	}

	private static final Comparator<IntermittencyWindow> WINDOW_ORDER = Comparator
			.comparing(IntermittencyWindow::getStartAt)
			.thenComparing(IntermittencyWindow::getEndAt, Comparator.nullsLast(Comparator.naturalOrder()))
			.thenComparing(IntermittencyWindow::getId);

	private final PeriodSlicer slicer;

	public WindowDayGridBuilder(PeriodSlicer slicer) {
		this.slicer = slicer;
	}

	/**
	 * @param windows las ventanas visibles que intersecan {@code [from, to)}; sus comentarios ya estan autorizados
	 * @param points nombre y codigo actuales por punto; si falta uno se usa la etiqueta del hecho y no hay codigo
	 * @param from inicio del rango; {@link Instant#EPOCH} si no se pidio limite inferior
	 * @param to fin exclusivo del rango
	 * @param appliedStates estados efectivos de la consulta, para devolverlos
	 */
	public WindowDayGrid build(Collection<IntermittencyWindow> windows, Map<UUID, PointInfo> points, Instant from,
			Instant to, Instant cutOff, List<WindowState> appliedStates) {
		Map<Key, List<Slice>> groups = new LinkedHashMap<>();
		Map<Key, String> labels = new LinkedHashMap<>();
		Set<UUID> distinctWindows = new HashSet<>();
		int sliceCount = 0;
		for (IntermittencyWindow window : windows.stream().sorted(WINDOW_ORDER).toList()) {
			for (PeriodSlicer.DayPart part : slicer.partsByDay(window.getStartAt(), window.getEndAt(), from, to,
					cutOff)) {
				Key key = new Key(part.day(), window.getEquipmentId());
				groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(sliceOf(window, part));
				labels.putIfAbsent(key, window.getPointLabel());
				distinctWindows.add(window.getId());
				sliceCount++;
			}
		}
		List<Row> rows = new ArrayList<>();
		groups.forEach((key, slices) -> {
			PointInfo point = points.get(key.equipmentId());
			String name = point == null ? labels.get(key) : point.name();
			String code = point == null ? null : point.code();
			long confirmed = slices.stream().filter(slice -> slice.state() == WindowState.CONFIRMED)
					.mapToLong(Slice::minutes).sum();
			rows.add(new Row(key.day(), key.equipmentId(), code, name, List.copyOf(slices), confirmed,
					comments(slices)));
		});
		rows.sort(rowOrder());
		int pairCount = rows.stream().mapToInt(row -> row.slices().size()).max().orElse(0);
		long confirmedMinutes = rows.stream().mapToLong(Row::confirmedMinutes).sum();
		LocalDate fromDay = from.equals(Instant.EPOCH)
				? rows.stream().map(Row::day).min(Comparator.naturalOrder()).orElse(slicer.dayOf(cutOff))
				: slicer.dayOf(from);
		return new WindowDayGrid(List.copyOf(rows), pairCount, distinctWindows.size(), sliceCount, confirmedMinutes,
				cutOff, List.copyOf(appliedStates), fromDay, slicer.dayOf(to));
	}

	/** Tramo de una ventana en un dia, con su estado; la misma conversion para la vista y para el detalle. */
	public static Slice sliceOf(IntermittencyWindow window, PeriodSlicer.DayPart part) {
		boolean open = window.getState() == WindowState.OPEN;
		return new Slice(window.getId(), window.getState(), part.day(), part.startMinute(),
				part.pendingClose() ? null : part.endMinute(), part.minutes(), part.continuesFromPreviousDay(),
				part.continuesIntoNextDay(), part.pendingClose(), open, window.getComment());
	}

	/**
	 * Regla del comentario (FR-023): uno solo, sin numero de par, si todas las ventanas de la fila tienen el mismo; una
	 * ventana sin comentario no coincide con una que lo tiene. Si difieren, uno por cada par que lo tiene.
	 */
	private static List<Comment> comments(List<Slice> slices) {
		List<String> texts = slices.stream().map(slice -> blankToNull(slice.comment())).toList();
		if (texts.stream().allMatch(java.util.Objects::isNull)) {
			return List.of();
		}
		String first = texts.get(0);
		if (first != null && texts.stream().allMatch(first::equals)) {
			return List.of(new Comment(null, first));
		}
		List<Comment> byPair = new ArrayList<>();
		for (int index = 0; index < texts.size(); index++) {
			if (texts.get(index) != null) {
				byPair.add(new Comment(index + 1, texts.get(index)));
			}
		}
		return byPair;
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.strip();
	}

	/** Dia ascendente, nombre sin distinguir mayusculas ni tildes, codigo (los nulos al final) e identidad (FR-005). */
	private static Comparator<Row> rowOrder() {
		Collator collator = Collator.getInstance(Locale.forLanguageTag("es"));
		collator.setStrength(Collator.PRIMARY);
		return Comparator.comparing(Row::day).thenComparing(Row::name, collator)
				.thenComparing(Row::code, Comparator.nullsLast(Comparator.naturalOrder()))
				.thenComparing(Row::equipmentId);
	}

	private record Key(LocalDate day, UUID equipmentId) {
	}
}
