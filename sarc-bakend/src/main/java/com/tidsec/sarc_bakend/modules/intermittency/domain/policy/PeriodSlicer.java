package com.tidsec.sarc_bakend.modules.intermittency.domain.policy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Reparte una ventana {@code [inicio, fin)} entre los dias locales y los periodos (FR-013): a cada uno le
 * toca solo el tiempo que cae dentro, sin duplicar el evento. Una ventana abierta llega hasta
 * {@code min(corte, hasta)}. Todos los limites son minutos exactos, asi que las duraciones son enteras.
 */
public final class PeriodSlicer {

	/** Minutos de una ventana que caen en un dia local. */
	public record DaySlice(LocalDate day, long minutes) {
	}

	/** Minutos de un dia local: America/Guayaquil no tiene horario de verano, asi que todos los dias miden lo mismo. */
	public static final int MINUTES_PER_DAY = 1_440;

	/**
	 * Parte de una ventana dentro de un dia local, con sus limites en minutos desde las 00:00 (FR-013 a FR-016).
	 * {@code endMinute} va de 1 a 1.440 (24:00); en el tramo del dia del corte de una ventana abierta es el minuto del
	 * corte. {@code continuesFromPreviousDay} indica que la ventana empezo antes de este dia;
	 * {@code continuesIntoNextDay}, que sigue despues de el; {@code pendingClose}, que es el tramo del dia del corte
	 * de una ventana abierta, cuyo cierre sigue pendiente.
	 */
	public record DayPart(LocalDate day, int startMinute, int endMinute, boolean continuesFromPreviousDay,
			boolean continuesIntoNextDay, boolean pendingClose) {

		public int minutes() {
			return endMinute - startMinute;
		}
	}

	private final ZoneId zone;

	public PeriodSlicer(ZoneId zone) {
		this.zone = zone;
	}

	/** Minutos de la ventana dentro de {@code [from, to)}; cero si no se intersecan. */
	public long minutesWithin(Instant start, Instant end, Instant from, Instant to, Instant cutOff) {
		Instant effectiveEnd = effectiveEnd(end, to, cutOff);
		Instant lower = start.isAfter(from) ? start : from;
		Instant upper = effectiveEnd.isBefore(to) ? effectiveEnd : to;
		return upper.isAfter(lower) ? Duration.between(lower, upper).toMinutes() : 0;
	}

	/** Reparto por dia local de la parte de la ventana que cae en {@code [from, to)}, solo dias con tiempo. */
	public List<DaySlice> byDay(Instant start, Instant end, Instant from, Instant to, Instant cutOff) {
		Instant effectiveEnd = effectiveEnd(end, to, cutOff);
		Instant cursor = start.isAfter(from) ? start : from;
		Instant limit = effectiveEnd.isBefore(to) ? effectiveEnd : to;
		List<DaySlice> slices = new ArrayList<>();
		while (cursor.isBefore(limit)) {
			LocalDate day = cursor.atZone(zone).toLocalDate();
			Instant nextMidnight = day.plusDays(1).atStartOfDay(zone).toInstant();
			Instant sliceEnd = nextMidnight.isBefore(limit) ? nextMidnight : limit;
			slices.add(new DaySlice(day, Duration.between(cursor, sliceEnd).toMinutes()));
			cursor = sliceEnd;
		}
		return slices;
	}

	/**
	 * Tramos diarios con limites de la parte de la ventana que cae en {@code [from, to)}: inicio inclusivo y fin
	 * exclusivo de cada dia local, minutos enteros y ningun tramo vacio (una ventana que termina exactamente a las
	 * 00:00 no aporta tramo al dia siguiente). Las marcas de continuidad se calculan sobre la ventana completa, no
	 * sobre el rango pedido: el primer tramo visible de una ventana que empezo antes del rango «viene del dia
	 * anterior». Una ventana abierta llega hasta el corte.
	 */
	public List<DayPart> partsByDay(Instant start, Instant end, Instant from, Instant to, Instant cutOff) {
		Instant effectiveEnd = effectiveEnd(end, to, cutOff);
		Instant cursor = start.isAfter(from) ? start : from;
		Instant limit = effectiveEnd.isBefore(to) ? effectiveEnd : to;
		LocalDate cutOffDay = dayOf(cutOff);
		List<DayPart> parts = new ArrayList<>();
		while (cursor.isBefore(limit)) {
			LocalDate day = cursor.atZone(zone).toLocalDate();
			Instant dayStart = startOf(day);
			Instant nextMidnight = startOf(day.plusDays(1));
			Instant partEnd = nextMidnight.isBefore(limit) ? nextMidnight : limit;
			boolean open = end == null;
			boolean cameFromBefore = start.isBefore(dayStart);
			boolean continues = open ? day.isBefore(cutOffDay) : end.isAfter(nextMidnight);
			boolean pending = open && day.equals(cutOffDay);
			int startMinute = (int) Duration.between(dayStart, cursor).toMinutes();
			int endMinute = (int) Duration.between(dayStart, partEnd).toMinutes();
			parts.add(new DayPart(day, startMinute, endMinute, cameFromBefore, continues, pending));
			cursor = partEnd;
		}
		return parts;
	}

	public LocalDate dayOf(Instant instant) {
		return instant.atZone(zone).toLocalDate();
	}

	public Instant startOf(LocalDate day) {
		return day.atStartOfDay(zone).toInstant();
	}

	private static Instant effectiveEnd(Instant end, Instant to, Instant cutOff) {
		if (end != null) {
			return end;
		}
		return cutOff.isBefore(to) ? cutOff : to;
	}
}
