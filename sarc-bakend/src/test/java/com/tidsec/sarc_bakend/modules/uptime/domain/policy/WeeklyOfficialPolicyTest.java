package com.tidsec.sarc_bakend.modules.uptime.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.PeriodType;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.ReadingClass;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.TemporalPrecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.CandidateSnapshot;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.DecisionAction;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.PercentProvenance;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyPair;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewDecision;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyStatus;

/** FR-120 a FR-125: quien es oficial, quien queda en revision y quien nunca entra (SC-106). */
class WeeklyOfficialPolicyTest {

	private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
	/** Un martes: la semana del 16 al 22 de noviembre esta cerrada y la del 30 de noviembre no. */
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
	private static final LocalDate WEEK = LocalDate.of(2026, 11, 16);
	private static final Instant WEEK_END = WEEK.plusWeeks(1).atStartOfDay(ZONE).toInstant();
	private static final UUID CONNECTOR = UUID.randomUUID();
	private static final UUID EQUIPMENT = UUID.randomUUID();
	private static final Set<UUID> SCOPE = Set.of(CONNECTOR);

	/** Una lectura de solo semana, como la del Excel de Enerlink. */
	private static MeasurementFact report(BigDecimal percent, boolean validated) {
		return MeasurementFact.reference(UUID.randomUUID(), CONNECTOR, EQUIPMENT, WEEK, percent, 9800L, 0L, 0L, 280L,
				validated, false);
	}

	/** Una captura de «Ultimos 7 dias» con horario real, que termina {@code daysAfter} dias despues del fin de semana. */
	private static MeasurementFact capture(BigDecimal percent, double daysAfter, LocalDate week) {
		Instant end = WEEK_END.plusSeconds((long) (daysAfter * 86_400));
		return new MeasurementFact(UUID.randomUUID(), CONNECTOR, EQUIPMENT, end.minusSeconds(7 * 86_400L), end,
				PeriodType.ROLLING_7D, ReadingClass.MEASURED, true, false, 10_080L, 280L, 0L, false, false,
				BigDecimal.valueOf(280), TemporalPrecision.KNOWN_RANGE, week, percent, 9800L, 0L, 0L, 280L, null, true,
				0L, UUID.randomUUID());
	}

	private static List<WeeklyPair> classify(List<MeasurementFact> facts) {
		return WeeklyOfficialPolicy.classify(facts, List.of(), SCOPE, TODAY, ZONE);
	}

	private static MeasurementFact with(MeasurementFact f, boolean validated, boolean excluded, boolean observed,
			boolean pending) {
		return new MeasurementFact(f.measurementId(), f.connectorId(), f.equipmentId(), f.periodStart(), f.periodEnd(),
				f.periodType(), f.readingClass(), validated, excluded, f.evaluatedMinutes(), f.offlineMinutes(),
				f.faultMinutes(), pending, observed, f.downMinutes(), f.temporalPrecision(), f.referenceWeek(),
				f.reportedPercent(), f.availableSourceMinutes(), f.occupiedSourceMinutes(), f.faultSourceMinutes(),
				f.offlineSourceMinutes(), f.pendingSection(), f.statesReported(), f.version(), f.validatedRevisionId());
	}

	@Test
	void oneEligibleReadingIsOfficialWithItsPercentAndRoute() {
		MeasurementFact fact = report(new BigDecimal("97.68"), true);

		List<WeeklyPair> pairs = classify(List.of(fact));

		assertThat(pairs).hasSize(1);
		WeeklyPair pair = pairs.get(0);
		assertThat(pair.status()).isEqualTo(WeeklyStatus.OFFICIAL);
		assertThat(pair.measurementId()).isEqualTo(fact.measurementId());
		assertThat(pair.percent()).isEqualByComparingTo("97.68");
		assertThat(pair.provenance()).isEqualTo(PercentProvenance.REPORTED);
		assertThat(pair.route()).isEqualTo(WeeklyRoute.REPORT_FILE);
		assertThat(pair.referenceWeek()).isEqualTo(WEEK);
	}

	@Test
	void aCaptureWithTheWeekAndAWindowInsideTheMarginIsOfficialThroughTheCaptureRoute() {
		for (double days : new double[] { 0, 1, 7 }) {
			List<WeeklyPair> pairs = classify(List.of(capture(new BigDecimal("90"), days, WEEK)));
			assertThat(pairs).as("margen de %s dias".formatted(days)).hasSize(1);
			assertThat(pairs.get(0).status()).isEqualTo(WeeklyStatus.OFFICIAL);
			assertThat(pairs.get(0).route()).isEqualTo(WeeklyRoute.CAPTURE);
		}
	}

	@Test
	void aWindowOutsideTheSevenDayMarginIsIncoherentAndNeverOfficial() {
		for (double days : new double[] { -0.5, 7.5 }) {
			List<WeeklyPair> pairs = classify(List.of(capture(new BigDecimal("90"), days, WEEK)));
			assertThat(pairs).as("margen de %s dias".formatted(days)).hasSize(1);
			assertThat(pairs.get(0).status()).isEqualTo(WeeklyStatus.IN_REVIEW);
			assertThat(pairs.get(0).reviewReason()).isEqualTo(WeeklyReviewReason.INCOHERENT_WEEK);
			assertThat(pairs.get(0).percent()).isNull();
		}
		var evaluation = WeeklyOfficialPolicy.evaluate(capture(new BigDecimal("90"), 8, WEEK), WEEK, SCOPE, TODAY, ZONE);
		assertThat(evaluation.reason()).isEqualTo(RecognitionReason.WINDOW_MARGIN);
		assertThat(evaluation.marginDays()).isEqualByComparingTo("8.00");
	}

	@Test
	void twoEligibleReadingsOfTheSamePairAreAnInReviewDuplicate() {
		List<WeeklyPair> pairs = classify(List.of(report(new BigDecimal("97"), true), capture(new BigDecimal("97"), 1, WEEK)));

		assertThat(pairs).hasSize(1);
		assertThat(pairs.get(0).status()).isEqualTo(WeeklyStatus.IN_REVIEW);
		assertThat(pairs.get(0).reviewReason()).isEqualTo(WeeklyReviewReason.DUPLICATE);
		assertThat(pairs.get(0).percent()).isNull();
	}

	@Test
	void aCaptureWithoutAWeekIsNotAPairButIsListedAsWithoutReferenceWeek() {
		MeasurementFact orphan = capture(new BigDecimal("90"), 1, null);

		assertThat(classify(List.of(orphan))).isEmpty();
		assertThat(WeeklyOfficialPolicy.withoutReferenceWeek(List.of(orphan), List.of(), SCOPE, TODAY, ZONE))
				.containsExactly(orphan.measurementId());
		assertThat(WeeklyOfficialPolicy.evaluate(orphan, null, SCOPE, TODAY, ZONE).reviewReason())
				.contains(WeeklyReviewReason.NO_REFERENCE_WEEK);
	}

	@Test
	void anAssignedWeekMakesTheOrphanEligibleWithoutChangingTheReading() {
		MeasurementFact orphan = capture(new BigDecimal("90"), 1, null);
		WeeklyReviewDecision assign = decision(DecisionAction.ASSIGN_WEEK, orphan.measurementId(), List.of());

		List<WeeklyPair> pairs = WeeklyOfficialPolicy.classify(List.of(orphan), List.of(assign), SCOPE, TODAY, ZONE);

		assertThat(pairs).hasSize(1);
		assertThat(pairs.get(0).status()).isEqualTo(WeeklyStatus.OFFICIAL);
		assertThat(orphan.referenceWeek()).isNull();
		assertThat(WeeklyOfficialPolicy.withoutReferenceWeek(List.of(orphan), List.of(assign), SCOPE, TODAY, ZONE))
				.isEmpty();
	}

	@Test
	void aWeekThatIsNotClosedOrDoesNotStartOnMondayNeverMakesAnOfficialPair() {
		LocalDate current = LocalDate.of(2026, 11, 30);
		MeasurementFact open = MeasurementFact.reference(UUID.randomUUID(), CONNECTOR, EQUIPMENT, current,
				new BigDecimal("90"), null, null, null, null, true, false);
		MeasurementFact tuesday = MeasurementFact.reference(UUID.randomUUID(), CONNECTOR, EQUIPMENT, WEEK.plusDays(1),
				new BigDecimal("90"), null, null, null, null, true, false);

		assertThat(classify(List.of(open))).isEmpty();
		assertThat(WeeklyOfficialPolicy.evaluate(open, current, SCOPE, TODAY, ZONE).reason())
				.isEqualTo(RecognitionReason.WEEK_NOT_CLOSED);
		assertThat(classify(List.of(tuesday))).isEmpty();
		assertThat(WeeklyOfficialPolicy.evaluate(tuesday, tuesday.referenceWeek(), SCOPE, TODAY, ZONE).reviewReason())
				.contains(WeeklyReviewReason.INCOHERENT_WEEK);
	}

	@Test
	void pendingObservedExcludedAndOutOfScopeReadingsAreNeverOfficial() {
		MeasurementFact valid = report(new BigDecimal("97"), true);
		List<MeasurementFact> bad = List.of(with(valid, false, false, false, true), with(valid, true, false, true, false),
				with(valid, true, true, false, false));
		for (MeasurementFact fact : bad) {
			assertThat(classify(List.of(fact))).isEmpty();
		}
		assertThat(WeeklyOfficialPolicy.evaluate(bad.get(0), WEEK, SCOPE, TODAY, ZONE).reason())
				.isEqualTo(RecognitionReason.NOT_VALIDATED);
		assertThat(WeeklyOfficialPolicy.evaluate(bad.get(1), WEEK, SCOPE, TODAY, ZONE).reason())
				.isEqualTo(RecognitionReason.HAS_OBSERVATIONS);
		assertThat(WeeklyOfficialPolicy.evaluate(bad.get(2), WEEK, SCOPE, TODAY, ZONE).reason())
				.isEqualTo(RecognitionReason.EXCLUDED);
		assertThat(WeeklyOfficialPolicy.classify(List.of(valid), List.of(), Set.of(), TODAY, ZONE)).isEmpty();
		assertThat(WeeklyOfficialPolicy.evaluate(valid, WEEK, Set.of(), TODAY, ZONE).reason())
				.isEqualTo(RecognitionReason.OUT_OF_SCOPE);
	}

	@Test
	void aPendingCorrectionOnAValidatedReadingKeepsItOfficial() {
		MeasurementFact corrected = with(report(new BigDecimal("97"), true), true, false, true, true);

		assertThat(classify(List.of(corrected))).extracting(WeeklyPair::status).containsExactly(WeeklyStatus.OFFICIAL);
	}

	@Test
	void the24HourThe30DayAndExactWeekReadingsNeverEnter() {
		Instant start = WEEK_END.minusSeconds(7 * 86_400L);
		for (PeriodType type : new PeriodType[] { PeriodType.ROLLING_24H, PeriodType.ROLLING_30D, PeriodType.EXACT_WEEK }) {
			MeasurementFact fact = new MeasurementFact(UUID.randomUUID(), CONNECTOR, EQUIPMENT, start, WEEK_END, type,
					ReadingClass.MEASURED, true, false, 1000L, 10L, 0L, false, false, BigDecimal.TEN,
					TemporalPrecision.KNOWN_RANGE, WEEK, null, null, null, null, null, null, true, 0L, UUID.randomUUID());
			assertThat(classify(List.of(fact))).as(type.name()).isEmpty();
			assertThat(WeeklyOfficialPolicy.evaluate(fact, WEEK, SCOPE, TODAY, ZONE).reason())
					.isEqualTo(RecognitionReason.NOT_WEEKLY);
		}
	}

	@Test
	void aChooseDecisionResolvesTheDuplicateOnlyWhileTheCandidatesAreTheSnapshot() {
		MeasurementFact a = report(new BigDecimal("97"), true);
		MeasurementFact b = capture(new BigDecimal("97"), 1, WEEK);
		WeeklyReviewDecision choose = decision(DecisionAction.CHOOSE, b.measurementId(), List.of(a, b));

		List<WeeklyPair> resolved = WeeklyOfficialPolicy.classify(List.of(a, b), List.of(choose), SCOPE, TODAY, ZONE);
		assertThat(resolved).hasSize(1);
		assertThat(resolved.get(0).status()).isEqualTo(WeeklyStatus.OFFICIAL);
		assertThat(resolved.get(0).measurementId()).isEqualTo(b.measurementId());

		// Una correccion validada cambia la revision validada de una candidata: la decision deja de valer.
		MeasurementFact aValidatedAgain = new MeasurementFact(a.measurementId(), a.connectorId(), a.equipmentId(),
				a.periodStart(), a.periodEnd(), a.periodType(), a.readingClass(), true, false, a.evaluatedMinutes(),
				a.offlineMinutes(), a.faultMinutes(), false, false, a.downMinutes(), a.temporalPrecision(),
				a.referenceWeek(), a.reportedPercent(), a.availableSourceMinutes(), a.occupiedSourceMinutes(),
				a.faultSourceMinutes(), a.offlineSourceMinutes(), null, true, a.version() + 5, UUID.randomUUID());
		List<WeeklyPair> stale = WeeklyOfficialPolicy.classify(List.of(aValidatedAgain, b), List.of(choose), SCOPE, TODAY,
				ZONE);
		assertThat(stale.get(0).status()).isEqualTo(WeeklyStatus.IN_REVIEW);
		assertThat(stale.get(0).reviewReason()).isEqualTo(WeeklyReviewReason.DUPLICATE);

		// El numero de version de bloqueo optimista no cuenta: solo la revision validada.
		MeasurementFact touched = new MeasurementFact(a.measurementId(), a.connectorId(), a.equipmentId(), a.periodStart(),
				a.periodEnd(), a.periodType(), a.readingClass(), true, false, a.evaluatedMinutes(), a.offlineMinutes(),
				a.faultMinutes(), false, false, a.downMinutes(), a.temporalPrecision(), a.referenceWeek(),
				a.reportedPercent(), a.availableSourceMinutes(), a.occupiedSourceMinutes(), a.faultSourceMinutes(),
				a.offlineSourceMinutes(), null, true, a.version() + 9, a.validatedRevisionId());
		assertThat(WeeklyOfficialPolicy.classify(List.of(touched, b), List.of(choose), SCOPE, TODAY, ZONE).get(0).status())
				.isEqualTo(WeeklyStatus.OFFICIAL);
	}

	@Test
	void keepProvisionalLeavesTheReadingOutWithoutCreatingAReviewCase() {
		MeasurementFact only = report(new BigDecimal("97"), true);
		WeeklyReviewDecision keep = decision(DecisionAction.KEEP_PROVISIONAL, null, List.of(only));

		assertThat(WeeklyOfficialPolicy.classify(List.of(only), List.of(keep), SCOPE, TODAY, ZONE)).isEmpty();
	}

	private static WeeklyReviewDecision decision(DecisionAction action, UUID chosen, List<MeasurementFact> candidates) {
		List<CandidateSnapshot> snapshot = candidates.stream()
				.map(f -> new CandidateSnapshot(f.measurementId(), f.validatedRevisionId(), 1, f.reportedPercent())).toList();
		return new WeeklyReviewDecision(UUID.randomUUID(), CONNECTOR, WEEK, WeeklyReviewReason.DUPLICATE, action, chosen,
				chosen == null ? null : WeeklyRoute.CAPTURE, snapshot, "Justificacion de prueba", UUID.randomUUID(),
				Instant.parse("2026-12-01T12:00:00Z"), UUID.randomUUID());
	}
}
