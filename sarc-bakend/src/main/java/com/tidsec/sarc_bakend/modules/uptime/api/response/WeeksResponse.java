package com.tidsec.sarc_bakend.modules.uptime.api.response;

import java.time.LocalDate;
import java.util.List;

import com.tidsec.sarc_bakend.modules.uptime.application.service.UptimeWeeksQuery.WeeksResult;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.OfficialStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeekOption;

import io.swagger.v3.oas.annotations.media.Schema;

/** Semanas del selector compacto; {@code defaultWeek} es la primera de la lista y es nula si no hay semanas. */
public record WeeksResponse(List<Week> weeks, @Schema(nullable = true) LocalDate defaultWeek) {

	public record Week(LocalDate weekStart, LocalDate weekEnd, String label, boolean hasReadings,
			OfficialStatus officialStatus) {

		static Week from(WeekOption option) {
			return new Week(option.weekStart(), option.weekEnd(), option.label(), option.hasReadings(),
					option.officialStatus());
		}
	}

	public static WeeksResponse from(WeeksResult result) {
		return new WeeksResponse(result.weeks().stream().map(Week::from).toList(), result.defaultWeek());
	}
}
