package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Punto de tendencia semanal. {@code value} 0,00 con MEASURED es una caida; null es sin medicion o en revision. */
public record TrendPoint(LocalDate weekStart, TrendMethod method, BigDecimal value, TrendPointStatus status,
		int coverage, int pairs) {
}
