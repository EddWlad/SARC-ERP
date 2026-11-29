package com.tidsec.sarc_bakend.modules.intermittency.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.IntermittencyWindow;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Comment;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Row;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Slice;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowSource;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.WindowDayGridBuilder.PointInfo;

/** Datos sinteticos: puntos y codigos ficticios, reloj fijo del quickstart de la Feature 011. */
class WindowDayGridBuilderTest {

	private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
	private static final Instant CUT_OFF = at("2026-11-29T09:23");
	private static final UUID ACTOR = UUID.randomUUID();
	private static final UUID P1 = UUID.fromString("00000000-0000-4000-8000-000000000001");
	private static final UUID P2 = UUID.fromString("00000000-0000-4000-8000-000000000002");
	private static final UUID P3 = UUID.fromString("00000000-0000-4000-8000-000000000003");
	private static final UUID P4 = UUID.fromString("00000000-0000-4000-8000-000000000004");

	private final WindowDayGridBuilder builder = new WindowDayGridBuilder(new PeriodSlicer(ZONE));

	private static Instant at(String local) {
		return LocalDateTime.parse(local).atZone(ZONE).toInstant();
	}

	private static Instant day(String date) {
		return LocalDate.parse(date).atStartOfDay(ZONE).toInstant();
	}

	private static IntermittencyWindow closed(UUID point, String label, String start, String end, String comment) {
		return IntermittencyWindow.register(point, label, at(start), at(end), comment, WindowSource.MANUAL, null, false,
				CUT_OFF);
	}

	private static IntermittencyWindow open(UUID point, String start) {
		return IntermittencyWindow.register(point, "Punto Prueba", at(start), null, null, WindowSource.MANUAL, null,
				false, CUT_OFF);
	}

	private static IntermittencyWindow test(UUID point, String start, String end) {
		return IntermittencyWindow.register(point, "Punto Prueba", at(start), at(end), null, WindowSource.MANUAL, null,
				true, CUT_OFF);
	}

	private static IntermittencyWindow annulled(UUID point, String start, String end) {
		IntermittencyWindow window = closed(point, "Punto Prueba", start, end, null);
		window.annul("Justificacion sintetica de prueba", ACTOR, CUT_OFF);
		return window;
	}

	private static final Map<UUID, PointInfo> POINTS = Map.of(P1, new PointInfo("910001", "Punto Prueba Uno"), P2,
			new PointInfo("910002", "punto prueba dos"), P3, new PointInfo("910003", "Punto Prueba Tres"), P4,
			new PointInfo(null, "Punto Prueba Cuatro"));

	private WindowDayGrid grid(List<IntermittencyWindow> windows, String from, String to) {
		return builder.build(windows, POINTS, day(from), day(to), CUT_OFF, List.of(WindowState.CONFIRMED));
	}

	@Test
	void oneRowPerDayAndPointWithOnePairPerWindowInChronologicalOrder() {
		WindowDayGrid grid = grid(List.of(closed(P1, "x", "2026-11-25T10:00", "2026-11-25T10:10", null),
				closed(P1, "x", "2026-11-25T08:00", "2026-11-25T08:30", null),
				closed(P1, "x", "2026-11-25T09:00", "2026-11-25T09:05", null)), "2026-11-25", "2026-11-26");

		assertThat(grid.rows()).hasSize(1);
		Row row = grid.rows().get(0);
		assertThat(row.day()).isEqualTo(LocalDate.of(2026, 11, 25));
		assertThat(row.code()).isEqualTo("910001");
		assertThat(row.name()).isEqualTo("Punto Prueba Uno");
		assertThat(row.slices()).extracting(Slice::startMinute).containsExactly(480, 540, 600);
		assertThat(row.confirmedMinutes()).isEqualTo(45);
		assertThat(grid.pairCount()).isEqualTo(3);
		assertThat(grid.windowCount()).isEqualTo(3);
		assertThat(grid.sliceCount()).isEqualTo(3);
	}

	@Test
	void sevenAndTwelveWindowsAreNotCappedAtFive() {
		List<IntermittencyWindow> windows = new java.util.ArrayList<>();
		for (int index = 0; index < 12; index++) {
			String start = String.format("2026-11-25T%02d:00", 5 + index);
			String end = String.format("2026-11-25T%02d:05", 5 + index);
			windows.add(closed(P2, "x", start, end, null));
		}

		WindowDayGrid grid = grid(windows, "2026-11-25", "2026-11-26");

		assertThat(grid.rows()).hasSize(1);
		assertThat(grid.pairCount()).isEqualTo(12);
		assertThat(grid.rows().get(0).slices()).hasSize(12);
		assertThat(grid.confirmedMinutes()).isEqualTo(60);
	}

	@Test
	void aMidnightWindowIsOneWindowWithTwoSlicesInTwoRows() {
		WindowDayGrid grid = grid(List.of(closed(P1, "x", "2026-11-25T23:50", "2026-11-26T00:20", null)), "2026-11-25",
				"2026-11-27");

		assertThat(grid.rows()).extracting(Row::day).containsExactly(LocalDate.of(2026, 11, 25),
				LocalDate.of(2026, 11, 26));
		assertThat(grid.rows()).extracting(Row::confirmedMinutes).containsExactly(10L, 20L);
		assertThat(grid.windowCount()).isEqualTo(1);
		assertThat(grid.sliceCount()).isEqualTo(2);
		assertThat(grid.confirmedMinutes()).isEqualTo(30);
	}

	@Test
	void rowsAreOrderedByDayThenNameWithoutCaseOrAccentsThenCodeWithNullCodesLast() {
		IntermittencyWindow sameNameNoCode = closed(P4, "x", "2026-11-26T08:00", "2026-11-26T08:05", null);
		IntermittencyWindow sameNameCode = closed(UUID.fromString("00000000-0000-4000-8000-000000000005"), "x",
				"2026-11-26T09:00", "2026-11-26T09:05", null);
		Map<UUID, PointInfo> points = Map.of(P4, new PointInfo(null, "Árbol Repetido"),
				UUID.fromString("00000000-0000-4000-8000-000000000005"), new PointInfo("910005", "arbol repetido"), P1,
				new PointInfo("910001", "Zeta"), P2, new PointInfo("910002", "Beta"));

		WindowDayGrid grid = builder.build(
				List.of(sameNameNoCode, sameNameCode, closed(P1, "x", "2026-11-26T07:00", "2026-11-26T07:05", null),
						closed(P2, "x", "2026-11-25T07:00", "2026-11-25T07:05", null)),
				points, day("2026-11-25"), day("2026-11-27"), CUT_OFF, List.of(WindowState.CONFIRMED));

		assertThat(grid.rows()).extracting(Row::name).containsExactly("Beta", "arbol repetido", "Árbol Repetido",
				"Zeta");
		assertThat(grid.rows().get(1).code()).isEqualTo("910005");
		assertThat(grid.rows().get(2).code()).isNull();
	}

	@Test
	void onlyConfirmedSlicesAddToTheConfirmedTotalAndOpenOnesAreProvisional() {
		WindowDayGrid grid = builder.build(
				List.of(closed(P1, "x", "2026-11-25T09:00", "2026-11-25T09:20", null),
						closed(P1, "x", "2026-11-25T13:00", "2026-11-25T17:30", null),
						test(P1, "2026-11-25T18:00", "2026-11-25T18:10"),
						annulled(P1, "2026-11-25T19:00", "2026-11-25T19:05")),
				POINTS, day("2026-11-25"), day("2026-11-26"), CUT_OFF, List.of());

		Row row = grid.rows().get(0);
		assertThat(row.slices()).extracting(Slice::state).containsExactly(WindowState.CONFIRMED, WindowState.REVIEW,
				WindowState.TEST, WindowState.ANNULLED);
		assertThat(row.confirmedMinutes()).isEqualTo(20);
		assertThat(row.slices()).noneMatch(Slice::provisional);
	}

	@Test
	void aRowWithNoConfirmedSliceHasAZeroConfirmedTotal() {
		WindowDayGrid grid = builder.build(List.of(test(P1, "2026-11-26T15:00", "2026-11-26T15:05")), POINTS,
				day("2026-11-26"), day("2026-11-27"), CUT_OFF, List.of());

		assertThat(grid.rows()).hasSize(1);
		assertThat(grid.rows().get(0).confirmedMinutes()).isZero();
		assertThat(grid.confirmedMinutes()).isZero();
	}

	@Test
	void anOpenWindowIsProvisionalWithItsPendingCloseOnTheCutOffDayAndNeverAddsToConfirmed() {
		WindowDayGrid grid = builder.build(List.of(open(P3, "2026-11-28T18:00")), POINTS, day("2026-11-28"),
				day("2026-11-30"), CUT_OFF, List.of());

		assertThat(grid.rows()).hasSize(2);
		Slice last = grid.rows().get(1).slices().get(0);
		assertThat(last.provisional()).isTrue();
		assertThat(last.pendingClose()).isTrue();
		assertThat(last.endMinute()).isNull();
		assertThat(last.minutes()).isEqualTo(563);
		assertThat(grid.confirmedMinutes()).isZero();
	}

	@Test
	void theCommentIsSingleWhenAllWindowsShareItAndPerPairWhenTheyDiffer() {
		Row shared = grid(List.of(closed(P1, "x", "2026-11-25T08:00", "2026-11-25T08:05", "Intermitencia"),
				closed(P1, "x", "2026-11-25T09:00", "2026-11-25T09:05", "Intermitencia")), "2026-11-25", "2026-11-26")
				.rows().get(0);
		Row different = grid(List.of(closed(P1, "x", "2026-11-25T08:00", "2026-11-25T08:05", "Uno"),
				closed(P1, "x", "2026-11-25T09:00", "2026-11-25T09:05", "Dos")), "2026-11-25", "2026-11-26").rows()
				.get(0);

		assertThat(shared.comments()).containsExactly(new Comment(null, "Intermitencia"));
		assertThat(different.comments()).containsExactly(new Comment(1, "Uno"), new Comment(2, "Dos"));
	}

	@Test
	void aWindowWithoutCommentDoesNotMatchOneThatHasItAndContributesNoText() {
		Row row = grid(List.of(closed(P1, "x", "2026-11-25T09:00", "2026-11-25T09:10", "Comentario de prueba"),
				closed(P1, "x", "2026-11-25T10:00", "2026-11-25T10:10", null)), "2026-11-25", "2026-11-26").rows()
				.get(0);

		assertThat(row.comments()).containsExactly(new Comment(1, "Comentario de prueba"));
		assertThat(grid(List.of(closed(P1, "x", "2026-11-25T09:00", "2026-11-25T09:10", null)), "2026-11-25",
				"2026-11-26").rows().get(0).comments()).isEmpty();
	}

	@Test
	void aPointMissingFromTheDirectoryUsesTheLabelOfTheFactAndNoCode() {
		UUID unknown = UUID.randomUUID();

		Row row = builder.build(List.of(closed(unknown, "Etiqueta histórica", "2026-11-25T08:00", "2026-11-25T08:05",
				null)), Map.of(), day("2026-11-25"), day("2026-11-26"), CUT_OFF, List.of()).rows().get(0);

		assertThat(row.name()).isEqualTo("Etiqueta histórica");
		assertThat(row.code()).isNull();
	}

	@Test
	void anUnboundedFromTakesTheDayOfTheFirstRowAndTheGridPagesWholeGroups() {
		List<IntermittencyWindow> windows = new java.util.ArrayList<>();
		for (int index = 0; index < 5; index++) {
			windows.add(closed(P1, "x", "2026-11-" + (20 + index) + "T08:00", "2026-11-" + (20 + index) + "T08:05",
					null));
		}

		WindowDayGrid grid = builder.build(windows, POINTS, Instant.EPOCH, day("2026-11-30"), CUT_OFF,
				List.of(WindowState.CONFIRMED));

		assertThat(grid.from()).isEqualTo(LocalDate.of(2026, 11, 20));
		assertThat(grid.to()).isEqualTo(LocalDate.of(2026, 11, 30));
		assertThat(grid.rows()).hasSize(5);
		assertThat(grid.pageOfRows(0, 2)).hasSize(2);
		assertThat(grid.pageOfRows(2, 2)).hasSize(1);
		assertThat(grid.pageOfRows(3, 2)).isEmpty();
		assertThat(grid.totalPages(2)).isEqualTo(3);
	}
}
