package com.tidsec.sarc_bakend.modules.intermittency.application.result;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;

/**
 * Informe de Ventanas por dia: el conjunto completo autorizado (la misma cuadricula que lee la vista) y el texto de
 * su encabezado. {@code scope} reune periodo, zona, puntos y estados, y es tambien el alcance que se archiva.
 */
public record WindowDaysReport(String scope, Instant cutOff, WindowDayGrid grid) {

	/** Tramos y minutos de un estado. */
	public record StateTotal(int slices, long minutes) {
	}

	public int rows() {
		return grid.rows().size();
	}

	/**
	 * Lo que no es confirmado, por estado y aparte de lo confirmado: nunca se mezcla con el total confirmado (FR-024).
	 * Vacio si el conjunto solo tiene ventanas confirmadas.
	 */
	public Map<WindowState, StateTotal> nonConfirmed() {
		Map<WindowState, StateTotal> totals = new EnumMap<>(WindowState.class);
		for (WindowDayGrid.Row row : grid.rows()) {
			for (WindowDayGrid.Slice slice : row.slices()) {
				if (slice.state() != WindowState.CONFIRMED) {
					totals.merge(slice.state(), new StateTotal(1, slice.minutes()),
							(a, b) -> new StateTotal(a.slices() + b.slices(), a.minutes() + b.minutes()));
				}
			}
		}
		return totals;
	}

	/** Verdadero si algun tramo no es de una ventana confirmada: el informe lleva contenido operativo. */
	public boolean hasNonConfirmed() {
		return !nonConfirmed().isEmpty();
	}
}
