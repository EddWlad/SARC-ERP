package com.tidsec.sarc_bakend.modules.uptime.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.PercentProvenance;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyPair;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyReviewReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyStatus;

/** FR-129 a FR-133: la media es de pares, no de promedios; el 0 % participa; la semana exacta no se toca. */
class WeeklyOfficialCalculatorTest {

	private static final LocalDate WEEK = LocalDate.of(2026, 11, 16);

	private static WeeklyPair official(String percent, LocalDate week) {
		return new WeeklyPair(UUID.randomUUID(), week, WeeklyStatus.OFFICIAL, null, UUID.randomUUID(),
				WeeklyRoute.REPORT_FILE, new BigDecimal(percent), PercentProvenance.REPORTED, null);
	}

	private static WeeklyPair review(LocalDate week) {
		return new WeeklyPair(UUID.randomUUID(), week, WeeklyStatus.IN_REVIEW, WeeklyReviewReason.DUPLICATE, null, null,
				null, null, null);
	}

	@Test
	void aRangeAveragesAllThePairsNotTheWeeklyAverages() {
		// Semana 1: 100 y 90 (media 95); semana 2: 50. Media de medias: 72,50. Media de pares: 80,00.
		List<WeeklyPair> pairs = List.of(official("100", WEEK), official("90", WEEK), official("50", WEEK.plusWeeks(1)));

		assertThat(WeeklyOfficialCalculator.mean(pairs)).isEqualByComparingTo("80.00");
		assertThat(WeeklyOfficialCalculator.mean(pairs.subList(0, 2))).isEqualByComparingTo("95.00");
	}

	@Test
	void theFinalRoundingIsTwoDecimalsHalfUp() {
		assertThat(WeeklyOfficialCalculator.mean(List.of(official("97.6850", WEEK), official("97.6850", WEEK))))
				.isEqualByComparingTo("97.69");
		assertThat(WeeklyOfficialCalculator.mean(List.of(official("100", WEEK), official("99.9900", WEEK), official("99.9900", WEEK))))
				.isEqualByComparingTo("99.99");
	}

	@Test
	void aZeroPercentParticipatesAndNoMeasurementOrReviewDoNot() {
		List<WeeklyPair> pairs = List.of(official("0", WEEK), official("100", WEEK), review(WEEK));

		assertThat(WeeklyOfficialCalculator.mean(pairs)).isEqualByComparingTo("50.00");
		assertThat(WeeklyOfficialCalculator.mean(List.of(official("0", WEEK)))).isEqualByComparingTo("0.00");
		assertThat(WeeklyOfficialCalculator.mean(List.of(review(WEEK)))).isNull();
		assertThat(WeeklyOfficialCalculator.mean(List.of())).isNull();
	}

	@Test
	void coverageIsOfficialPairsOverExpectedAndInReviewCountsPairs() {
		List<WeeklyPair> pairs = List.of(official("90", WEEK), official("80", WEEK), review(WEEK), review(WEEK));

		assertThat(WeeklyOfficialCalculator.coverage(pairs, 4)).isEqualTo(50);
		assertThat(WeeklyOfficialCalculator.coverage(pairs, 3)).isEqualTo(67);
		assertThat(WeeklyOfficialCalculator.coverage(pairs, 0)).isZero();
		assertThat(WeeklyOfficialCalculator.inReview(pairs)).isEqualTo(2);
	}

	@Test
	void theReportedPercentWinsAndTheFourStatesAreTheFallback() {
		MeasurementFact reported = MeasurementFact.reference(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), WEEK,
				new BigDecimal("97.68"), 9815L, 0L, 0L, 234L, true, false);
		MeasurementFact derived = MeasurementFact.reference(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), WEEK,
				null, 9000L, 500L, 80L, 500L, true, false);

		var fromReport = WeeklyOfficialCalculator.percentOf(reported).orElseThrow();
		assertThat(fromReport.value()).isEqualByComparingTo("97.68");
		assertThat(fromReport.provenance()).isEqualTo(PercentProvenance.REPORTED);

		// Evaluado 10080 minutos, fuera de linea 500: (10080 - 500) / 10080.
		var fromStates = WeeklyOfficialCalculator.percentOf(derived).orElseThrow();
		assertThat(fromStates.value()).isEqualByComparingTo("95.0397");
		assertThat(fromStates.provenance()).isEqualTo(PercentProvenance.DERIVED_FROM_STATES);
	}

	@Test
	void aFullWeekOfflineIsExactlyZeroAndAReadingWithoutPercentOrStatesHasNoValue() {
		MeasurementFact down = MeasurementFact.reference(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), WEEK, null,
				0L, 0L, 0L, 10_080L, true, false);
		MeasurementFact empty = MeasurementFact.reference(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), WEEK,
				null, null, null, null, null, true, false);

		assertThat(WeeklyOfficialCalculator.percentOf(down).orElseThrow().value()).isEqualByComparingTo("0");
		assertThat(WeeklyOfficialCalculator.percentOf(empty)).isEmpty();
	}
}
