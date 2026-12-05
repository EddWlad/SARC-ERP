package com.tidsec.sarc_bakend.modules.uptime.domain.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.PeriodType;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.ReadingClass;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.TemporalPrecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.CandidateSnapshot;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.DecisionAction;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.StateMinutes;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyPair;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRecognitionRun;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewDecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyStatus;

/**
 * Politica del informe semanal oficial (feature 012, FR-120 a FR-125, research R8, data-model §2.5). Decide, para cada
 * par conector-semana, si hay una lectura oficial, un caso en revision o ninguna medicion. Es pura: no escribe en las
 * mediciones, asi que reconocer el historico no cambia valores, fechas, fuente, validacion ni historial. Una lectura que
 * despues se corrige, excluye o duplica sale sola de lo oficial.
 */
public final class WeeklyOfficialPolicy {

	/** Version de la politica; coincide con la del reconocimiento historico. */
	public static final String VERSION = WeeklyRecognitionRun.POLICY_VERSION;

	/** Dias de margen entre el fin de la semana y el fin real de la ventana capturada (FR-120.6, confirmado). */
	public static final int MARGIN_DAYS = 7;

	private static final BigDecimal SECONDS_PER_DAY = BigDecimal.valueOf(Duration.ofDays(1).toSeconds());

	private WeeklyOfficialPolicy() {
	}

	/** Resultado de evaluar una lectura: elegible, o el motivo por el que no. {@code marginDays} solo con horario. */
	public record Evaluation(UUID measurementId, boolean eligible, RecognitionReason reason, BigDecimal marginDays) {

		static Evaluation eligible(UUID id, BigDecimal margin) {
			return new Evaluation(id, true, null, margin);
		}

		static Evaluation not(UUID id, RecognitionReason reason, BigDecimal margin) {
			return new Evaluation(id, false, reason, margin);
		}

		/** El motivo de revision que corresponde, si el caso debe revisarlo un analista (FR-123). */
		public Optional<WeeklyReviewReason> reviewReason() {
			if (reason == null) {
				return Optional.empty();
			}
			return switch (reason) {
				case NO_REFERENCE_WEEK -> Optional.of(WeeklyReviewReason.NO_REFERENCE_WEEK);
				case INCOHERENT_WEEK, WINDOW_MARGIN -> Optional.of(WeeklyReviewReason.INCOHERENT_WEEK);
				default -> Optional.empty();
			};
		}
	}

	/** Si la lectura es de un informe semanal: de Excel (solo semana) o captura de 7 dias. */
	public static boolean isWeekly(MeasurementFact fact) {
		return fact.temporalPrecision() == TemporalPrecision.REFERENCE_WEEK
				|| fact.temporalPrecision() == TemporalPrecision.KNOWN_RANGE && fact.periodType() == PeriodType.ROLLING_7D;
	}

	/**
	 * La via de la lectura: la captura con horario viene de «Ultimos 7 dias»; la que solo trae semana, del informe.
	 */
	public static WeeklyRoute routeOf(MeasurementFact fact) {
		return fact.temporalPrecision() == TemporalPrecision.KNOWN_RANGE ? WeeklyRoute.CAPTURE
				: WeeklyRoute.REPORT_FILE;
	}

	/**
	 * Evalua una lectura contra FR-120.1 a .4 y .6. {@code semana} es la semana efectiva: la de la lectura o la que le
	 * asigno una decision. La unicidad (.5) se decide despues, entre las lecturas elegibles del par.
	 */
	public static Evaluation evaluate(MeasurementFact fact, LocalDate week, Set<UUID> scope, LocalDate today,
			ZoneId zone) {
		UUID id = fact.measurementId();
		if (!scope.contains(fact.connectorId())) {
			return Evaluation.not(id, RecognitionReason.OUT_OF_SCOPE, null);
		}
		if (!isWeekly(fact) || fact.readingClass() != ReadingClass.MEASURED) {
			return Evaluation.not(id, RecognitionReason.NOT_WEEKLY, null);
		}
		if (fact.excluded()) {
			return Evaluation.not(id, RecognitionReason.EXCLUDED, null);
		}
		if (!fact.validated()) {
			return Evaluation.not(id, RecognitionReason.NOT_VALIDATED, null);
		}
		// Las observaciones de una correccion pendiente no cuentan: la version vigente es la validada.
		if (fact.latestObserved() && !fact.latestPending()) {
			return Evaluation.not(id, RecognitionReason.HAS_OBSERVATIONS, null);
		}
		if (week == null) {
			return Evaluation.not(id, RecognitionReason.NO_REFERENCE_WEEK, null);
		}
		if (week.getDayOfWeek() != DayOfWeek.MONDAY) {
			return Evaluation.not(id, RecognitionReason.INCOHERENT_WEEK, null);
		}
		// Una semana esta cerrada cuando su domingo ya termino: el lunes siguiente es hoy o paso.
		if (week.plusWeeks(1).isAfter(today)) {
			return Evaluation.not(id, RecognitionReason.WEEK_NOT_CLOSED, null);
		}
		BigDecimal margin = null;
		if (fact.temporalPrecision() == TemporalPrecision.KNOWN_RANGE && fact.periodEnd() != null) {
			Instant weekEnd = week.plusWeeks(1).atStartOfDay(zone).toInstant();
			margin = BigDecimal.valueOf(Duration.between(weekEnd, fact.periodEnd()).toSeconds())
					.divide(SECONDS_PER_DAY, 2, RoundingMode.HALF_UP);
			boolean before = fact.periodEnd().isBefore(weekEnd);
			boolean after = fact.periodEnd().isAfter(weekEnd.plus(Duration.ofDays(MARGIN_DAYS)));
			if (before || after) {
				return Evaluation.not(id, RecognitionReason.WINDOW_MARGIN, margin);
			}
		}
		return Evaluation.eligible(id, margin);
	}

	/**
	 * Como {@link #evaluate(MeasurementFact, LocalDate, Set, LocalDate, ZoneId)}, pero una lectura fuera del margen de
	 * FR-120.6 cuenta cuando un analista la acepto con una decision {@code CHOOSE} vigente (el responsable decidio el
	 * 2026-12-01 que esos casos los decide el analista). Solo cambia el margen: el resto de condiciones siguen igual.
	 */
	public static Evaluation evaluate(MeasurementFact fact, LocalDate week, Set<UUID> scope, LocalDate today,
			ZoneId zone, Collection<WeeklyReviewDecision> decisions) {
		Evaluation base = evaluate(fact, week, scope, today, zone);
		if (base.reason() == RecognitionReason.WINDOW_MARGIN && windowAccepted(fact, week, decisions)) {
			return Evaluation.eligible(fact.measurementId(), base.marginDays());
		}
		return base;
	}

	/** Una decision {@code CHOOSE} de esta lectura, vigente: la lectura sigue en la revision validada que vio el analista. */
	static boolean windowAccepted(MeasurementFact fact, LocalDate week, Collection<WeeklyReviewDecision> decisions) {
		String current = fact.measurementId() + "/" + fact.validatedRevisionId();
		return week != null && decisions.stream()
				.anyMatch(d -> d.action() == DecisionAction.CHOOSE && d.connectorId().equals(fact.connectorId())
						&& week.equals(d.referenceWeek()) && fact.measurementId().equals(d.chosenMeasurementId())
						&& d.candidateSnapshot().stream().anyMatch(c -> key(c).equals(current)));
	}

	/** La semana efectiva de una lectura: la suya o la que le asigno una decision {@code ASSIGN_WEEK}. */
	public static LocalDate effectiveWeek(MeasurementFact fact, Collection<WeeklyReviewDecision> decisions) {
		if (fact.referenceWeek() != null) {
			return fact.referenceWeek();
		}
		return decisions.stream()
				.filter(d -> d.action() == DecisionAction.ASSIGN_WEEK && fact.measurementId().equals(d.chosenMeasurementId()))
				.map(WeeklyReviewDecision::referenceWeek).findFirst().orElse(null);
	}

	/**
	 * Clasifica los pares conector-semana que tienen alguna lectura semanal. Un par ausente es «Sin medicion». Las
	 * lecturas sin semana de referencia no forman par: las lista {@link #withoutReferenceWeek}.
	 *
	 * @param decisions solo las vigentes (una por par)
	 */
	public static List<WeeklyPair> classify(Collection<MeasurementFact> facts, Collection<WeeklyReviewDecision> decisions,
			Set<UUID> scope, LocalDate today, ZoneId zone) {
		Map<Key, List<MeasurementFact>> byPair = new HashMap<>();
		Map<UUID, Evaluation> evaluation = new HashMap<>();
		for (MeasurementFact fact : facts) {
			if (!isWeekly(fact)) {
				continue;
			}
			LocalDate week = effectiveWeek(fact, decisions);
			Evaluation result = evaluate(fact, week, scope, today, zone, decisions);
			evaluation.put(fact.measurementId(), result);
			if (week != null && result.reason() != RecognitionReason.OUT_OF_SCOPE
					&& result.reason() != RecognitionReason.NOT_WEEKLY && week.getDayOfWeek() == DayOfWeek.MONDAY) {
				byPair.computeIfAbsent(new Key(fact.connectorId(), week), key -> new ArrayList<>()).add(fact);
			}
		}
		Map<Key, WeeklyReviewDecision> decisionByPair = new HashMap<>();
		decisions.forEach(d -> decisionByPair.put(new Key(d.connectorId(), d.referenceWeek()), d));

		List<WeeklyPair> pairs = new ArrayList<>();
		byPair.forEach((key, group) -> {
			List<MeasurementFact> eligible = group.stream().filter(f -> evaluation.get(f.measurementId()).eligible())
					.sorted(Comparator.comparing(f -> f.measurementId().toString())).toList();
			boolean incoherent = group.stream().anyMatch(f -> evaluation.get(f.measurementId()).reviewReason()
					.filter(r -> r == WeeklyReviewReason.INCOHERENT_WEEK).isPresent());
			classifyPair(key, eligible, incoherent, decisionByPair.get(key)).ifPresent(pairs::add);
		});
		pairs.sort(Comparator.comparing(WeeklyPair::referenceWeek).thenComparing(p -> p.connectorId().toString()));
		return pairs;
	}

	private static Optional<WeeklyPair> classifyPair(Key key, List<MeasurementFact> eligible, boolean incoherent,
			WeeklyReviewDecision decision) {
		boolean decided = decision != null && matches(decision, eligible);
		if (eligible.isEmpty()) {
			return incoherent ? Optional.of(review(key, WeeklyReviewReason.INCOHERENT_WEEK)) : Optional.empty();
		}
		if (decided && decision.action() == DecisionAction.KEEP_PROVISIONAL) {
			return Optional.empty();
		}
		if (eligible.size() == 1) {
			return Optional.of(official(key, eligible.get(0)));
		}
		if (decided && decision.action() == DecisionAction.CHOOSE) {
			return eligible.stream().filter(f -> f.measurementId().equals(decision.chosenMeasurementId())).findFirst()
					.map(chosen -> official(key, chosen))
					.or(() -> Optional.of(review(key, WeeklyReviewReason.DUPLICATE)));
		}
		return Optional.of(review(key, WeeklyReviewReason.DUPLICATE));
	}

	/**
	 * La decision vale mientras las candidatas actuales, con su revision validada vigente, sean las de su instantanea.
	 * No usa el {@code version} de bloqueo optimista, que sube con cualquier escritura (data-model §2.2).
	 */
	static boolean matches(WeeklyReviewDecision decision, List<MeasurementFact> eligible) {
		Set<String> current = eligible.stream().map(f -> f.measurementId() + "/" + f.validatedRevisionId())
				.collect(Collectors.toSet());
		Set<String> snapshot = decision.candidateSnapshot().stream().map(WeeklyOfficialPolicy::key)
				.collect(Collectors.toSet());
		return current.equals(snapshot);
	}

	private static String key(CandidateSnapshot candidate) {
		return candidate.measurementId() + "/" + candidate.validatedRevisionId();
	}

	private static WeeklyPair official(Key key, MeasurementFact fact) {
		var percent = WeeklyOfficialCalculator.percentOf(fact);
		if (percent.isEmpty()) {
			// Una lectura validada sin porcentaje ni estados no tiene cifra: queda en revision, no se inventa un 0.
			return review(key, WeeklyReviewReason.INCOHERENT_WEEK);
		}
		StateMinutes states = fact.statesReported() ? new StateMinutes(fact.availableSourceMinutes(),
				fact.occupiedSourceMinutes(), fact.faultSourceMinutes(), fact.offlineSourceMinutes())
				: new StateMinutes(null, null, null, null);
		return new WeeklyPair(key.connector(), key.week(), WeeklyStatus.OFFICIAL, null, fact.measurementId(),
				routeOf(fact), percent.get().value(), percent.get().provenance(), states);
	}

	private static WeeklyPair review(Key key, WeeklyReviewReason reason) {
		return new WeeklyPair(key.connector(), key.week(), WeeklyStatus.IN_REVIEW, reason, null, null, null, null, null);
	}

	/**
	 * Lecturas semanales validadas que no tienen semana de referencia ni decision que se la asigne: casos
	 * {@code NO_REFERENCE_WEEK} que un analista debe resolver (FR-123). Se listan por lectura, no por par.
	 */
	public static List<UUID> withoutReferenceWeek(Collection<MeasurementFact> facts,
			Collection<WeeklyReviewDecision> decisions, Set<UUID> scope, LocalDate today, ZoneId zone) {
		Set<UUID> keep = new HashSet<>();
		for (MeasurementFact fact : facts) {
			if (isWeekly(fact) && fact.referenceWeek() == null) {
				Evaluation result = evaluate(fact, effectiveWeek(fact, decisions), scope, today, zone);
				if (result.reason() == RecognitionReason.NO_REFERENCE_WEEK) {
					keep.add(fact.measurementId());
				}
			}
		}
		return keep.stream().sorted(Comparator.comparing(UUID::toString)).toList();
	}

	/**
	 * Un caso que un analista debe decidir (FR-123): un par con lecturas duplicadas o incoherentes, o una lectura
	 * semanal validada sin semana de referencia ({@code week} nula). {@code candidates} son las lecturas en disputa.
	 */
	public record ReviewCase(UUID connectorId, LocalDate week, WeeklyReviewReason reason,
			List<MeasurementFact> candidates) {

		/** Identidad estable del caso: conector y semana, o la lectura si no tiene semana. */
		public String caseId() {
			return week == null ? "measurement:" + candidates.get(0).measurementId() : connectorId + ":" + week;
		}
	}

	/**
	 * Los casos abiertos entre estas lecturas: pares con mas de una lectura elegible y sin decision vigente
	 * ({@code DUPLICATE}), pares cuyas lecturas validas estan fuera del margen ({@code INCOHERENT_WEEK}) y lecturas
	 * validadas sin semana ({@code NO_REFERENCE_WEEK}). Una decision vigente cierra su par.
	 */
	public static List<ReviewCase> reviewCases(Collection<MeasurementFact> facts,
			Collection<WeeklyReviewDecision> decisions, Set<UUID> scope, LocalDate today, ZoneId zone) {
		Map<Key, List<MeasurementFact>> eligible = new HashMap<>();
		Map<Key, List<MeasurementFact>> incoherent = new HashMap<>();
		List<ReviewCase> cases = new ArrayList<>();
		for (MeasurementFact fact : facts) {
			if (!isWeekly(fact)) {
				continue;
			}
			LocalDate week = effectiveWeek(fact, decisions);
			Evaluation result = evaluate(fact, week, scope, today, zone, decisions);
			if (result.eligible()) {
				eligible.computeIfAbsent(new Key(fact.connectorId(), week), key -> new ArrayList<>()).add(fact);
			}
			else if (result.reason() == RecognitionReason.NO_REFERENCE_WEEK) {
				cases.add(new ReviewCase(fact.connectorId(), null, WeeklyReviewReason.NO_REFERENCE_WEEK, List.of(fact)));
			}
			else if (week != null && result.reviewReason().isPresent()) {
				incoherent.computeIfAbsent(new Key(fact.connectorId(), week), key -> new ArrayList<>()).add(fact);
			}
		}
		Map<Key, WeeklyReviewDecision> decisionByPair = new HashMap<>();
		decisions.forEach(d -> decisionByPair.put(new Key(d.connectorId(), d.referenceWeek()), d));
		eligible.forEach((key, group) -> {
			List<MeasurementFact> sorted = group.stream()
					.sorted(Comparator.comparing(f -> f.measurementId().toString())).toList();
			WeeklyReviewDecision decision = decisionByPair.get(key);
			boolean closed = sorted.size() == 1 || decision != null && matches(decision, sorted);
			if (!closed) {
				cases.add(new ReviewCase(key.connector(), key.week(), WeeklyReviewReason.DUPLICATE, sorted));
			}
		});
		incoherent.forEach((key, group) -> {
			if (!eligible.containsKey(key)) {
				List<MeasurementFact> sorted = group.stream()
						.sorted(Comparator.comparing(f -> f.measurementId().toString())).toList();
				WeeklyReviewDecision decision = decisionByPair.get(key);
				if (decision == null || !matches(decision, sorted)) {
					cases.add(new ReviewCase(key.connector(), key.week(), WeeklyReviewReason.INCOHERENT_WEEK, sorted));
				}
			}
		});
		cases.sort(Comparator.comparing((ReviewCase c) -> c.week() == null ? LocalDate.MIN : c.week())
				.thenComparing(ReviewCase::caseId));
		return cases;
	}

	private record Key(UUID connector, LocalDate week) {
	}
}
