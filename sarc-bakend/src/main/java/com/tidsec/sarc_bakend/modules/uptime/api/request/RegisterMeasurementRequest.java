package com.tidsec.sarc_bakend.modules.uptime.api.request;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;

import com.tidsec.sarc_bakend.modules.uptime.application.command.RegisterMeasurementCommand;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementOrigin;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementSource;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.PeriodType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Los minutos se aceptan decimales: un valor no entero se conserva como observacion (FR-007). */
public record RegisterMeasurementRequest(@NotNull UUID connectorId, @NotNull MeasurementSource source,
		@Schema(nullable = true) OffsetDateTime periodStart, @Schema(nullable = true) OffsetDateTime periodEnd,
		@Schema(nullable = true) PeriodType periodType,
		boolean exactConfirmed, @NotNull BigDecimal availableMinutes, @NotNull BigDecimal occupiedMinutes,
		@NotNull BigDecimal faultMinutes, @NotNull BigDecimal offlineMinutes, BigDecimal reportedPercent,
		@NotNull MeasurementOrigin origin, @Size(max = 4000) String sourceText, LocalDate referenceWeek,
		@Schema(nullable = true) CaptureMode captureMode) {

	/** {@code RANGE} (por defecto) es la captura de siempre; {@code WEEKLY_REPORT} es el informe semanal oficial. */
	public enum CaptureMode {
		RANGE, WEEKLY_REPORT
	}

	private boolean weekly() {
		return captureMode == CaptureMode.WEEKLY_REPORT;
	}

	/**
	 * La captura de rango exige Desde, Hasta y tipo; el informe semanal exige la semana y, si trae horario real,
	 * ambos limites (FR-127). Sin horario se conserva «Horario real no informado» y no se generan horas.
	 */
	@JsonIgnore
	@Schema(hidden = true)
	@AssertTrue(message = "Indique Desde, Hasta y el tipo de periodo; en el informe semanal, la semana de referencia y ambos limites o ninguno")
	public boolean isScheduleConsistent() {
		if (weekly()) {
			return referenceWeek != null && (periodStart == null) == (periodEnd == null);
		}
		return periodStart != null && periodEnd != null && periodType != null;
	}


	public RegisterMeasurementCommand toCommand() {
		return new RegisterMeasurementCommand(connectorId, source, periodStart == null ? null : periodStart.toInstant(),
				periodEnd == null ? null : periodEnd.toInstant(), weekly() ? PeriodType.ROLLING_7D : periodType,
				exactConfirmed, availableMinutes, occupiedMinutes, faultMinutes, offlineMinutes, reportedPercent, origin,
				sourceText, referenceWeek, weekly());
	}
}
