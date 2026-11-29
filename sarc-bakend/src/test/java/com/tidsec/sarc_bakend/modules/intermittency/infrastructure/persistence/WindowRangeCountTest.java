package com.tidsec.sarc_bakend.modules.intermittency.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.modules.intermittency.domain.repository.WindowRepository;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

/** El conteo previo al informe cuenta ventanas distintas, con el mismo predicado que la lectura (FR-028). */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@Import(TestcontainersConfiguration.class)
class WindowRangeCountTest {

	private static final UUID POINT_A = UUID.fromString("00000000-0000-4000-8000-0000000000a1");
	private static final UUID POINT_B = UUID.fromString("00000000-0000-4000-8000-0000000000b2");
	private static final UUID POINT_C = UUID.fromString("00000000-0000-4000-8000-0000000000c3");
	private static final Instant CUT_OFF = Instant.parse("2026-11-29T14:23:00Z");

	@MockitoBean
	FileStorage fileStorage;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	WindowRepository windows;

	@BeforeEach
	void clean() {
		jdbc.execute("TRUNCATE itm_reviewed_day_event, itm_reviewed_day, itm_window_revision, itm_import_row,"
				+ " itm_window, itm_import_batch CASCADE");
	}

	private void insert(UUID point, String start, String end, String state) {
		jdbc.update("""
				INSERT INTO itm_window (id, equipment_id, point_label, start_at, end_at, duration_minutes, state,
				    review_reasons, source, current_revision, created_at, updated_at, version)
				VALUES (?, ?, 'Punto Prueba', ?::timestamptz, ?::timestamptz, ?, ?, '[]', 'MANUAL', 1, now(), now(), 0)
				""", UUID.randomUUID(), point, start, end, end == null ? null : (int) java.time.Duration.between(
						java.time.OffsetDateTime.parse(start), java.time.OffsetDateTime.parse(end)).toMinutes(), state);
	}

	private static Instant day(String date) {
		return Instant.parse(date + "T05:00:00Z");
	}

	@Test
	void aMultiDayWindowCountsOnceAndOpenWindowsRunUpToTheCutOff() {
		insert(POINT_A, "2026-11-25T23:50:00-05:00", "2026-11-26T00:20:00-05:00", "CONFIRMED");
		insert(POINT_C, "2026-11-24T22:00:00-05:00", "2026-11-27T02:00:00-05:00", "CONFIRMED");
		insert(POINT_B, "2026-11-27T18:00:00-05:00", null, "OPEN");

		long count = windows.countInRange(List.of(), day("2026-11-24"), day("2026-11-30"), CUT_OFF, List.of());

		assertThat(count).isEqualTo(3);
	}

	@Test
	void filtersByRangeEndExclusivePointsAndStates() {
		insert(POINT_A, "2026-11-25T23:50:00-05:00", "2026-11-26T00:20:00-05:00", "CONFIRMED");
		insert(POINT_B, "2026-11-26T08:00:00-05:00", "2026-11-26T08:30:00-05:00", "REVIEW");
		insert(POINT_B, "2026-11-27T00:00:00-05:00", "2026-11-27T00:30:00-05:00", "CONFIRMED");

		assertThat(windows.countInRange(List.of(), day("2026-11-26"), day("2026-11-27"), CUT_OFF, List.of()))
				.isEqualTo(2);
		assertThat(windows.countInRange(List.of(POINT_A), day("2026-11-25"), day("2026-11-26"), CUT_OFF, List.of()))
				.isEqualTo(1);
		assertThat(windows.countInRange(List.of(), day("2026-11-25"), day("2026-11-28"), CUT_OFF,
				List.of(WindowState.CONFIRMED))).isEqualTo(2);
	}

	@Test
	void matchesTheSizeOfTheReadForTheSameFilters() {
		insert(POINT_A, "2026-11-25T23:50:00-05:00", "2026-11-26T00:20:00-05:00", "CONFIRMED");
		insert(POINT_B, "2026-11-27T18:00:00-05:00", null, "OPEN");
		insert(POINT_B, "2026-11-20T08:00:00-05:00", "2026-11-20T08:30:00-05:00", "CONFIRMED");

		Instant from = day("2026-11-25");
		Instant to = day("2026-11-30");

		assertThat(windows.countInRange(List.of(), from, to, CUT_OFF, List.of()))
				.isEqualTo(windows.findInRange(List.of(), from, to, CUT_OFF, List.of()).size());
	}
}
