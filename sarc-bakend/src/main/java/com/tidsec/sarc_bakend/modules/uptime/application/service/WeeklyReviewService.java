package com.tidsec.sarc_bakend.modules.uptime.application.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.Measurement;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.CandidateSnapshot;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.DecisionAction;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionEntry;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionOutcome;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionTrigger;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewDecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.UptimeScope;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.WeeklyOfficialCalculator;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.WeeklyOfficialPolicy;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.WeeklyOfficialPolicy.ReviewCase;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository.WeekPresence;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionLedgerRepository;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyReviewDecisionRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.catalog.ConnectorDirectory;
import com.tidsec.sarc_bakend.shared.catalog.ConnectorQuery;
import com.tidsec.sarc_bakend.shared.catalog.MeasurableConnector;
import com.tidsec.sarc_bakend.shared.domain.AdministrativeStatus;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Revision de casos semanales (feature 012, FR-123 y FR-124): lista los duplicados, las lecturas sin semana y las
 * semanas incoherentes con sus candidatas, y registra decisiones individuales o en lote. Una decision guarda la
 * instantanea de las candidatas (con su revision validada vigente) y solo vale mientras no cambien; nunca modifica una
 * lectura. Se consulta y se decide tambien antes de aplicar el reconocimiento: cada decision escribe su fila
 * {@code REVIEW_DECISION} en el libro sin depender de la habilitacion.
 */
@Service
@PreAuthorize(UptimePermissions.EDITORS)
public class WeeklyReviewService {

	private final MeasurementRepository measurements;
	private final WeeklyFactsLoader loader;
	private final WeeklyReviewDecisionRepository decisions;
	private final WeeklyRecognitionLedgerRepository ledger;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final OperatingZone zone;
	private final Clock clock;

	WeeklyReviewService(MeasurementRepository measurements, WeeklyFactsLoader loader,
			WeeklyReviewDecisionRepository decisions, WeeklyRecognitionLedgerRepository ledger, AuditTrail audit,
			CurrentActor actor, OperatingZone zone, Clock clock) {
		this.measurements = measurements;
		this.loader = loader;
		this.decisions = decisions;
		this.ledger = ledger;
		this.audit = audit;
		this.actor = actor;
		this.zone = zone;
		this.clock = clock;
	}

	// ----- Lectura -----

	/** Un candidato de un caso: la lectura y lo que hace falta para elegirla. */
	public record Candidate(UUID measurementId, UUID validatedRevisionId, WeeklyRoute route, BigDecimal percent,
			Instant realStart, Instant realEnd) {
	}

	public record PreviousDecision(DecisionAction action, String justification, Instant decidedAt) {
	}

	public record Case(String caseId, UUID connectorId, String connectorLabel, LocalDate referenceWeek,
			WeeklyReviewReason reason, boolean samePercent, List<Candidate> candidates,
			PreviousDecision previousDecision) {
	}

	public record Cases(List<Case> items, Map<WeeklyReviewReason, Integer> totals, int page, int size,
			long totalElements) {
	}

	public record CaseFilter(WeeklyReviewReason reason, Boolean samePercent, String network, LocalDate fromWeek,
			LocalDate toWeek, int page, int size) {
	}

	@Transactional(readOnly = true)
	public Cases cases(CaseFilter filter) {
		Loaded loaded = load();
		List<Case> all = loaded.cases.stream().map(c -> describe(c, loaded)).toList();
		Map<WeeklyReviewReason, Integer> totals = new EnumMap<>(WeeklyReviewReason.class);
		for (WeeklyReviewReason reason : WeeklyReviewReason.values()) {
			totals.put(reason, 0);
		}
		all.forEach(c -> totals.merge(c.reason(), 1, Integer::sum));
		List<Case> matching = all.stream()
				.filter(c -> filter.reason() == null || c.reason() == filter.reason())
				.filter(c -> filter.samePercent() == null || c.samePercent() == filter.samePercent())
				.filter(c -> filter.network() == null || filter.network().equals(loaded.networkOf(c.connectorId())))
				.filter(c -> filter.fromWeek() == null || c.referenceWeek() != null && !c.referenceWeek().isBefore(filter.fromWeek()))
				.filter(c -> filter.toWeek() == null || c.referenceWeek() != null && !c.referenceWeek().isAfter(filter.toWeek()))
				.toList();
		int from = Math.min(filter.page() * filter.size(), matching.size());
		int to = Math.min(from + filter.size(), matching.size());
		return new Cases(matching.subList(from, to), totals, filter.page(), filter.size(), matching.size());
	}

	private Case describe(ReviewCase review, Loaded loaded) {
		List<Candidate> candidates = review.candidates().stream()
				.map(f -> new Candidate(f.measurementId(), f.validatedRevisionId(), WeeklyOfficialPolicy.routeOf(f),
						WeeklyOfficialCalculator.percentOf(f).map(WeeklyOfficialCalculator.Percent::value).orElse(null),
						f.temporalPrecision() == com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.TemporalPrecision.KNOWN_RANGE ? f.periodStart() : null,
						f.temporalPrecision() == com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.TemporalPrecision.KNOWN_RANGE ? f.periodEnd() : null))
				.toList();
		MeasurableConnector connector = loaded.connector(review.connectorId());
		WeeklyReviewDecision previous = review.week() == null ? null
				: loaded.decisions.stream().filter(d -> d.connectorId().equals(review.connectorId())
						&& d.referenceWeek().equals(review.week())).findFirst().orElse(null);
		return new Case(review.caseId(), review.connectorId(),
				connector == null ? "" : connector.equipmentName() + " / Conector " + connector.ordinal(), review.week(),
				review.reason(), samePercent(candidates), candidates,
				previous == null ? null : new PreviousDecision(previous.action(), previous.justification(), previous.decidedAt()));
	}

	/** Mismos porcentajes a dos decimales (FR-124): solo entonces cabe resolver varios casos en lote. */
	private static boolean samePercent(List<Candidate> candidates) {
		Set<BigDecimal> distinct = candidates.stream().map(Candidate::percent)
				.map(p -> p == null ? null : p.setScale(2, RoundingMode.HALF_UP)).collect(Collectors.toSet());
		return candidates.size() > 1 && distinct.size() == 1 && !distinct.contains(null);
	}

	// ----- Decisiones -----

	/** Una decision sobre un caso; {@code candidateRevisions} es lo que la persona vio al consultar. */
	public record Decision(UUID connectorId, LocalDate referenceWeek, DecisionAction action, UUID chosenMeasurementId,
			UUID measurementId, LocalDate assignedWeek, Map<UUID, UUID> candidateRevisions, String justification) {
	}

	public record CaseRef(UUID connectorId, LocalDate referenceWeek, Map<UUID, UUID> candidateRevisions) {
	}

	public record BatchItem(UUID connectorId, LocalDate referenceWeek, String reason) {
	}

	public record BatchResult(UUID batchId, int applied, List<BatchItem> keptInReview, List<BatchItem> rejected) {
	}

	@Transactional
	public void decide(Decision request) {
		String justification = justification(request.justification());
		Loaded loaded = load();
		ReviewCase review = findCase(loaded, request.connectorId(), request.referenceWeek(), request.measurementId());
		requireSameCandidates(review, request.candidateRevisions());
		Instant now = clock.instant();
		switch (request.action()) {
			case CHOOSE -> {
				MeasurementFact chosen = review.candidates().stream()
						.filter(f -> f.measurementId().equals(request.chosenMeasurementId())).findFirst()
						.orElseThrow(() -> new BusinessRuleException("UPTIME_WEEKLY_CHOICE_INVALID",
								"La lectura elegida no es una de las candidatas del caso."));
				if (review.reason() == WeeklyReviewReason.INCOHERENT_WEEK
						&& WeeklyOfficialPolicy.evaluate(chosen, review.week(), loaded.ids, loaded.today, zone.zone())
								.reason() != RecognitionReason.WINDOW_MARGIN) {
					throw new BusinessRuleException("UPTIME_WEEKLY_CHOICE_INVALID",
							"Solo se puede aceptar una lectura cuyo horario real queda fuera del margen de la semana.");
				}
				save(review, chosen, DecisionAction.CHOOSE, review.week(), justification, null, now);
			}
			case KEEP_PROVISIONAL -> {
				MeasurementFact kept = review.candidates().stream()
						.filter(f -> f.measurementId().equals(request.measurementId())).findFirst()
						.orElse(review.candidates().get(0));
				if (review.week() == null) {
					throw new BusinessRuleException("UPTIME_WEEKLY_CHOICE_INVALID",
							"Asigne primero la semana de referencia antes de dejarla fuera del informe semanal.");
				}
				save(review, kept, DecisionAction.KEEP_PROVISIONAL, review.week(), justification, null, now);
			}
			case ASSIGN_WEEK -> {
				LocalDate week = request.assignedWeek();
				if (review.reason() != WeeklyReviewReason.NO_REFERENCE_WEEK) {
					throw new BusinessRuleException("UPTIME_WEEKLY_CHOICE_INVALID",
							"Solo una lectura sin semana de referencia admite asignarle una.");
				}
				if (week == null || week.getDayOfWeek() != DayOfWeek.MONDAY
						|| week.plusWeeks(1).isAfter(LocalDate.now(clock.withZone(zone.zone())))) {
					throw new BusinessRuleException("UPTIME_WEEK_NOT_ALIGNED",
							"La semana asignada debe comenzar en lunes y estar cerrada.");
				}
				save(review, review.candidates().get(0), DecisionAction.ASSIGN_WEEK, week, justification, null, now);
			}
		}
	}

	/**
	 * Lote de casos con el mismo porcentaje (FR-124): elige por via la candidata de ese origen, solo donde la via deja
	 * una. Un caso con porcentajes distintos se rechaza; uno con dos candidatas de la misma via sigue en revision. Todas
	 * las decisiones llevan el mismo {@code decisionBatchId} y la justificacion del lote.
	 */
	@Transactional
	public BatchResult decideBatch(WeeklyRoute route, String rawJustification, List<CaseRef> cases) {
		String justification = justification(rawJustification);
		Loaded loaded = load();
		UUID batchId = UUID.randomUUID();
		Instant now = clock.instant();
		int applied = 0;
		List<BatchItem> kept = new ArrayList<>();
		List<BatchItem> rejected = new ArrayList<>();
		for (CaseRef ref : cases) {
			Optional<ReviewCase> found = loaded.cases.stream().filter(c -> c.week() != null
					&& c.connectorId().equals(ref.connectorId()) && c.week().equals(ref.referenceWeek())).findFirst();
			if (found.isEmpty() || !sameRevisions(found.get(), ref.candidateRevisions())) {
				rejected.add(new BatchItem(ref.connectorId(), ref.referenceWeek(), "CASE_CHANGED"));
				continue;
			}
			ReviewCase review = found.get();
			if (review.reason() != WeeklyReviewReason.DUPLICATE || !samePercentOf(review)) {
				rejected.add(new BatchItem(ref.connectorId(), ref.referenceWeek(), "PERCENT_DIFFERS"));
				continue;
			}
			List<MeasurementFact> byRoute = review.candidates().stream()
					.filter(f -> WeeklyOfficialPolicy.routeOf(f) == route).toList();
			if (byRoute.size() != 1) {
				kept.add(new BatchItem(ref.connectorId(), ref.referenceWeek(), "ROUTE_NOT_UNIQUE"));
				continue;
			}
			save(review, byRoute.get(0), DecisionAction.CHOOSE, review.week(), justification, batchId, now);
			applied++;
		}
		return new BatchResult(batchId, applied, kept, rejected);
	}

	private void save(ReviewCase review, MeasurementFact subject, DecisionAction action, LocalDate week,
			String justification, UUID batchId, Instant now) {
		List<CandidateSnapshot> snapshot = review.candidates().stream()
				.map(f -> new CandidateSnapshot(f.measurementId(), f.validatedRevisionId(), 0,
						WeeklyOfficialCalculator.percentOf(f).map(WeeklyOfficialCalculator.Percent::value).orElse(null)))
				.toList();
		UUID author = actor.id().orElse(null);
		WeeklyReviewDecision decision = new WeeklyReviewDecision(UUID.randomUUID(), review.connectorId(), week,
				review.reason(), action, action == DecisionAction.KEEP_PROVISIONAL ? null : subject.measurementId(),
				action == DecisionAction.CHOOSE ? WeeklyOfficialPolicy.routeOf(subject) : null, snapshot, justification,
				batchId, now, author);
		decisions.replaceAndSave(decision, now);
		// La fila del libro se escribe siempre: los casos se deciden antes de aplicar el reconocimiento.
		Measurement measurement = measurements.findById(subject.measurementId()).orElseThrow();
		int revision = measurement.getEffectiveRevision() != null ? measurement.getEffectiveRevision()
				: measurement.getLatestRevision();
		ledger.append(new RecognitionEntry(null, measurement.getId(), measurement.getVersion(), revision,
				measurement.getConnectorId(), week, WeeklyOfficialPolicy.VERSION,
				action == DecisionAction.KEEP_PROVISIONAL ? RecognitionOutcome.NOT_ELIGIBLE : RecognitionOutcome.OFFICIAL,
				null, null, RecognitionTrigger.REVIEW_DECISION, now, author));
		Map<String, String> details = new HashMap<>();
		details.put("action", action.name());
		details.put("reason", review.reason().name());
		details.put("measurementId", measurement.getId().toString());
		if (week != null) {
			details.put("referenceWeek", week.toString());
		}
		if (batchId != null) {
			details.put("decisionBatchId", batchId.toString());
		}
		audit.record("UPTIME_WEEKLY_DECISION", "UPTIME_WEEKLY_PAIR", decision.id(), details);
	}

	private static String justification(String text) {
		if (text == null || text.isBlank()) {
			throw new BusinessRuleException("UPTIME_WEEKLY_JUSTIFICATION_REQUIRED", "Indique la justificación de la decisión.");
		}
		return text.strip();
	}

	private ReviewCase findCase(Loaded loaded, UUID connectorId, LocalDate week, UUID measurementId) {
		return loaded.cases.stream().filter(c -> week == null
				? c.week() == null && c.candidates().stream().anyMatch(f -> f.measurementId().equals(measurementId))
				: c.connectorId().equals(connectorId) && week.equals(c.week())).findFirst()
				.orElseThrow(() -> new ConflictException("UPTIME_WEEKLY_CASE_CHANGED",
						"El caso ya no está abierto o sus candidatas cambiaron: consulte la lista de nuevo."));
	}

	private static void requireSameCandidates(ReviewCase review, Map<UUID, UUID> seen) {
		if (!sameRevisions(review, seen)) {
			throw new ConflictException("UPTIME_WEEKLY_CASE_CHANGED",
					"Las candidatas del caso cambiaron desde que lo consultó: revise el caso vigente.");
		}
	}

	/** Las candidatas y su revision validada vigente son las que vio la persona; una correccion pendiente no cuenta. */
	private static boolean sameRevisions(ReviewCase review, Map<UUID, UUID> seen) {
		Map<UUID, UUID> current = new HashMap<>();
		review.candidates().forEach(f -> current.put(f.measurementId(), f.validatedRevisionId()));
		return seen != null && current.equals(seen);
	}

	private static boolean samePercentOf(ReviewCase review) {
		Set<BigDecimal> distinct = review.candidates().stream()
				.map(f -> WeeklyOfficialCalculator.percentOf(f).map(WeeklyOfficialCalculator.Percent::value).orElse(null))
				.map(p -> p == null ? null : p.setScale(2, RoundingMode.HALF_UP)).collect(Collectors.toSet());
		return distinct.size() == 1 && !distinct.contains(null);
	}

	// ----- Carga -----

	private record Loaded(List<MeasurableConnector> scope, List<WeeklyReviewDecision> decisions, List<ReviewCase> cases,
			Set<UUID> ids, LocalDate today) {

		MeasurableConnector connector(UUID id) {
			return scope.stream().filter(c -> c.connectorId().equals(id)).findFirst().orElse(null);
		}

		String networkOf(UUID id) {
			MeasurableConnector connector = connector(id);
			return connector == null ? null : connector.network().name();
		}
	}

	private Loaded load() {
		WeeklyFactsLoader.Weekly weekly = loader.load();
		return new Loaded(weekly.scope(), weekly.decisions(), WeeklyOfficialPolicy.reviewCases(weekly.facts(),
				weekly.decisions(), weekly.ids(), weekly.today(), zone.zone()), weekly.ids(), weekly.today());
	}
}
