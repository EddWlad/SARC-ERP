package com.tidsec.sarc_bakend.modules.intermittency.infrastructure.report;

import java.util.ArrayList;
import java.util.List;

import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Comment;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Row;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Slice;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.DurationText;

/**
 * Textos del informe de Ventanas por dia, comunes al PDF y al Excel para que ambos digan lo mismo: estados, limites de
 * dia, cierre pendiente, horas y comentario de la fila.
 */
final class WindowDaysLabels {

	static final String FROM_PREVIOUS_DAY = "Viene del día anterior";
	static final String INTO_NEXT_DAY = "Continúa al día siguiente";

	private WindowDaysLabels() {
	}

	static String state(WindowState state) {
		return switch (state) {
			case CONFIRMED -> "Confirmada";
			case OPEN -> "Abierta";
			case REVIEW -> "Por revisar";
			case TEST -> "Prueba";
			case ANNULLED -> "Anulada";
		};
	}

	/** Minutos desde las 00:00 como {@code HH:mm}; 1.440 es 24:00. */
	static String clock(int minute) {
		return "%02d:%02d".formatted(minute / 60, minute % 60);
	}

	/** Horas acumuladas y minutos, por ejemplo 1:10. */
	static String hoursAndMinutes(long minutes) {
		return DurationText.hoursAndMinutes(minutes);
	}

	/** Marca de limite de dia o de cierre pendiente de un tramo; vacia si no tiene ninguna. */
	static String limit(Slice slice) {
		List<String> marks = new ArrayList<>();
		if (slice.continuesFromPreviousDay()) {
			marks.add(FROM_PREVIOUS_DAY);
		}
		if (slice.pendingClose()) {
			marks.add(pending(slice));
		}
		else if (slice.continuesIntoNextDay()) {
			marks.add(INTO_NEXT_DAY);
		}
		return String.join("; ", marks);
	}

	/** Cierre pendiente de una ventana abierta, con los minutos provisionales de ese tramo. */
	static String pending(Slice slice) {
		return "Cierre pendiente (provisional " + hoursAndMinutes(slice.minutes()) + ")";
	}

	/**
	 * Comentario autorizado de la fila, completo y sin recortar (FR-023): el comun a todas sus ventanas, o uno por cada
	 * par con su numero, en lineas separadas. Vacio si ninguna ventana tiene comentario.
	 */
	static String comment(Row row) {
		List<String> lines = new ArrayList<>();
		for (Comment comment : row.comments()) {
			lines.add(comment.pair() == null ? comment.text() : "Par " + comment.pair() + ": " + comment.text());
		}
		return String.join("\n", lines);
	}
}
