package com.tidsec.sarc_bakend.modules.uptime.domain.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Optional;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.MeasurementFact;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.PercentProvenance;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyPair;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyStatus;

/**
 * Cifras del informe semanal oficial de Enerlink (feature 012, data-model §2.6). Todas parten de los pares
 * conector-semana {@code OFFICIAL}: el porcentaje del par es el informado por Enerlink o, si no lo informo, el que
 * resulta de sus cuatro estados; la semana y el rango son la media aritmetica de los pares, no de los promedios de
 * cada semana (100, 90 y 50 dan 80,00, no 72,50). La semana calendario exacta sigue con {@link UptimeCalculator}.
 */
public final class WeeklyOfficialCalculator {

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
	private static final int PAIR_SCALE = 4;
	private static final int PRESENTED_SCALE = 2;

	private WeeklyOfficialCalculator() {
	}

	/** Porcentaje de un par con su procedencia. */
	public record Percent(BigDecimal value, PercentProvenance provenance) {
	}

	/**
	 * El porcentaje de una lectura semanal: el informado, o el que dan sus cuatro estados (el tiempo evaluado es la suma
	 * de los cuatro y solo «fuera de linea» descuenta). Sin ninguno de los dos no hay valor: nunca 0.
	 */
	public static Optional<Percent> percentOf(MeasurementFact fact) {
		if (fact.reportedPercent() != null) {
			return Optional.of(new Percent(fact.reportedPercent().setScale(PAIR_SCALE, RoundingMode.HALF_UP),
					PercentProvenance.REPORTED));
		}
		Long available = fact.availableSourceMinutes();
		Long occupied = fact.occupiedSourceMinutes();
		Long fault = fact.faultSourceMinutes();
		Long offline = fact.offlineSourceMinutes();
		if (available == null || occupied == null || fault == null || offline == null) {
			return Optional.empty();
		}
		long evaluated = available + occupied + fault + offline;
		if (evaluated == 0) {
			return Optional.empty();
		}
		BigDecimal value = BigDecimal.valueOf(evaluated - offline).multiply(HUNDRED).divide(
				BigDecimal.valueOf(evaluated), PAIR_SCALE, RoundingMode.HALF_UP);
		return Optional.of(new Percent(value, PercentProvenance.DERIVED_FROM_STATES));
	}

	/**
	 * Media aritmetica de los pares oficiales dados, a dos decimales {@code HALF_UP} al final; nula sin pares. Un 0 %
	 * participa; los pares sin medicion o en revision no.
	 */
	public static BigDecimal mean(Collection<WeeklyPair> pairs) {
		var official = pairs.stream().filter(pair -> pair.status() == WeeklyStatus.OFFICIAL && pair.percent() != null)
				.toList();
		if (official.isEmpty()) {
			return null;
		}
		BigDecimal sum = official.stream().map(WeeklyPair::percent).reduce(BigDecimal.ZERO, BigDecimal::add);
		return sum.divide(BigDecimal.valueOf(official.size()), PRESENTED_SCALE, RoundingMode.HALF_UP);
	}

	/** Pares oficiales entre los esperados (conectores en alcance por semanas), como entero {@code %}. */
	public static int coverage(Collection<WeeklyPair> pairs, int expected) {
		if (expected <= 0) {
			return 0;
		}
		long official = pairs.stream().filter(pair -> pair.status() == WeeklyStatus.OFFICIAL).count();
		return BigDecimal.valueOf(official).multiply(HUNDRED)
				.divide(BigDecimal.valueOf(expected), 0, RoundingMode.HALF_UP).intValue();
	}

	/** Numero de pares en revision. */
	public static int inReview(Collection<WeeklyPair> pairs) {
		return (int) pairs.stream().filter(pair -> pair.status() == WeeklyStatus.IN_REVIEW).count();
	}
}
