package com.tidsec.sarc_bakend.modules.uptime.application.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.uptime.application.port.WeeklyRecognitionGate;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.Measurement;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementRevision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.TemporalPrecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionEntry;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionOutcome;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionTrigger;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.WeeklyOfficialPolicy;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionLedgerRepository;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Libro diario del reconocimiento (feature 012, FR-121, research R9): cuando la presentacion oficial esta habilitada,
 * cada validacion, correccion, exclusion, restauracion o confirmacion de importacion de una lectura semanal agrega su
 * fila en la misma transaccion, con el criterio aplicado y sin crear una version nueva de la lectura. Antes de la
 * habilitacion no escribe nada. Cada fila evalua la lectura sola: los duplicados entre lecturas del mismo par los
 * decide la politica al clasificar el par y la ejecucion historica.
 */
@Component
class WeeklyRecognitionLedger {

	private final WeeklyRecognitionGate gate;
	private final WeeklyRecognitionLedgerRepository ledger;
	private final CurrentActor actor;
	private final Clock clock;
	private final OperatingZone zone;

	WeeklyRecognitionLedger(WeeklyRecognitionGate gate, WeeklyRecognitionLedgerRepository ledger, CurrentActor actor,
			Clock clock, OperatingZone zone) {
		this.gate = gate;
		this.ledger = ledger;
		this.actor = actor;
		this.clock = clock;
		this.zone = zone;
	}

	/** {@code revision} es la que se acaba de validar, corregir o importar; la vigente si la operacion no la cambia. */
	void record(Measurement measurement, MeasurementRevision revision, RecognitionTrigger trigger) {
		if (!isWeekly(measurement) || !gate.isEnabled()) {
			return;
		}
		MeasurementFact fact = fact(measurement, revision);
		LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
		var evaluation = WeeklyOfficialPolicy.evaluate(fact, measurement.getReferenceWeek(),
				Set.of(measurement.getConnectorId()), today, zone.zone());
		RecognitionOutcome outcome = evaluation.eligible() ? RecognitionOutcome.OFFICIAL
				: evaluation.reviewReason().isPresent() ? RecognitionOutcome.IN_REVIEW : RecognitionOutcome.NOT_ELIGIBLE;
		BigDecimal margin = evaluation.marginDays();
		ledger.append(new RecognitionEntry(null, measurement.getId(), measurement.getVersion(), revision.getRevision(),
				measurement.getConnectorId(), measurement.getReferenceWeek(), WeeklyOfficialPolicy.VERSION, outcome,
				evaluation.reason(), margin, trigger, clock.instant(), actor.id().orElse(null)));
	}

	private static boolean isWeekly(Measurement measurement) {
		return measurement.getTemporalPrecision() == TemporalPrecision.REFERENCE_WEEK
				|| measurement.getTemporalPrecision() == TemporalPrecision.KNOWN_RANGE
						&& measurement.getReferenceWeek() != null;
	}

	/** La lectura con lo que la politica necesita; la validacion es la de la medicion, no la de esta revision. */
	private static MeasurementFact fact(Measurement measurement, MeasurementRevision revision) {
		boolean validated = measurement.getEffectiveRevision() != null;
		boolean pendingLatest = revision.getRevision() > (measurement.getEffectiveRevision() == null ? 0
				: measurement.getEffectiveRevision());
		return new MeasurementFact(measurement.getId(), measurement.getConnectorId(), measurement.getEquipmentId(),
				measurement.getPeriodStart(), measurement.getPeriodEnd(),
				measurement.effectivePeriodType(revision.getPeriodType()), revision.getReadingClass(), validated,
				measurement.isExcluded(), null, null, null, pendingLatest, !revision.getObservations().isEmpty(), null,
				measurement.getTemporalPrecision(), measurement.getReferenceWeek(), revision.getReportedPercent(), null,
				null, null, null, null, true, measurement.getVersion(), null);
	}
}
