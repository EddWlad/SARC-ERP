package com.tidsec.sarc_bakend.shared.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.shared.report.CorporateWorkbook.SheetOptions;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/** Opciones de hoja de la Feature 011: columnas fijas y formatos de celda por columna (FR-025). */
class CorporateWorkbookTest {

	private static final Instant CUT_OFF = Instant.parse("2026-11-29T14:23:00Z");

	private static CorporateBranding branding() {
		return new CorporateBranding(new OperatingZone(ZoneId.of("America/Guayaquil")));
	}

	private static XSSFSheet sheet(byte[] bytes) throws Exception {
		return new XSSFWorkbook(new ByteArrayInputStream(bytes)).getSheet("Datos");
	}

	private static byte[] book(SheetOptions options) {
		return CorporateWorkbook.create(branding(), "Alcance", CUT_OFF)
				.sheet("Datos", "Titulo", List.of("Fecha", "Codigo", "Nombre", "Inicio", "Fin", "Total"),
						List.<List<Object>>of(
								List.of(LocalDate.of(2026, 11, 25), "000123", "Punto Prueba", 23d / 24 + 50d / 1440,
										1d, 0.5d),
								java.util.Arrays.asList(LocalDate.of(2026, 11, 26), "000124", "Otro", 0d, null, 1.5d)),
						options)
				.finish();
	}

	private static SheetOptions window() {
		return new SheetOptions(3, Map.of(0, "dd/mm/yyyy", 3, "[hh]:mm", 4, "[hh]:mm", 5, "[h]:mm"));
	}

	@Test
	void freezesTheHeaderRowAndTheFirstColumnsWhenAsked() throws Exception {
		var pane = sheet(book(window())).getPaneInformation();

		assertThat(pane.getVerticalSplitPosition()).as("columnas fijas").isEqualTo((short) 3);
		assertThat(pane.getHorizontalSplitPosition()).as("filas fijas").isEqualTo((short) 5);
	}

	@Test
	void withoutOptionsOnlyTheRowsAreFrozenAsBefore() throws Exception {
		byte[] plain = CorporateWorkbook.create(branding(), "Alcance", CUT_OFF)
				.sheet("Datos", "Titulo", List.of("A"), List.<List<Object>>of(List.of(1d))).finish();

		var pane = sheet(plain).getPaneInformation();

		assertThat(pane.getVerticalSplitPosition()).isZero();
		assertThat(pane.getHorizontalSplitPosition()).isEqualTo((short) 5);
	}

	@Test
	void writesDatesTimesAndDurationsAsNumbersWithTheirFormats() throws Exception {
		Sheet sheet = sheet(book(window()));
		DataFormatter formatter = new DataFormatter();
		Row first = sheet.getRow(5);
		Row second = sheet.getRow(6);

		assertThat(first.getCell(0).getNumericCellValue()).isGreaterThan(40000);
		assertThat(formatter.formatCellValue(first.getCell(0))).isEqualTo("25/11/2026");
		assertThat(first.getCell(1).getStringCellValue()).as("el codigo sigue siendo texto").isEqualTo("000123");
		assertThat(formatter.formatCellValue(first.getCell(3))).isEqualTo("23:50");
		assertThat(formatter.formatCellValue(first.getCell(4))).as("24:00 es 1, no 00:00").isEqualTo("24:00");
		assertThat(formatter.formatCellValue(second.getCell(3))).isEqualTo("00:00");
		assertThat(second.getCell(4)).as("un fin vacio queda sin celda").isNull();
		assertThat(formatter.formatCellValue(second.getCell(5))).as("la duracion acumula mas de 24 h")
				.isEqualTo("36:00");
	}

	@Test
	void theAutoFilterCoversTheHeaderRow() throws Exception {
		assertThat(sheet(book(window())).getCTWorksheet().getAutoFilter().getRef()).startsWith("A5:");
	}
}
