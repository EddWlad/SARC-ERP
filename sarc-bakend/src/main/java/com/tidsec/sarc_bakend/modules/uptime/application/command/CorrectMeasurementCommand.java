package com.tidsec.sarc_bakend.modules.uptime.application.command;

import java.math.BigDecimal;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.PeriodType;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.ReadingClass;

/**
 * Nueva revision sobre la version leida. La justificacion es obligatoria. {@code statesReported} nulo conserva lo
 * vigente: una lectura de solo porcentaje sigue asi mientras no se digiten estados (Feature 012, FR-145).
 */
public record CorrectMeasurementCommand(long version, ReadingClass readingClass, PeriodType periodType,
		boolean exactConfirmed, BigDecimal availableMinutes, BigDecimal occupiedMinutes, BigDecimal faultMinutes,
		BigDecimal offlineMinutes, BigDecimal reportedPercent, String justification, Boolean statesReported) {

	public CorrectMeasurementCommand(long version, ReadingClass readingClass, PeriodType periodType,
			boolean exactConfirmed, BigDecimal availableMinutes, BigDecimal occupiedMinutes, BigDecimal faultMinutes,
			BigDecimal offlineMinutes, BigDecimal reportedPercent, String justification) {
		this(version, readingClass, periodType, exactConfirmed, availableMinutes, occupiedMinutes, faultMinutes,
				offlineMinutes, reportedPercent, justification, null);
	}

	public boolean noStates() {
		return availableMinutes == null && occupiedMinutes == null && faultMinutes == null && offlineMinutes == null;
	}
}
