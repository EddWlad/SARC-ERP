package com.tidsec.sarc_bakend.modules.intermittency.domain.model.window;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Lectura de ventanas por dia y punto (Feature 011): proyeccion en memoria, no persistida, de donde salen la vista,
 * el PDF y el Excel con el mismo reparto, el mismo orden y los mismos totales (FR-019, FR-028). Una ventana sigue
 * siendo un solo evento; el reparto solo define sus tramos diarios.
 *
 * @param rows todas las filas del conjunto autorizado, ordenadas (FR-005)
 * @param pairCount maximo de tramos de cualquier fila del conjunto
 * @param windowCount ventanas distintas con algun tramo en el conjunto: la cifra del tope por informe
 * @param sliceCount tramos del conjunto
 * @param confirmedMinutes suma de los tramos de ventanas confirmadas
 * @param cutOff instante de la lectura: una ventana abierta llega hasta el
 * @param appliedStates estados efectivos tras aplicar el permiso de quien consulta
 * @param from primer dia del rango efectivo
 * @param to dia exclusivo del rango efectivo
 */
public record WindowDayGrid(List<Row> rows, int pairCount, int windowCount, int sliceCount, long confirmedMinutes,
		Instant cutOff, List<WindowState> appliedStates, LocalDate from, LocalDate to) {

	/**
	 * Tramo de una ventana dentro de un dia. {@code startMinute} y {@code endMinute} son minutos desde las 00:00
	 * (24:00 = 1.440); {@code endMinute} es nulo solo en el tramo con el cierre pendiente de una ventana abierta,
	 * cuyos {@code minutes} llegan hasta el corte y son provisionales.
	 */
	public record Slice(UUID windowId, WindowState state, LocalDate day, int startMinute, Integer endMinute, int minutes,
			boolean continuesFromPreviousDay, boolean continuesIntoNextDay, boolean pendingClose, boolean provisional,
			String comment) {
	}

	/** Comentario autorizado de una fila: {@code pair} nulo si es el comun a todas sus ventanas. */
	public record Comment(Integer pair, String text) {
	}

	/** Grupo de tramos de un punto y un dia: la unidad de paginacion. {@code code} es nulo si el punto no lo tiene. */
	public record Row(LocalDate day, UUID equipmentId, String code, String name, List<Slice> slices,
			long confirmedMinutes, List<Comment> comments) {
	}

	/** Grupos completos de la pagina pedida (desde 0); una pagina fuera de rango queda vacia. */
	public List<Row> pageOfRows(int page, int size) {
		long first = (long) page * size;
		if (first >= rows.size()) {
			return List.of();
		}
		return rows.subList((int) first, (int) Math.min(rows.size(), first + size));
	}

	public int totalPages(int size) {
		return (rows.size() + size - 1) / size;
	}
}
