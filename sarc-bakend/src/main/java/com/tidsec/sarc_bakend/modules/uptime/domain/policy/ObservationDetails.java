package com.tidsec.sarc_bakend.modules.uptime.domain.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.Observation;

/**
 * Lo que dice cada observacion junto al campo que hay que corregir (Feature 012, FR-146, R15): el campo, lo digitado,
 * lo esperado y el mensaje. Se deriva de la lectura guardada, asi que no cambia lo que ya se registro.
 */
public final class ObservationDetails {

	private static final BigDecimal SIXTY = BigDecimal.valueOf(60);

	private ObservationDetails() {
	}

	/** Valores guardados de la lectura; {@code durationMinutes} es nulo si el periodo no tiene horario. */
	public record Reading(Integer available, Integer occupied, Integer fault, Integer offline, BigDecimal reportedPercent,
			Long durationMinutes) {
	}

	/** {@code field} es nulo cuando la observacion no apunta a un solo campo (la suma de estados, la duracion). */
	public record Detail(Observation code, boolean validatable, String field, String entered, String expected,
			String message) {
	}

	public static List<Detail> describe(List<Observation> observations, Reading reading) {
		List<Detail> details = new ArrayList<>();
		for (Observation code : observations) {
			switch (code) {
				case ZERO_PERCENT_WITH_UPTIME_STATES -> {
					addZero(details, code, "availableMinutes", "Disponible", reading.available());
					addZero(details, code, "occupiedMinutes", "Ocupado", reading.occupied());
				}
				case FULL_OFFLINE_WITH_PERCENT -> details.add(new Detail(code, false, "reportedPercent",
						percent(reading.reportedPercent()), "0",
						"Con toda la semana fuera de línea, el porcentaje debería ser 0 %%; se digitó %s %%"
								.formatted(decimal(reading.reportedPercent()))));
				case PERCENT_MISMATCH -> {
					BigDecimal computed = computed(reading);
					details.add(new Detail(code, true, "reportedPercent", percent(reading.reportedPercent()),
							computed == null ? null : computed.toPlainString(),
							"El porcentaje no coincide con los tiempos: debería ser %s %%; se digitó %s %%".formatted(
									computed == null ? "—" : decimal(computed), decimal(reading.reportedPercent()))));
				}
				case PERCENT_OUT_OF_RANGE -> details.add(new Detail(code, false, "reportedPercent",
						percent(reading.reportedPercent()), null,
						"El porcentaje debe estar entre 0 %% y 100 %%; se digitó %s %%"
								.formatted(decimal(reading.reportedPercent()))));
				case SUM_ABOVE_DURATION, SUM_BELOW_DURATION -> details.add(sum(code, reading));
				case SUM_ZERO -> details.add(new Detail(code, false, null, "0", null,
						"Todos los estados están en 0: ingresa los tiempos del período"));
				case DURATION_INVALID -> details.add(new Detail(code, false, null, null, null,
						"Algún tiempo no es un número entero de minutos o es negativo"));
				case WINDOW_DURATION_MISMATCH -> details.add(new Detail(code, false, null, null, null,
						"La duración del período no corresponde al tipo elegido"));
			}
		}
		return List.copyOf(details);
	}

	private static void addZero(List<Detail> details, Observation code, String field, String label, Integer minutes) {
		if (minutes != null && minutes > 0) {
			details.add(new Detail(code, false, field, minutes.toString(), "0",
					"Con 0 %% informado, %s debería ser 0 h; se digitó %s h".formatted(label, hours(minutes))));
		}
	}

	private static Detail sum(Observation code, Reading reading) {
		Long sum = reading.available() == null || reading.fault() == null || reading.offline() == null ? null
				: (long) reading.available() + (reading.occupied() == null ? 0 : reading.occupied()) + reading.fault()
						+ reading.offline();
		Long duration = reading.durationMinutes();
		return new Detail(code, code.validatable(), null, sum == null ? null : sum.toString(),
				duration == null ? null : duration.toString(),
				"La suma de los estados debería ser %s h (± margen); se digitaron %s h".formatted(
						duration == null ? "—" : hours(duration), sum == null ? "—" : hours(sum)));
	}

	private static BigDecimal computed(Reading reading) {
		if (reading.available() == null || reading.fault() == null || reading.offline() == null
				|| reading.occupied() == null) {
			return null;
		}
		long sum = (long) reading.available() + reading.occupied() + reading.fault() + reading.offline();
		return UptimeFormula.percent(sum, reading.offline());
	}

	private static String percent(BigDecimal value) {
		return value == null ? null : value.stripTrailingZeros().toPlainString();
	}

	private static String decimal(BigDecimal value) {
		return value == null ? "—" : format().format(value);
	}

	private static String hours(long minutes) {
		return format().format(BigDecimal.valueOf(minutes).divide(SIXTY, 2, RoundingMode.HALF_UP));
	}

	/** Coma decimal de es-EC, sin ceros sobrantes: 12, 1,5, 169,02. */
	private static DecimalFormat format() {
		DecimalFormat format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.of("es", "EC")));
		format.setRoundingMode(RoundingMode.HALF_UP);
		return format;
	}
}
