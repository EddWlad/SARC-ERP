package com.tidsec.sarc_bakend.modules.intermittency.api.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Row;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.DurationText;

import io.swagger.v3.oas.annotations.media.Schema;

/** Fila de la vista: un punto en un dia, con todos sus tramos y el total inactivo confirmado (FR-002). */
public record WindowDayRowResponse(LocalDate day, UUID equipmentId, @Schema(nullable = true) String code, String name,
		List<WindowCommentResponse> comments, long confirmedMinutes, String confirmedText,
		List<WindowDaySliceResponse> slices) {

	public static WindowDayRowResponse from(Row row) {
		List<WindowDaySliceResponse> slices = new java.util.ArrayList<>();
		for (int index = 0; index < row.slices().size(); index++) {
			slices.add(WindowDaySliceResponse.from(index + 1, row.slices().get(index)));
		}
		return new WindowDayRowResponse(row.day(), row.equipmentId(), row.code(), row.name(),
				row.comments().stream().map(comment -> new WindowCommentResponse(comment.pair(), comment.text()))
						.toList(),
				row.confirmedMinutes(), DurationText.hoursAndMinutes(row.confirmedMinutes()), List.copyOf(slices));
	}
}
