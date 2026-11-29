package com.tidsec.sarc_bakend.modules.intermittency.api.response;

import java.util.UUID;

import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Slice;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Tramo de una ventana dentro de un dia: {@code startTime} y {@code endTime} son {@code HH:mm} de 00:00 a 24:00.
 * {@code endTime} es nulo solo en el tramo con el cierre pendiente de una ventana abierta, cuyos {@code minutes}
 * llegan hasta el corte y son provisionales: no suman al total confirmado de la fila.
 */
public record WindowDaySliceResponse(int pair, UUID windowId, WindowState state, String startTime,
		@Schema(nullable = true) String endTime, int minutes, boolean provisional,
		boolean continuesFromPreviousDay, boolean continuesIntoNextDay, boolean pendingClose) {

	public static WindowDaySliceResponse from(int pair, Slice slice) {
		return new WindowDaySliceResponse(pair, slice.windowId(), slice.state(), clock(slice.startMinute()),
				slice.endMinute() == null ? null : clock(slice.endMinute()), slice.minutes(), slice.provisional(),
				slice.continuesFromPreviousDay(), slice.continuesIntoNextDay(), slice.pendingClose());
	}

	/** Minutos desde las 00:00 como {@code HH:mm}; 1.440 es 24:00. */
	public static String clock(int minute) {
		return "%02d:%02d".formatted(minute / 60, minute % 60);
	}
}
