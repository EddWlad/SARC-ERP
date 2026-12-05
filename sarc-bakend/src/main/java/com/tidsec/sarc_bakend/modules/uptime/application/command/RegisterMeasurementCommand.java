package com.tidsec.sarc_bakend.modules.uptime.application.command;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementOrigin;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementSource;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.PeriodType;

/**
 * Lectura digitada o interpretada de un bloque. Los minutos llegan como numero, sin redondear. {@code statesReported}
 * falso: la fuente solo informo el porcentaje y los cuatro estados llegan nulos (Feature 012, FR-145).
 */
public record RegisterMeasurementCommand(UUID connectorId, MeasurementSource source, Instant periodStart,
		Instant periodEnd, PeriodType periodType, boolean exactConfirmed, BigDecimal availableMinutes,
		BigDecimal occupiedMinutes, BigDecimal faultMinutes, BigDecimal offlineMinutes, BigDecimal reportedPercent,
		MeasurementOrigin origin, String sourceText, LocalDate referenceWeek, boolean weeklyReport,
		boolean statesReported) {
    public RegisterMeasurementCommand(UUID connectorId,MeasurementSource source,Instant periodStart,Instant periodEnd,
            PeriodType periodType,boolean exactConfirmed,BigDecimal availableMinutes,BigDecimal occupiedMinutes,
            BigDecimal faultMinutes,BigDecimal offlineMinutes,BigDecimal reportedPercent,MeasurementOrigin origin,
            String sourceText,LocalDate referenceWeek,boolean weeklyReport) {
        this(connectorId,source,periodStart,periodEnd,periodType,exactConfirmed,availableMinutes,occupiedMinutes,
            faultMinutes,offlineMinutes,reportedPercent,origin,sourceText,referenceWeek,weeklyReport,true);
    }
    /** Informe semanal oficial: horario real opcional; sin el, solo la semana de referencia (FR-127). */
    public RegisterMeasurementCommand(UUID connectorId,MeasurementSource source,Instant periodStart,Instant periodEnd,
            PeriodType periodType,boolean exactConfirmed,BigDecimal availableMinutes,BigDecimal occupiedMinutes,
            BigDecimal faultMinutes,BigDecimal offlineMinutes,BigDecimal reportedPercent,MeasurementOrigin origin,
            String sourceText,LocalDate referenceWeek) {
        this(connectorId,source,periodStart,periodEnd,periodType,exactConfirmed,availableMinutes,occupiedMinutes,
            faultMinutes,offlineMinutes,reportedPercent,origin,sourceText,referenceWeek,false);
    }
    public RegisterMeasurementCommand(UUID connectorId,MeasurementSource source,Instant periodStart,Instant periodEnd,
            PeriodType periodType,boolean exactConfirmed,BigDecimal availableMinutes,BigDecimal occupiedMinutes,
            BigDecimal faultMinutes,BigDecimal offlineMinutes,BigDecimal reportedPercent,MeasurementOrigin origin,
            String sourceText) {
        this(connectorId,source,periodStart,periodEnd,periodType,exactConfirmed,availableMinutes,occupiedMinutes,
            faultMinutes,offlineMinutes,reportedPercent,origin,sourceText,null,false);
    }
}
