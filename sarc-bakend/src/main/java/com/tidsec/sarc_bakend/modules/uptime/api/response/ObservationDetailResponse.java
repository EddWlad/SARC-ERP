package com.tidsec.sarc_bakend.modules.uptime.api.response;

import java.util.List;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.Measurement;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementRevision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.Observation;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.TemporalPrecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.ObservationDetails;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.PeriodRules;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Observacion con el campo que hay que corregir, lo digitado y lo esperado (Feature 012, FR-146). {@code field} es
 * nulo cuando no apunta a un solo campo (la suma de estados, la duracion).
 */
public record ObservationDetailResponse(Observation code, boolean validatable, @Schema(nullable = true) String field,
		@Schema(nullable = true) String entered, @Schema(nullable = true) String expected, String message) {

	private static final long WEEK_MINUTES = 7 * 24 * 60;

	static List<ObservationDetailResponse> of(Measurement measurement, MeasurementRevision revision) {
		Long duration = measurement.getTemporalPrecision() == TemporalPrecision.KNOWN_RANGE
				? PeriodRules.durationMinutes(measurement.getPeriodStart(), measurement.getPeriodEnd())
				: WEEK_MINUTES;
		var reading = new ObservationDetails.Reading(revision.getAvailableMinutes(), revision.getOccupiedMinutes(),
				revision.getFaultMinutes(), revision.getOfflineMinutes(), revision.getReportedPercent(), duration);
		return ObservationDetails.describe(revision.getObservations(), reading).stream()
				.map(d -> new ObservationDetailResponse(d.code(), d.validatable(), d.field(), d.entered(), d.expected(),
						d.message()))
				.toList();
	}
}
