package com.tidsec.sarc_bakend.modules.uptime.application.result;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.PercentProvenance;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.StateMinutes;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.TrendPointStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;

/**
 * El bloque «Informe semanal oficial» del resumen (feature 012, contracts/uptime-weekly-official-api.md §3): la cifra
 * del rango como media de pares conector-semana, su cobertura, los casos en revision como numero, la tendencia por
 * semana y el detalle por conector con su procedencia. Dashboard, PDF y Excel lo leen de aqui.
 */
public record WeeklyOfficialView(LocalDate fromWeek, LocalDate toWeek, Kpi kpi, List<Week> weeks,
		List<ConnectorRow> connectors) {

	/** {@code value} es nulo sin pares oficiales; {@code expectedPairs} es conectores en alcance por semanas. */
	public record Kpi(BigDecimal value, int pairs, int expectedPairs, int coverage, int inReview) {
	}

	/** Un punto de la tendencia: 0,00 con MEASURED es una caida; nulo es «Sin medicion» o «En revision». */
	public record Week(LocalDate weekStart, BigDecimal value, TrendPointStatus status, int pairs) {
	}

	/**
	 * Un par oficial: procedencia del porcentaje y via, el horario real si lo hay y los cuatro estados, o
	 * {@code states.reported() == false} cuando Enerlink solo informo el porcentaje.
	 */
	public record ConnectorRow(UUID measurementId, UUID connectorId, String equipmentName, int ordinal, String network,
			LocalDate weekStart, BigDecimal value, PercentProvenance provenance, WeeklyRoute route, Instant realStart,
			Instant realEnd, StateMinutes states) {

		public String label() {
			return equipmentName + " / Conector " + ordinal;
		}
	}

	/** Las lecturas que ya son oficiales: dejan de presentarse como provisionales (FR-121). */
	public java.util.Set<UUID> recognizedMeasurements() {
		return connectors.stream().map(ConnectorRow::measurementId).collect(java.util.stream.Collectors.toSet());
	}
}
