package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

import java.time.LocalDate;

/** Una semana de la lista del selector compacto (FR-151, data-model §2.9). */
public record WeekOption(LocalDate weekStart, LocalDate weekEnd, String label, boolean hasReadings,
		OfficialStatus officialStatus) {
}
