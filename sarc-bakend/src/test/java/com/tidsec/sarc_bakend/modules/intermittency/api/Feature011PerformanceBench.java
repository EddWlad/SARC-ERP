package com.tidsec.sarc_bakend.modules.intermittency.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import com.tidsec.sarc_bakend.support.Feature008Fixtures;

/**
 * QA opt-in (Feature 011, T084): mide con datos sinteticos sobre base desechable y escribe
 * {@code target/intermittency-performance011.txt}. Verifica los objetivos del plan: la vista de Ventanas con un anio
 * de datos (unas 6.000 ventanas) responde en menos de 1 s y un informe de 50.000 ventanas termina en menos de 30 s sin
 * agotar memoria. Se ejecuta con {@code -Dsarc.qa.perf011=true}.
 */
@EnabledIfSystemProperty(named = "sarc.qa.perf011", matches = "true")
class Feature011PerformanceBench extends IntermittencyApiSupport {

	private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
	private static final List<UUID> POINTS = List.of(Feature008Fixtures.BLOCKED, Feature008Fixtures.SECOND_BLOCKED,
			Feature008Fixtures.FREE, Feature008Fixtures.FREE_WITHOUT_CODE, Feature008Fixtures.TEST_POINT);
	private static final int ROUNDS = 9;

	private final List<String> report = new ArrayList<>();

	private static long median(List<Long> values) {
		return values.stream().sorted().toList().get(values.size() / 2);
	}

	private long measure(Supplier<Long> action) {
		List<Long> millis = new ArrayList<>();
		for (int round = 0; round < ROUNDS; round++) {
			millis.add(action.get());
		}
		return median(millis);
	}

	private interface ThrowingRunnable {

		void run() throws Exception;
	}

	private static long timed(ThrowingRunnable action) {
		long started = System.nanoTime();
		try {
			action.run();
		}
		catch (Exception failure) {
			throw new IllegalStateException(failure);
		}
		return (System.nanoTime() - started) / 1_000_000;
	}

	/** Ventanas confirmadas de 30 minutos, cuatro por dia y punto, sin solaparse. */
	private void seedWindows(int perPoint) {
		List<Object[]> rows = new ArrayList<>();
		LocalDate first = LocalDate.of(2020, 1, 1);
		for (UUID point : POINTS) {
			for (int index = 0; index < perPoint; index++) {
				Instant start = first.plusDays(index / 4).atTime(6 * (index % 4), 0).atZone(ZONE).toInstant();
				rows.add(new Object[] { UUID.randomUUID(), point, Timestamp.from(start),
						Timestamp.from(start.plusSeconds(1_800)) });
			}
		}
		jdbc.batchUpdate("""
				INSERT INTO itm_window (id, equipment_id, point_label, start_at, end_at, duration_minutes, state,
				    review_reasons, source, current_revision, created_at, updated_at, version)
				VALUES (?, ?, 'QA011 Punto', ?, ?, 30, 'CONFIRMED', '[]'::jsonb, 'MANUAL', 1, now(), now(), 0)
				""", rows);
	}

	@Test
	void measureAgainstThePlanGoals() throws Exception {
		seedWindows(1_200);
		long windows = jdbc.queryForObject("SELECT count(*) FROM itm_window", Long.class);
		report.add("Ventanas sembradas: " + windows);
		assertThat(windows).isEqualTo(6_000);

		String year = "from=2020-01-01&to=2021-01-01";
		long view = measure(() -> timed(
				() -> get(analyst(), "/windows/daily?" + year + "&size=20").andExpect(status().isOk())));
		report.add("Vista Ventanas, pagina de 20 grupos con 6.000 ventanas (mediana de %d): %d ms".formatted(ROUNDS,
				view));
		assertThat(view).as("vista con un anio de datos").isLessThan(1_000);

		// 50.000 ventanas: el tope exacto; el informe debe terminar sin agotar memoria.
		jdbc.execute("TRUNCATE itm_window_revision, itm_window CASCADE");
		seedWindows(10_000);
		windows = jdbc.queryForObject("SELECT count(*) FROM itm_window", Long.class);
		assertThat(windows).isEqualTo(50_000);
		String all = "from=2020-01-01&to=2030-01-01";
		long xlsx = timed(() -> get(analyst(), "/windows/daily/report?format=XLSX&" + all).andExpect(status().isOk()));
		report.add("Informe Excel de 50.000 ventanas: %d ms".formatted(xlsx));
		assertThat(xlsx).as("informe Excel de 50.000 ventanas").isLessThan(30_000);
		long pdf = timed(() -> get(analyst(), "/windows/daily/report?format=PDF&" + all).andExpect(status().isOk()));
		report.add("Informe PDF de 50.000 ventanas: %d ms".formatted(pdf));
		assertThat(pdf).as("informe PDF de 50.000 ventanas").isLessThan(30_000);

		insertWindow(Feature008Fixtures.DISCONNECTED, "2031-01-01T08:00:00-05:00", "2031-01-01T08:30:00-05:00",
				"CONFIRMED");
		get(analyst(), "/windows/daily/report?format=PDF&from=2020-01-01&to=2032-01-01").andExpect(status().isUnprocessableContent());
		report.add("Con 50.001 ventanas el informe se rechaza (REPORT_TOO_LARGE) sin generar nada.");
		assertProblem(get(analyst(), "/windows/daily?from=2020-01-01&to=2032-01-01"), 422, "WINDOWS_RANGE_TOO_LARGE");
		report.add("Con 50.001 ventanas la vista pide acotar el filtro (WINDOWS_RANGE_TOO_LARGE).");

		Files.write(Path.of("target/intermittency-performance011.txt"), report);
	}
}
