package com.tidsec.sarc_bakend.modules.uptime.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.Observation;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.ObservationDetails.Detail;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.ObservationDetails.Reading;

/** Cada observacion dice que campo corregir, lo digitado y lo esperado (Feature 012, FR-146). */
class ObservationDetailsTest {

	private static Reading reading(Integer available, Integer occupied, Integer fault, Integer offline, String percent,
			Long duration) {
		return new Reading(available, occupied, fault, offline, percent == null ? null : new BigDecimal(percent),
				duration);
	}

	@Test
	void zeroPercentPointsAtAvailableWithHoursInTheMessage() {
		List<Detail> details = ObservationDetails.describe(List.of(Observation.ZERO_PERCENT_WITH_UPTIME_STATES),
				reading(720, 0, 0, 9360, "0", 10080L));

		assertThat(details).containsExactly(new Detail(Observation.ZERO_PERCENT_WITH_UPTIME_STATES, false,
				"availableMinutes", "720", "0", "Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h"));
	}

	@Test
	void zeroPercentPointsAtEveryStateThatHasTime() {
		List<Detail> details = ObservationDetails.describe(List.of(Observation.ZERO_PERCENT_WITH_UPTIME_STATES),
				reading(90, 30, 0, 9960, "0", 10080L));

		assertThat(details).extracting(Detail::field).containsExactly("availableMinutes", "occupiedMinutes");
		assertThat(details.get(0).message()).isEqualTo("Con 0 % informado, Disponible debería ser 0 h; se digitó 1,5 h");
		assertThat(details.get(1).message()).isEqualTo("Con 0 % informado, Ocupado debería ser 0 h; se digitó 0,5 h");
	}

	@Test
	void fullOfflinePointsAtThePercent() {
		assertThat(ObservationDetails.describe(List.of(Observation.FULL_OFFLINE_WITH_PERCENT),
				reading(0, 0, 0, 10080, "40", 10080L))).containsExactly(new Detail(Observation.FULL_OFFLINE_WITH_PERCENT,
						false, "reportedPercent", "40", "0",
						"Con toda la semana fuera de línea, el porcentaje debería ser 0 %; se digitó 40 %"));
	}

	@Test
	void percentMismatchPointsAtThePercentWithTheCalculatedValue() {
		Detail detail = ObservationDetails.describe(List.of(Observation.PERCENT_MISMATCH),
				reading(10000, 0, 0, 80, "50", 10080L)).getFirst();

		assertThat(detail.field()).isEqualTo("reportedPercent");
		assertThat(detail.entered()).isEqualTo("50");
		assertThat(detail.expected()).isEqualTo("99.21");
		assertThat(detail.validatable()).isTrue();
	}

	@Test
	void sumObservationsCompareTheSumWithTheDuration() {
		Detail detail = ObservationDetails.describe(List.of(Observation.SUM_ABOVE_DURATION),
				reading(10080, 0, 0, 61, null, 10080L)).getFirst();

		assertThat(detail.field()).isNull();
		assertThat(detail.entered()).isEqualTo("10141");
		assertThat(detail.expected()).isEqualTo("10080");
		assertThat(detail.message()).isEqualTo(
				"La suma de los estados debería ser 168 h (± margen); se digitaron 169,02 h");
	}

	@Test
	void observationsWithoutAFieldStillCarryTheirMessage() {
		Detail detail = ObservationDetails.describe(List.of(Observation.DURATION_INVALID),
				reading(null, 0, 0, 0, null, 1440L)).getFirst();

		assertThat(detail.field()).isNull();
		assertThat(detail.message()).isNotBlank();
	}
}
