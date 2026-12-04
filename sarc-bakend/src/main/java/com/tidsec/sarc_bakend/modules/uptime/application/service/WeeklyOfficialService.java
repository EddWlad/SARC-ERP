package com.tidsec.sarc_bakend.modules.uptime.application.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.uptime.application.command.UptimeFilter;
import com.tidsec.sarc_bakend.modules.uptime.application.port.WeeklyRecognitionGate;
import com.tidsec.sarc_bakend.modules.uptime.application.result.WeeklyOfficialView;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.DecisionAction;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.TrendPointStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyPair;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewDecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.OpeningPeriodPolicy.Kind;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.WeeklyOfficialCalculator;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.WeeklyOfficialPolicy;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.MeasurementRepository.WeekPresence;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyReviewDecisionRepository;
import com.tidsec.sarc_bakend.shared.catalog.MeasurableConnector;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Arma el bloque «Informe semanal oficial» del resumen (feature 012, FR-129 a FR-134): clasifica con
 * {@link WeeklyOfficialPolicy} los pares conector-semana del alcance de 005 y los resume con
 * {@link WeeklyOfficialCalculator}. Mientras no exista una ejecucion de reconocimiento {@code COMPLETED}, no hay bloque y
 * el tablero sigue como en 006.
 */
@Component
class WeeklyOfficialService {

	private final MeasurementRepository measurements;
	private final WeeklyRecognitionGate gate;
	private final WeeklyReviewDecisionRepository reviewDecisions;
	private final OperatingZone zone;
	private final Clock clock;

	WeeklyOfficialService(MeasurementRepository measurements, WeeklyRecognitionGate gate,
			WeeklyReviewDecisionRepository reviewDecisions, OperatingZone zone, Clock clock) {
		this.reviewDecisions = reviewDecisions;
		this.measurements = measurements;
		this.gate = gate;
		this.zone = zone;
		this.clock = clock;
	}

	boolean enabled() {
		return gate.isEnabled();
	}

	/** El bloque para ese filtro y alcance, o vacio si la presentacion oficial aun no esta habilitada. */
	Optional<WeeklyOfficialView> compute(UptimeFilter filter, List<MeasurableConnector> scope) {
		if (!gate.isEnabled()) {
			return Optional.empty();
		}
		LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
		Set<UUID> ids = scope.stream().map(MeasurableConnector::connectorId).collect(Collectors.toSet());
		Map<LocalDate, List<WeeklyPair>> classified = new HashMap<>();
		Map<UUID, MeasurementFact> facts = new HashMap<>();
		List<WeeklyReviewDecision> decisions = reviewDecisions.findCurrent(ids);
		List<LocalDate> weeks = weeks(filter, ids, today, decisions, classified, facts);
		for (LocalDate week : weeks) {
			classify(week, ids, today, decisions, classified, facts);
		}

		List<WeeklyOfficialView.Week> points = new ArrayList<>();
		List<WeeklyPair> all = new ArrayList<>();
		for (LocalDate week : weeks) {
			List<WeeklyPair> pairs = classified.get(week);
			all.addAll(pairs);
			long official = pairs.stream().filter(p -> p.status() == WeeklyStatus.OFFICIAL).count();
			TrendPointStatus status = official > 0 ? TrendPointStatus.MEASURED
					: WeeklyOfficialCalculator.inReview(pairs) > 0 ? TrendPointStatus.IN_REVIEW
							: TrendPointStatus.NO_MEASUREMENT;
			points.add(new WeeklyOfficialView.Week(week, WeeklyOfficialCalculator.mean(pairs), status, (int) official));
		}
		int expected = ids.size() * weeks.size();
		int officialPairs = (int) all.stream().filter(p -> p.status() == WeeklyStatus.OFFICIAL).count();
		var kpi = new WeeklyOfficialView.Kpi(WeeklyOfficialCalculator.mean(all), officialPairs, expected,
				WeeklyOfficialCalculator.coverage(all, expected), WeeklyOfficialCalculator.inReview(all));
		Map<UUID, MeasurableConnector> byId = scope.stream()
				.collect(Collectors.toMap(MeasurableConnector::connectorId, c -> c));
		List<WeeklyOfficialView.ConnectorRow> rows = all.stream().filter(p -> p.status() == WeeklyStatus.OFFICIAL)
				.map(pair -> row(pair, byId.get(pair.connectorId()), facts.get(pair.measurementId())))
				.sorted(Comparator.comparing(WeeklyOfficialView.ConnectorRow::weekStart)
						.thenComparing(WeeklyOfficialView.ConnectorRow::equipmentName)
						.thenComparingInt(WeeklyOfficialView.ConnectorRow::ordinal))
				.toList();
		return Optional.of(new WeeklyOfficialView(weeks.isEmpty() ? null : weeks.get(0),
				weeks.isEmpty() ? null : weeks.get(weeks.size() - 1), kpi, points, rows));
	}

	private WeeklyOfficialView.ConnectorRow row(WeeklyPair pair, MeasurableConnector connector, MeasurementFact fact) {
		boolean windowed = pair.route() == WeeklyRoute.CAPTURE && fact != null;
		return new WeeklyOfficialView.ConnectorRow(pair.measurementId(), pair.connectorId(),
				connector == null ? "" : connector.equipmentName(), connector == null ? 0 : connector.ordinal(),
				connector == null ? null : connector.network().name(), pair.referenceWeek(), pair.percent(),
				pair.provenance(), pair.route(), windowed ? fact.periodStart() : null,
				windowed ? fact.periodEnd() : null, pair.states());
	}

	/**
	 * Las semanas del bloque: la elegida, las del rango, desde el primer informe oficial hasta la ultima semana cerrada
	 * («Semanas oficiales» sin rango), o la semana mas reciente con cifra oficial al abrir (FR-134).
	 */
	private List<LocalDate> weeks(UptimeFilter filter, Set<UUID> ids, LocalDate today,
			List<WeeklyReviewDecision> decisions, Map<LocalDate, List<WeeklyPair>> classified,
			Map<UUID, MeasurementFact> facts) {
		LocalDate lastClosed = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
		if (filter.referenceWeek() != null) {
			return List.of(filter.referenceWeek());
		}
		if (filter.from() != null) {
			List<LocalDate> inRange = new ArrayList<>();
			for (LocalDate week = filter.from().with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
					!week.plusWeeks(1).isAfter(filter.to()); week = week.plusWeeks(1)) {
				inRange.add(week);
			}
			return inRange;
		}
		List<LocalDate> withReadings = measurements.findWeeksWithReadings(ids, zone.zone()).stream()
				.map(WeekPresence::weekStart).filter(week -> !week.isAfter(lastClosed)).sorted().toList();
		if (filter.periodKind() == Kind.OFFICIAL) {
			for (LocalDate week : withReadings) {
				if (hasOfficial(classify(week, ids, today, decisions, classified, facts))) {
					List<LocalDate> range = new ArrayList<>();
					for (LocalDate next = week; !next.isAfter(lastClosed); next = next.plusWeeks(1)) {
						range.add(next);
					}
					return range;
				}
			}
			return List.of();
		}
		for (int i = withReadings.size() - 1; i >= 0; i--) {
			if (hasOfficial(classify(withReadings.get(i), ids, today, decisions, classified, facts))) {
				return List.of(withReadings.get(i));
			}
		}
		return List.of();
	}

	private static boolean hasOfficial(List<WeeklyPair> pairs) {
		return pairs.stream().anyMatch(p -> p.status() == WeeklyStatus.OFFICIAL);
	}

	private List<WeeklyPair> classify(LocalDate week, Set<UUID> ids, LocalDate today,
			List<WeeklyReviewDecision> decisions, Map<LocalDate, List<WeeklyPair>> classified,
			Map<UUID, MeasurementFact> facts) {
		return classified.computeIfAbsent(week, key -> {
			List<MeasurementFact> ofWeek = new java.util.ArrayList<>(measurements.findReferenceFacts(key, ids));
			// Las lecturas sin semana a las que una decision asigno esta semana tambien cuentan en ella.
			List<UUID> assigned = decisions.stream().filter(d -> d.action() == DecisionAction.ASSIGN_WEEK
					&& d.referenceWeek().equals(key) && d.chosenMeasurementId() != null)
					.map(WeeklyReviewDecision::chosenMeasurementId).toList();
			ofWeek.addAll(measurements.findFactsByIds(assigned));
			ofWeek.forEach(fact -> facts.put(fact.measurementId(), fact));
			return WeeklyOfficialPolicy.classify(ofWeek, decisions, ids, today, zone.zone());
		});
	}
}
