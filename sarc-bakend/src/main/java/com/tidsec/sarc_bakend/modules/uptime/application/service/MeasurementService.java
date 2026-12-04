package com.tidsec.sarc_bakend.modules.uptime.application.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementPeriod;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.PeriodType;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.TemporalPrecision;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.tidsec.sarc_bakend.modules.uptime.application.command.ClassifyCommand;
import com.tidsec.sarc_bakend.modules.uptime.application.command.CorrectMeasurementCommand;
import com.tidsec.sarc_bakend.modules.uptime.application.command.RegisterMeasurementCommand;
import com.tidsec.sarc_bakend.modules.uptime.application.port.MeasurementBlockParser;
import com.tidsec.sarc_bakend.modules.uptime.application.result.ClassificationResult;
import com.tidsec.sarc_bakend.modules.uptime.application.result.MeasurementView;
import com.tidsec.sarc_bakend.modules.uptime.application.result.RegistrationResult;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.Measurement;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementOrigin;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementRevision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.ReadingClass;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.RevisionData;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.UptimeBasis;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.MeasurementRules;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.PeriodRules;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.UptimeScope;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionTrigger;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.catalog.ConnectorDirectory;
import com.tidsec.sarc_bakend.shared.catalog.ConnectorQuery;
import com.tidsec.sarc_bakend.shared.catalog.MeasurableConnector;
import com.tidsec.sarc_bakend.shared.domain.AdministrativeStatus;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.error.NotFoundException;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Alta de mediciones. Sin transaccion de clase: una alta concurrente rompe la unicidad y aborta su
 * transaccion, de modo que el reconocimiento de la existente corre en otra.
 */
@Service
@PreAuthorize(UptimePermissions.EDITORS)
public class MeasurementService {

	private final MeasurementRepository measurements;
	private final ConnectorDirectory connectors;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final OperatingZone zone;
	private final Clock clock;
	private final TransactionTemplate transactions;
	private final MeasurementBlockParser blockParser;
	private final WeeklyRecognitionLedger recognition;

	MeasurementService(MeasurementRepository measurements, ConnectorDirectory connectors, AuditTrail audit,
			CurrentActor actor, OperatingZone zone, Clock clock, TransactionTemplate transactions,
			MeasurementBlockParser blockParser, WeeklyRecognitionLedger recognition) {
		this.recognition = recognition;
		this.measurements = measurements;
		this.connectors = connectors;
		this.audit = audit;
		this.actor = actor;
		this.zone = zone;
		this.clock = clock;
		this.transactions = transactions;
		this.blockParser = blockParser;
	}

	/** Interpreta sin guardar: la persona revisa los valores antes de registrar. */
	public MeasurementBlockParser.Block parseBlock(String text) {
		return blockParser.parse(text);
	}

	public RegistrationResult register(RegisterMeasurementCommand command) {
		try {
			return transactions.execute(status -> registerInTransaction(command));
		}
		catch (DataIntegrityViolationException concurrent) {
			return transactions.execute(status -> recognize(command));
		}
	}

	/** Nueva revision; copia la etiqueta de la fecha del hecho y deja intacta la vigente. */
	public MeasurementView correct(UUID id, CorrectMeasurementCommand command) {
		return transactions.execute(status -> correctInTransaction(id, command));
	}

	private MeasurementView correctInTransaction(UUID id, CorrectMeasurementCommand command) {
		Measurement measurement = measurements.findById(id)
				.orElseThrow(() -> new NotFoundException("UPTIME_MEASUREMENT_NOT_FOUND", "Medicion no encontrada."));
		measurement.requireVersion(command.version());
		Instant now = clock.instant();
		measurement.getPeriod().validate(command.periodType(),command.exactConfirmed(),now);
		MeasurementRevision latest = measurements.findRevision(id, measurement.getLatestRevision()).orElseThrow();
		RevisionData data = correctionData(command, measurement, latest, now);
		MeasurementRevision revision = measurement.correct(data, latest, now);
		measurements.save(measurement);
		measurements.saveRevision(revision);
		audit.record("UPTIME_MEASUREMENT_CORRECTED", "UPTIME_MEASUREMENT", id,
				Map.of("previous", summary(latest), "current", summary(revision)));
		recognition.record(measurement, revision, RecognitionTrigger.CORRECTION);
		return new MeasurementView(measurement, revision);
	}

	private RevisionData correctionData(CorrectMeasurementCommand command, Measurement measurement,
			MeasurementRevision latest, Instant now) {
		UUID author = actor.id().orElse(null);
		UUID confirmedBy = command.exactConfirmed() ? author : null;
		Instant confirmedAt = command.exactConfirmed() ? now : null;
		if (command.readingClass() != ReadingClass.MEASURED) {
			return new RevisionData(command.readingClass(), command.periodType(), null, null, null, null, null, List.of(),
					command.justification(), MeasurementOrigin.MANUAL, null, null, latest.getEquipmentLabel(),
					latest.getEquipmentCode(), latest.getConnectorTypeLabel(), confirmedBy, confirmedAt, author, now,
					UptimeBasis.STATES);
		}
		if (!statesReported(command, latest)) {
			return percentOnlyCorrection(command, measurement, latest, confirmedBy, confirmedAt, author, now);
		}
		// Un informe semanal sin Ocupado se corrige igual: sin Ocupado sigue valiendo el uptime informado.
		UptimeBasis basis = latest.getUptimeBasis() == UptimeBasis.REPORTED_PERCENT && command.occupiedMinutes() == null
				? UptimeBasis.REPORTED_PERCENT : UptimeBasis.STATES;
		requireAllMinutes(command, basis);
		// Sin un porcentaje nuevo, la correccion conserva el que informo la fuente.
		BigDecimal reported = (basis == UptimeBasis.REPORTED_PERCENT || measurement.getTemporalPrecision()==com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.TemporalPrecision.REFERENCE_WEEK) && command.reportedPercent() == null
				? latest.getReportedPercent() : command.reportedPercent();
		MeasurementRules.Assessment assessment = MeasurementRules.assess(
				new MeasurementRules.Values(command.availableMinutes(), command.occupiedMinutes(),
						command.faultMinutes(), command.offlineMinutes(), reported, basis),
				measurement.getPeriod(),
				command.periodType());
		return new RevisionData(ReadingClass.MEASURED, command.periodType(), assessment.available(),
				assessment.occupied(), assessment.fault(), assessment.offline(), reported,
				assessment.observations(), command.justification(), MeasurementOrigin.MANUAL, null,
				sourceValues(command.availableMinutes(), command.occupiedMinutes(), command.faultMinutes(),
						command.offlineMinutes(), reported, null),
				latest.getEquipmentLabel(), latest.getEquipmentCode(), latest.getConnectorTypeLabel(), confirmedBy,
				confirmedAt, author, now, assessment.basis());
	}

	/** Sin indicarlo, una lectura de solo porcentaje lo sigue siendo mientras no se digiten estados (FR-145). */
	private static boolean statesReported(CorrectMeasurementCommand command, MeasurementRevision latest) {
		if (command.statesReported() != null) {
			return command.statesReported();
		}
		return latest.isStatesReported() || !command.noStates();
	}

	private RevisionData percentOnlyCorrection(CorrectMeasurementCommand command, Measurement measurement,
			MeasurementRevision latest, UUID confirmedBy, Instant confirmedAt, UUID author, Instant now) {
		BigDecimal reported = command.reportedPercent() == null ? latest.getReportedPercent() : command.reportedPercent();
		if (!command.noStates() || reported == null
				|| measurement.getTemporalPrecision() != TemporalPrecision.REFERENCE_WEEK) {
			throw new BusinessRuleException("UPTIME_STATES_NOT_REPORTED_INVALID",
					"Sin estados informados, registra solo el porcentaje del informe semanal, sin horario real.");
		}
		MeasurementRules.Assessment assessment = MeasurementRules.assess(
				MeasurementRules.Values.percentOnly(reported), measurement.getPeriod(), command.periodType());
		return new RevisionData(ReadingClass.MEASURED, command.periodType(), null, null, null, null, reported,
				assessment.observations(), command.justification(), MeasurementOrigin.MANUAL, null,
				sourceValues(null, null, null, null, reported, null), latest.getEquipmentLabel(),
				latest.getEquipmentCode(), latest.getConnectorTypeLabel(), confirmedBy, confirmedAt, author, now,
				UptimeBasis.REPORTED_PERCENT, false);
	}

	private static void requireAllMinutes(CorrectMeasurementCommand command, UptimeBasis basis) {
		boolean occupiedMissing = basis == UptimeBasis.STATES && command.occupiedMinutes() == null;
		if (command.availableMinutes() == null || occupiedMissing || command.faultMinutes() == null
				|| command.offlineMinutes() == null) {
			throw new BusinessRuleException("UPTIME_MINUTES_REQUIRED", basis == UptimeBasis.STATES
					? "Ingresa los cuatro tiempos." : "Ingresa Disponible, Con falla y Fuera de línea.");
		}
	}

	private static String summary(MeasurementRevision revision) {
		return "%s %s/%s/%s/%s".formatted(revision.getReadingClass(), revision.getAvailableMinutes(),
				revision.getOccupiedMinutes(), revision.getFaultMinutes(), revision.getOfflineMinutes());
	}

	/** Marca especial por conector. Una medicion distinta se informa, nunca se sobrescribe. */
	public List<ClassificationResult> classify(ClassifyCommand command) {
		if (command.readingClass() == ReadingClass.MEASURED) {
			throw new BusinessRuleException("UPTIME_CLASS_INVALID", "Elige Sin datos, Fuera de alcance o Retirado.");
		}
		return transactions.execute(status -> {
			Instant now = clock.instant();
			PeriodRules.check(command.periodStart(), command.periodEnd(), command.periodType(), command.exactConfirmed(),
					now, zone.zone());
			return targets(command).stream().map(connector -> classifyOne(command, connector, now)).toList();
		});
	}

	private List<MeasurableConnector> targets(ClassifyCommand command) {
		if (command.connectorId() != null) {
			return List.of(measurable(command.connectorId()));
		}
		return connectors.search(new ConnectorQuery(null, null, null, null, command.equipmentId())).stream()
				.filter(connector -> UptimeScope.includes(connector.network(), connector.type()))
				.filter(MeasurableConnector::connectorActive).toList();
	}

	private ClassificationResult classifyOne(ClassifyCommand command, MeasurableConnector connector, Instant now) {
		UUID author = actor.id().orElse(null);
		RevisionData data = new RevisionData(command.readingClass(), command.periodType(), null, null, null, null, null,
				List.of(), command.justification(), MeasurementOrigin.MANUAL, null, null, connector.equipmentName(),
				connector.assignedCode(), connector.connectorTypeName(), command.exactConfirmed() ? author : null,
				command.exactConfirmed() ? now : null, author, now, UptimeBasis.STATES);
		var existing = measurements.findByIdentity(connector.connectorId(), command.source(), command.periodStart(),
				command.periodEnd());
		if (existing.isEmpty()) {
			Measurement measurement = Measurement.open(connector.connectorId(), connector.equipmentId(), command.source(),
					command.periodStart(), command.periodEnd(), zone.zone().getId());
			MeasurementRevision revision = measurement.register(data);
			measurements.save(measurement);
			measurements.saveRevision(revision);
			audit.record("UPTIME_MEASUREMENT_CREATED", "UPTIME_MEASUREMENT", measurement.getId(),
					Map.of("connectorId", connector.connectorId().toString(), "readingClass",
							command.readingClass().name()));
			return new ClassificationResult(connector.connectorId(), ClassificationResult.Outcome.CREATED,
					measurement.getId());
		}
		Measurement measurement = existing.get();
		MeasurementRevision latest = measurements.findRevision(measurement.getId(), measurement.getLatestRevision())
				.orElseThrow();
		return new ClassificationResult(connector.connectorId(), latest.sameReading(data)
				? ClassificationResult.Outcome.IDENTICAL : ClassificationResult.Outcome.DIFFERS, measurement.getId());
	}

	private RegistrationResult registerInTransaction(RegisterMeasurementCommand command) {
		Instant now = clock.instant();
		capturePeriod(command).validate(command.periodType(),command.exactConfirmed(),now);
		MeasurableConnector connector = measurable(command.connectorId());
		RevisionData data = revisionData(command, connector, now);
		return measurements.findByIdentity(command.connectorId(), command.source(), capturePeriod(command))
				.map(existing -> compare(existing, data, command.referenceWeek()))
				.orElseGet(() -> create(command, connector, data));
	}

	private RegistrationResult recognize(RegisterMeasurementCommand command) {
		MeasurableConnector connector = measurable(command.connectorId());
		RevisionData data = revisionData(command, connector, clock.instant());
		Measurement existing = measurements.findByIdentity(command.connectorId(), command.source(),
				capturePeriod(command)).orElseThrow(() -> new ConflictException(
						"DATA_INTEGRITY_VIOLATION", "La medición no se pudo registrar."));
		return compare(existing, data, command.referenceWeek());
	}

	private RegistrationResult create(RegisterMeasurementCommand command, MeasurableConnector connector,
			RevisionData data) {
		Measurement measurement = Measurement.open(connector.connectorId(), connector.equipmentId(), command.source(),
				capturePeriod(command));
		MeasurementRevision revision = measurement.register(data);
		measurements.save(measurement);
		measurements.saveRevision(revision);
		audit.record("UPTIME_MEASUREMENT_CREATED", "UPTIME_MEASUREMENT", measurement.getId(),
				Map.of("connectorId", connector.connectorId().toString(), "periodType", data.periodType().name(),
						"observations", data.observations().toString()));
		return new RegistrationResult(RegistrationResult.Outcome.CREATED, new MeasurementView(measurement, revision));
	}

	private RegistrationResult compare(Measurement existing, RevisionData data, java.time.LocalDate referenceWeek) {
        if (!Objects.equals(existing.getReferenceWeek(), referenceWeek))
            throw new ConflictException("UPTIME_REFERENCE_DIFFERS",
                "Ese intervalo ya pertenece a otra referencia. Concilia el cambio de forma explicita.",
                Map.of("id",existing.getId(),"version",existing.getVersion()));

		MeasurementRevision latest = measurements.findRevision(existing.getId(), existing.getLatestRevision())
				.orElseThrow();
		if (latest.sameReading(data)) {
			return new RegistrationResult(RegistrationResult.Outcome.IDENTICAL, new MeasurementView(existing, latest));
		}
		throw new ConflictException("UPTIME_MEASUREMENT_DIFFERS",
				"Ya existe una medición distinta para ese conector y período.",
				Map.of("id", existing.getId(), "version", existing.getVersion()));
	}

	private MeasurableConnector measurable(UUID connectorId) {
		MeasurableConnector connector = connectors.findByIds(List.of(connectorId)).get(connectorId);
		if (connector == null || connector.equipmentStatus() == AdministrativeStatus.DELETED) {
			throw new BusinessRuleException("UPTIME_CONNECTOR_NOT_MEASURABLE", "El conector no se puede medir.");
		}
		if (!UptimeScope.includes(connector.network(), connector.type())) {
			throw new BusinessRuleException("UPTIME_OUT_OF_SCOPE", "Esta infraestructura no se evalua en uptime.");
		}
		return connector;
	}

    private MeasurementPeriod capturePeriod(RegisterMeasurementCommand command) {
        if (command.weeklyReport()) return weeklyPeriod(command);
        if (command.periodType() == PeriodType.ROLLING_7D && command.referenceWeek() == null)
            throw new BusinessRuleException("UPTIME_REFERENCE_REQUIRED","Indica la semana de referencia del informe.");
        return MeasurementPeriod.known(command.periodStart(),command.periodEnd(),zone.zone().getId(),command.referenceWeek());
    }

	/**
	 * Informe semanal oficial (FR-127): la semana va de lunes a domingo y ya esta cerrada. Con horario real se guarda el
	 * rango con su semana; sin el, solo la semana, y no se generan horas.
	 */
	private MeasurementPeriod weeklyPeriod(RegisterMeasurementCommand command) {
		LocalDate week = command.referenceWeek();
		if (week == null || week.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new BusinessRuleException("UPTIME_WEEK_NOT_ALIGNED", "La semana del informe debe comenzar en lunes.");
		}
		if (week.plusWeeks(1).isAfter(LocalDate.now(clock.withZone(zone.zone())))) {
			throw new BusinessRuleException("UPTIME_WEEK_NOT_CLOSED",
					"Esa semana aún no termina: registre el informe cuando haya cerrado.");
		}
		if (command.periodStart() == null) {
			return MeasurementPeriod.reference(week, zone.zone().getId());
		}
		return MeasurementPeriod.known(command.periodStart(), command.periodEnd(), zone.zone().getId(), week);
	}

	private RevisionData revisionData(RegisterMeasurementCommand command, MeasurableConnector connector, Instant now) {
		requireStatesNotReportedValid(command);
		MeasurementRules.Values values = command.statesReported()
				? new MeasurementRules.Values(command.availableMinutes(), command.occupiedMinutes(),
						command.faultMinutes(), command.offlineMinutes(), command.reportedPercent())
				: MeasurementRules.Values.percentOnly(command.reportedPercent());
		MeasurementRules.Assessment assessment = MeasurementRules.assess(values, capturePeriod(command),
				command.periodType());
		UUID author = actor.id().orElse(null);
		return new RevisionData(ReadingClass.MEASURED, command.periodType(), assessment.available(),
				assessment.occupied(), assessment.fault(), assessment.offline(), command.reportedPercent(),
				assessment.observations(), null, command.origin(), null,
				sourceValues(command.availableMinutes(), command.occupiedMinutes(), command.faultMinutes(),
						command.offlineMinutes(), command.reportedPercent(), command.sourceText()),
				connector.equipmentName(), connector.assignedCode(), connector.connectorTypeName(),
				command.exactConfirmed() ? author : null, command.exactConfirmed() ? now : null, author, now,
				assessment.basis(), command.statesReported());
	}

	/**
	 * «Enerlink solo informó el porcentaje» (FR-145): solo en el informe semanal sin horario real, con el porcentaje y
	 * sin ningun estado. Nunca se completan minutos desconocidos.
	 */
	private static void requireStatesNotReportedValid(RegisterMeasurementCommand command) {
		if (command.statesReported()) {
			return;
		}
		boolean anyState = command.availableMinutes() != null || command.occupiedMinutes() != null
				|| command.faultMinutes() != null || command.offlineMinutes() != null;
		if (!command.weeklyReport() || command.periodStart() != null || command.reportedPercent() == null || anyState) {
			throw new BusinessRuleException("UPTIME_STATES_NOT_REPORTED_INVALID",
					"Sin estados informados, registra solo el porcentaje del informe semanal, sin horario real.");
		}
	}

	/** Conserva lo digitado tal como llego, tambien en captura manual. */
	private static Map<String, Object> sourceValues(BigDecimal available, BigDecimal occupied, BigDecimal fault,
			BigDecimal offline, BigDecimal reportedPercent, String sourceText) {
		Map<String, Object> values = new HashMap<>();
		if (available != null) {
			values.put("availableMinutes", available.toPlainString());
		}
		if (occupied != null) {
			values.put("occupiedMinutes", occupied.toPlainString());
		}
		if (fault != null) {
			values.put("faultMinutes", fault.toPlainString());
		}
		if (offline != null) {
			values.put("offlineMinutes", offline.toPlainString());
		}
		if (reportedPercent != null) {
			values.put("reportedPercent", reportedPercent.toPlainString());
		}
		if (sourceText != null) {
			values.put("sourceText", sourceText);
		}
		return values;
	}
}
