package com.tidsec.sarc_bakend.modules.intermittency.api.response;

import java.time.LocalDate;

import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Slice;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Tramo diario de una ventana en su detalle: el mismo calculo que la lectura por dia. {@code endTime} es nulo solo en
 * el tramo con el cierre pendiente de una ventana abierta.
 */
public record WindowDetailSliceResponse(LocalDate day, String startTime, @Schema(nullable = true) String endTime,
		int minutes, boolean provisional, boolean continuesFromPreviousDay, boolean continuesIntoNextDay,
		boolean pendingClose) {

	public static WindowDetailSliceResponse from(Slice slice) {
		return new WindowDetailSliceResponse(slice.day(), WindowDaySliceResponse.clock(slice.startMinute()),
				slice.endMinute() == null ? null : WindowDaySliceResponse.clock(slice.endMinute()), slice.minutes(),
				slice.provisional(), slice.continuesFromPreviousDay(), slice.continuesIntoNextDay(),
				slice.pendingClose());
	}
}
