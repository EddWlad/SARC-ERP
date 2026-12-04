package com.tidsec.sarc_bakend.modules.uptime.application.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionEntry;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionFailureReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionOutcome;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionRunStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionTrigger;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyPair;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRecognitionRun;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewDecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.WeeklyOfficialPolicy;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionLedgerRepository;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionRunRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.error.NotFoundException;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Reconocimiento del historico como «Informe semanal oficial» (feature 012, FR-121, FR-122, FR-125, FR-126; research
 * R9). Evalua cada lectura semanal con {@link WeeklyOfficialPolicy} y deja una fila por lectura en el libro: nunca
 * modifica una medicion, y lo prueba con la huella de {@code upt_measurement*} antes y despues. La {@code preview} no
 * escribe nada. La aplicacion es idempotente por {@code Idempotency-Key}, procesa por lotes de {@value #BATCH}
 * lecturas (cada uno en su transaccion, sin bloquear a los analistas), se reanuda con {@code retry} sin duplicar filas
 * y se revierte con {@code revoke}. Solo la opera el Administrador.
 */
@Service
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class WeeklyRecognitionService {

	/** Lecturas por transaccion. */
	static final int BATCH = 500;
	private static final Pattern KEY = Pattern.compile("^[0-9a-fA-F-]{36}$");
	private static final List<String> BUCKETS = List.of("<0", "0-1", "1-3", "3-7", "7-10", ">10");
	private static final List<Integer> SENSITIVITY_DAYS = List.of(3, 7, 10);

	private final WeeklyFactsLoader loader;
	private final WeeklyRecognitionRunRepository runs;
	private final WeeklyRecognitionLedgerRepository ledger;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final OperatingZone zone;
	private final Clock clock;
	private final TransactionTemplate transaction;

	WeeklyRecognitionService(WeeklyFactsLoader loader, WeeklyRecognitionRunRepository runs,
			WeeklyRecognitionLedgerRepository ledger, AuditTrail audit, CurrentActor actor, OperatingZone zone,
			Clock clock, PlatformTransactionManager transactionManager) {
		this.loader = loader;
		this.runs = runs;
		this.ledger = ledger;
		this.audit = audit;
		this.actor = actor;
		this.zone = zone;
		this.clock = clock;
		this.transaction = new TransactionTemplate(transactionManager);
	}

	// ----- Resultados -----

	public record Week(LocalDate weekStart, int official, Map<String, Integer> inReview, Map<String, Integer> notApplicable) {
	}

	/** El resumen de FR-126: por semana y motivo, histograma del margen y su sensibilidad. */
	public record Summary(String policyVersion, int evaluatedMeasurements, List<Week> byWeek,
			Map<String, Integer> byReason, Map<String, Integer> marginHistogram, Map<String, Integer> marginSensitivity,
			String measurementsChecksum) {

		Map<String, Object> asMap() {
			Map<String, Object> map = new LinkedHashMap<>();
			map.put("policyVersion", policyVersion);
			map.put("evaluatedMeasurements", evaluatedMeasurements);
			map.put("byReason", byReason);
			map.put("marginHistogram", marginHistogram);
			map.put("marginSensitivity", marginSensitivity);
			List<Map<String, Object>> weeks = new ArrayList<>();
			for (Week week : byWeek) {
				Map<String, Object> item = new LinkedHashMap<>();
				item.put("weekStart", week.weekStart().toString());
				item.put("official", week.official());
				item.put("inReview", week.inReview());
				item.put("notApplicable", week.notApplicable());
				weeks.add(item);
			}
			map.put("byWeek", weeks);
			return map;
		}
	}

	public record RunView(UUID id, RecognitionRunStatus status, RecognitionFailureReason failureReason, int attempt,
			Map<String, Object> summary, String beforeChecksum, String afterChecksum, Instant startedAt,
			Instant finishedAt, long processed, Instant revokedAt, String revokeReason) {
	}

	// ----- Simulacion -----

	/** Solo lectura: el resumen de lo que se reconoceria, sin escribir en el libro ni en las mediciones. */
	public Summary preview(LocalDate fromWeek, LocalDate toWeek) {
		return evaluate(loader.load(), fromWeek, toWeek).summary();
	}

	// ----- Aplicacion -----

	/**
	 * Crea la ejecucion con esa clave y la procesa. La misma clave devuelve la misma ejecucion; otra clave con una
	 * ejecucion no revocada da 409 {@code UPTIME_RECOGNITION_ALREADY_ACTIVE}.
	 */
	public RunView run(String key, LocalDate fromWeek, LocalDate toWeek) {
		if (key == null || !KEY.matcher(key).matches()) {
			throw new BusinessRuleException("UPTIME_RECOGNITION_KEY_INVALID", "Indique una Idempotency-Key UUID válida.");
		}
		Optional<WeeklyRecognitionRun> existing = runs.findByRequestKey(key);
		if (existing.isPresent()) {
			WeeklyRecognitionRun run = existing.get();
			if (!java.util.Objects.equals(run.getScopeFrom(), fromWeek) || !java.util.Objects.equals(run.getScopeTo(), toWeek)) {
				throw new ConflictException("UPTIME_RECOGNITION_KEY_REUSED",
						"Esa clave ya se usó con otro alcance: use una clave nueva.");
			}
			return view(run);
		}
		if (runs.findNonRevoked(WeeklyOfficialPolicy.VERSION).isPresent()) {
			throw new ConflictException("UPTIME_RECOGNITION_ALREADY_ACTIVE",
					"Ya hay una ejecución no revertida: continúela con «Reintentar» o revíertala antes de crear otra.");
		}
		UUID runId;
		try {
			runId = transaction.execute(status -> {
				UUID id = runs.save(WeeklyRecognitionRun.queue(key, actor.id().orElse(null), fromWeek, toWeek)).getId();
				audit.record("UPTIME_RECOGNITION_REQUESTED", "UPTIME_RECOGNITION", id,
						Map.of("policyVersion", WeeklyOfficialPolicy.VERSION));
				return id;
			});
		}
		catch (DataIntegrityViolationException ex) {
			// Otra peticion se adelanto: con la misma clave es la misma ejecucion; con otra, ya hay una activa.
			return runs.findByRequestKey(key).map(this::view).orElseThrow(() -> new ConflictException(
					"UPTIME_RECOGNITION_ALREADY_ACTIVE",
					"Ya hay una ejecución no revertida: continúela con «Reintentar» o revíertala antes de crear otra."));
		}
		transaction.executeWithoutResult(status -> {
			WeeklyRecognitionRun run = runs.findById(runId).orElseThrow();
			run.start(ledger.measurementsChecksum(), clock.instant());
			runs.save(run);
		});
		return process(runId);
	}

	/** Continua una ejecucion interrumpida o fallida por error, con la misma ejecucion: no repite filas del libro. */
	public RunView retry(UUID runId) {
		transaction.executeWithoutResult(status -> {
			WeeklyRecognitionRun run = load(runId);
			run.retry(clock.instant());
			runs.save(run);
			audit.record("UPTIME_RECOGNITION_RETRIED", "UPTIME_RECOGNITION", runId, Map.of());
		});
		return process(runId);
	}

	public RunView revoke(UUID runId, String reason) {
		return transaction.execute(status -> {
			WeeklyRecognitionRun run = load(runId);
			run.revoke(actor.id().orElse(null), reason, clock.instant());
			runs.save(run);
			audit.record("UPTIME_RECOGNITION_REVOKED", "UPTIME_RECOGNITION", runId, Map.of("reason", reason.strip()));
			return view(run);
		});
	}

	/** La ejecucion que gobierna el panel: la no revocada o, si no hay, la ultima revocada. */
	public Optional<RunView> current() {
		return runs.findNonRevoked(WeeklyOfficialPolicy.VERSION).or(() -> runs.findLastRevoked(WeeklyOfficialPolicy.VERSION))
				.map(this::view);
	}

	public RunView get(UUID runId) {
		return view(load(runId));
	}

	private WeeklyRecognitionRun load(UUID runId) {
		return runs.findById(runId).orElseThrow(() -> new NotFoundException("UPTIME_RECOGNITION_NOT_FOUND",
				"La ejecución del reconocimiento no existe."));
	}

	/** Escribe el libro por lotes y compara las huellas; un error deja la ejecucion en {@code FAILED (ERROR)}. */
	private RunView process(UUID runId) {
		try {
			WeeklyRecognitionRun run = load(runId);
			Evaluation evaluation = evaluate(loader.load(), run.getScopeFrom(), run.getScopeTo());
			List<RecognitionEntry> entries = evaluation.entries(runId, actor.id().orElse(null), clock.instant());
			for (int from = 0; from < entries.size(); from += BATCH) {
				List<RecognitionEntry> batch = entries.subList(from, Math.min(from + BATCH, entries.size()));
				transaction.executeWithoutResult(status -> batch.forEach(ledger::appendIfAbsent));
			}
			Map<String, Object> summary = evaluation.summary().asMap();
			RunView finished = transaction.execute(status -> {
				WeeklyRecognitionRun current = load(runId);
				current.complete(ledger.measurementsChecksum(), summary, clock.instant());
				runs.save(current);
				audit.record(current.getStatus() == RecognitionRunStatus.COMPLETED ? "UPTIME_RECOGNITION_COMPLETED"
						: "UPTIME_RECOGNITION_FAILED", "UPTIME_RECOGNITION", runId,
						Map.of("status", current.getStatus().name()));
				return view(current);
			});
			if (finished.status() == RecognitionRunStatus.FAILED) {
				throw new ConflictException("UPTIME_RECOGNITION_CHECKSUM_CHANGED",
						"Las mediciones cambiaron durante la ejecución: revierta esta ejecución y aplique de nuevo fuera del horario de captura.");
			}
			return finished;
		}
		catch (ConflictException | BusinessRuleException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			transaction.executeWithoutResult(status -> {
				WeeklyRecognitionRun run = load(runId);
				if (run.getStatus() == RecognitionRunStatus.RUNNING) {
					run.fail(RecognitionFailureReason.ERROR, null, clock.instant());
					runs.save(run);
					audit.record("UPTIME_RECOGNITION_FAILED", "UPTIME_RECOGNITION", runId, Map.of("status", "ERROR"));
				}
			});
			throw ex;
		}
	}

	private RunView view(WeeklyRecognitionRun run) {
		return new RunView(run.getId(), run.getStatus(), run.getFailureReason(), run.getAttempt(), run.getSummary(),
				run.getBeforeChecksum(), run.getAfterChecksum(), run.getStartedAt(), run.getFinishedAt(),
				ledger.countByRun(run.getId()), run.getRevokedAt(), run.getRevokeReason());
	}

	// ----- Evaluacion -----

	private record Row(MeasurementFact fact, LocalDate week, RecognitionOutcome outcome, RecognitionReason reason,
			BigDecimal margin) {
	}

	private record Evaluation(List<Row> rows, Summary summary, Map<UUID, Integer> revisions) {

		List<RecognitionEntry> entries(UUID runId, UUID by, Instant at) {
			return rows.stream().map(r -> new RecognitionEntry(runId, r.fact().measurementId(), r.fact().version(),
					revisions.getOrDefault(r.fact().measurementId(), 1),
					r.fact().connectorId(), r.week(), WeeklyOfficialPolicy.VERSION, r.outcome(), r.reason(), r.margin(),
					RecognitionTrigger.HISTORICAL_RUN, at, by)).toList();
		}
	}

	private Evaluation evaluate(WeeklyFactsLoader.Weekly weekly, LocalDate fromWeek, LocalDate toWeek) {
		List<WeeklyReviewDecision> decisions = weekly.decisions();
		Map<UUID, WeeklyPair> officialBy = new HashMap<>();
		Map<String, WeeklyPair> pairs = new HashMap<>();
		WeeklyOfficialPolicy.classify(weekly.facts(), decisions, weekly.ids(), weekly.today(), zone.zone())
				.forEach(pair -> {
					pairs.put(pair.connectorId() + ":" + pair.referenceWeek(), pair);
					if (pair.status() == WeeklyStatus.OFFICIAL) {
						officialBy.put(pair.measurementId(), pair);
					}
				});
		List<Row> rows = new ArrayList<>();
		for (MeasurementFact fact : weekly.facts()) {
			if (!WeeklyOfficialPolicy.isWeekly(fact)) {
				continue;
			}
			LocalDate week = WeeklyOfficialPolicy.effectiveWeek(fact, decisions);
			if (week != null && (fromWeek != null && week.isBefore(fromWeek) || toWeek != null && week.isAfter(toWeek))) {
				continue;
			}
			var ev = WeeklyOfficialPolicy.evaluate(fact, week, weekly.ids(), weekly.today(), zone.zone(), decisions);
			RecognitionOutcome outcome;
			RecognitionReason reason = ev.reason();
			if (ev.eligible()) {
				WeeklyPair pair = pairs.get(fact.connectorId() + ":" + week);
				if (officialBy.containsKey(fact.measurementId())) {
					outcome = RecognitionOutcome.OFFICIAL;
				}
				else if (pair != null && pair.status() == WeeklyStatus.IN_REVIEW) {
					outcome = RecognitionOutcome.IN_REVIEW;
					reason = RecognitionReason.DUPLICATE;
				}
				else {
					// El par se resolvio a favor de otra lectura, o una decision la dejo como provisional.
					outcome = RecognitionOutcome.NOT_ELIGIBLE;
					reason = RecognitionReason.DUPLICATE;
				}
			}
			else if (ev.reviewReason().isPresent()) {
				outcome = RecognitionOutcome.IN_REVIEW;
			}
			else {
				outcome = RecognitionOutcome.NOT_ELIGIBLE;
			}
			rows.add(new Row(fact, week, outcome, reason, ev.marginDays()));
		}
		Map<UUID, Integer> revisions = ledger.currentRevisions(rows.stream().map(r -> r.fact().measurementId()).toList());
		List<Row> sorted = rows.stream().sorted(java.util.Comparator.comparing((Row r) -> r.fact().measurementId().toString())).toList();
		return new Evaluation(sorted, summarize(sorted), revisions);
	}

	private Summary summarize(List<Row> rows) {
		Map<String, Integer> byReason = new TreeMap<>();
		TreeMap<LocalDate, int[]> official = new TreeMap<>();
		TreeMap<LocalDate, Map<String, Integer>> inReview = new TreeMap<>();
		TreeMap<LocalDate, Map<String, Integer>> notApplicable = new TreeMap<>();
		Map<String, Integer> histogram = new LinkedHashMap<>();
		BUCKETS.forEach(b -> histogram.put(b, 0));
		Map<String, Integer> sensitivity = new LinkedHashMap<>();
		SENSITIVITY_DAYS.forEach(d -> sensitivity.put(String.valueOf(d), 0));
		for (Row row : rows) {
			String label = row.outcome() == RecognitionOutcome.OFFICIAL ? "OFFICIAL" : row.reason().name();
			byReason.merge(label, 1, Integer::sum);
			if (row.week() != null) {
				official.computeIfAbsent(row.week(), w -> new int[1]);
				if (row.outcome() == RecognitionOutcome.OFFICIAL) {
					official.get(row.week())[0]++;
				}
				else if (row.outcome() == RecognitionOutcome.IN_REVIEW) {
					inReview.computeIfAbsent(row.week(), w -> new TreeMap<>()).merge(row.reason().name(), 1, Integer::sum);
				}
				else {
					notApplicable.computeIfAbsent(row.week(), w -> new TreeMap<>()).merge(row.reason().name(), 1, Integer::sum);
				}
			}
			BigDecimal margin = row.margin();
			if (margin != null) {
				histogram.merge(bucket(margin), 1, Integer::sum);
			}
			// Con cada margen, las lecturas que serian elegibles: las que hoy lo son o fallan solo por el margen.
			boolean passesRest = row.outcome() != RecognitionOutcome.NOT_ELIGIBLE || row.reason() == RecognitionReason.WINDOW_MARGIN
					|| row.reason() == RecognitionReason.DUPLICATE;
			if (passesRest && row.reason() != RecognitionReason.NO_REFERENCE_WEEK) {
				for (int days : SENSITIVITY_DAYS) {
					if (margin == null || margin.signum() >= 0 && margin.compareTo(BigDecimal.valueOf(days)) <= 0) {
						sensitivity.merge(String.valueOf(days), 1, Integer::sum);
					}
				}
			}
		}
		List<Week> weeks = new ArrayList<>();
		official.forEach((week, count) -> weeks.add(new Week(week, count[0], inReview.getOrDefault(week, Map.of()),
				notApplicable.getOrDefault(week, Map.of()))));
		return new Summary(WeeklyOfficialPolicy.VERSION, rows.size(), weeks, byReason, histogram, sensitivity,
				ledger.measurementsChecksum());
	}

	private static String bucket(BigDecimal days) {
		if (days.signum() < 0) {
			return "<0";
		}
		if (days.compareTo(BigDecimal.ONE) < 0) {
			return "0-1";
		}
		if (days.compareTo(BigDecimal.valueOf(3)) < 0) {
			return "1-3";
		}
		if (days.compareTo(BigDecimal.valueOf(7)) <= 0) {
			return "3-7";
		}
		return days.compareTo(BigDecimal.TEN) <= 0 ? "7-10" : ">10";
	}
}
