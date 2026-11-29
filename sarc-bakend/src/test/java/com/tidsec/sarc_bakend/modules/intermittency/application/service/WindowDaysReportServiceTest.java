package com.tidsec.sarc_bakend.modules.intermittency.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import com.tidsec.sarc_bakend.modules.intermittency.application.port.WindowDaysReportRenderer;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.shared.catalog.KiaPointDirectory;
import com.tidsec.sarc_bakend.shared.catalog.ReportArchive;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.report.ReportFormat;

/** Rechazos del informe de Ventanas antes de generar o archivar: tope de ventanas y conjunto sin filas (FR-028). */
class WindowDaysReportServiceTest {

	private static final Instant CUT_OFF = Instant.parse("2026-11-29T14:23:00Z");
	private static final WindowDayGridService.Query QUERY = new WindowDayGridService.Query(null, null, List.of(),
			List.of());

	private final WindowDayGridService grids = mock(WindowDayGridService.class);
	private final ReportArchive archive = mock(ReportArchive.class);
	private final WindowDaysReportRenderer renderer = mock(WindowDaysReportRenderer.class);

	private WindowDaysReportService service() {
		when(renderer.format()).thenReturn(ReportFormat.PDF);
		when(grids.now()).thenReturn(CUT_OFF);
		return new WindowDaysReportService(grids, mock(KiaPointDirectory.class), List.of(renderer), archive,
				mock(PlatformTransactionManager.class));
	}

	@Test
	void rejectsMoreThanFiftyThousandDistinctWindowsBeforeReadingRenderingOrArchiving() {
		WindowDaysReportService service = service();
		when(grids.countWindows(QUERY, CUT_OFF)).thenReturn(50_001L);

		assertThatThrownBy(() -> service.generateIssued(QUERY, ReportFormat.PDF))
				.isInstanceOfSatisfying(BusinessRuleException.class,
						error -> assertThat(error.code()).isEqualTo("REPORT_TOO_LARGE"));

		verify(grids, never()).read(any(), any());
		verify(renderer, never()).render(any());
		verify(archive, never()).archive(any());
	}

	@Test
	void exactlyFiftyThousandIsAccepted() {
		WindowDaysReportService service = service();
		when(grids.countWindows(QUERY, CUT_OFF)).thenReturn(50_000L);
		when(grids.read(QUERY, CUT_OFF)).thenReturn(emptyGrid());

		// Pasa el tope y solo falla despues, por no tener filas: la comprobacion del tope no es la que rechaza.
		assertThatThrownBy(() -> service.generateIssued(QUERY, ReportFormat.PDF))
				.isInstanceOfSatisfying(BusinessRuleException.class,
						error -> assertThat(error.code()).isEqualTo("REPORT_NO_DATA"));
	}

	@Test
	void rejectsAnEmptySetWithTheMessageAndArchivesNothing() {
		WindowDaysReportService service = service();
		when(grids.countWindows(QUERY, CUT_OFF)).thenReturn(0L);
		when(grids.read(QUERY, CUT_OFF)).thenReturn(emptyGrid());

		assertThatThrownBy(() -> service.generateIssued(QUERY, ReportFormat.PDF))
				.isInstanceOfSatisfying(BusinessRuleException.class, error -> {
					assertThat(error.code()).isEqualTo("REPORT_NO_DATA");
					assertThat(error.getMessage()).isEqualTo("No hay ventanas con estos filtros");
				});

		verify(renderer, never()).render(any());
		verify(archive, never()).archive(any());
	}

	@Test
	void rejectsAFormatWithoutRenderer() {
		WindowDaysReportService service = service();

		assertThatThrownBy(() -> service.generateIssued(QUERY, ReportFormat.XLSX))
				.isInstanceOfSatisfying(BusinessRuleException.class,
						error -> assertThat(error.code()).isEqualTo("REPORT_FORMAT_NOT_SUPPORTED"));
	}

	private static WindowDayGrid emptyGrid() {
		return new WindowDayGrid(List.of(), 0, 0, 0, 0, CUT_OFF, List.of(WindowState.CONFIRMED),
				LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 30));
	}

	@SuppressWarnings("unused")
	private static UUID unused() {
		return UUID.randomUUID();
	}
}
