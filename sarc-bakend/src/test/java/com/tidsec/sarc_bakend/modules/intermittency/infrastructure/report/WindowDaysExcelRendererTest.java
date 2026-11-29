package com.tidsec.sarc_bakend.modules.intermittency.infrastructure.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/** Excel de Ventanas por dia: pares ampliables, valores utilizables y encabezados fijos (US4). */
class WindowDaysExcelRendererTest {

	private static XSSFWorkbook book(boolean withNonConfirmed) throws Exception {
		byte[] bytes = new WindowDaysExcelRenderer(WindowDaysReportSamples.branding())
				.render(WindowDaysReportSamples.twelvePairs(withNonConfirmed));
		return new XSSFWorkbook(new ByteArrayInputStream(bytes));
	}

	@Test
	void hasExactlyAsManyPairsAsTheBiggestGroupAndTheColumnsInOrder() throws Exception {
		try (XSSFWorkbook book = book(false)) {
			Row header = book.getSheet("Ventanas").getRow(4);
			DataFormatter formatter = new DataFormatter();

			assertThat(header.getLastCellNum()).isEqualTo((short) (4 + 12 * 4 + 2));
			assertThat(formatter.formatCellValue(header.getCell(0))).isEqualTo("Fecha");
			assertThat(formatter.formatCellValue(header.getCell(2))).isEqualTo("Nombre");
			assertThat(formatter.formatCellValue(header.getCell(3))).isEqualTo("Comentario");
			assertThat(formatter.formatCellValue(header.getCell(4))).isEqualTo("Inicio 1");
			assertThat(formatter.formatCellValue(header.getCell(5))).isEqualTo("Fin 1");
			assertThat(formatter.formatCellValue(header.getCell(6))).isEqualTo("Estado 1");
			assertThat(formatter.formatCellValue(header.getCell(7))).isEqualTo("Límite 1");
			assertThat(formatter.formatCellValue(header.getCell(4 + 11 * 4))).isEqualTo("Inicio 12");
			assertThat(formatter.formatCellValue(header.getCell(4 + 12 * 4)))
					.isEqualTo("Total inactivo confirmado (h:mm)");
			assertThat(formatter.formatCellValue(header.getCell(5 + 12 * 4))).isEqualTo("Minutos confirmados");
		}
	}

	@Test
	void aSetWithFewerPairsHasNoEmptyExtraPairs() throws Exception {
		byte[] bytes = new WindowDaysExcelRenderer(WindowDaysReportSamples.branding())
				.render(WindowDaysReportSamples.onePair());
		try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
			assertThat(book.getSheet("Ventanas").getRow(4).getLastCellNum()).isEqualTo((short) (4 + 4 + 2));
		}
	}

	@Test
	void freezesTheHeaderAndTheThreeIdentificationColumns() throws Exception {
		try (XSSFWorkbook book = book(false)) {
			XSSFSheet sheet = book.getSheet("Ventanas");

			assertThat(sheet.getPaneInformation().getVerticalSplitPosition()).isEqualTo((short) 3);
			assertThat(sheet.getPaneInformation().getHorizontalSplitPosition()).isEqualTo((short) 5);
			assertThat(sheet.getCTWorksheet().getAutoFilter().getRef()).startsWith("A5:");
		}
	}

	@Test
	void datesTimesAndDurationsAreNumbersAndMidnightBoundariesAreDistinct() throws Exception {
		try (XSSFWorkbook book = book(false)) {
			XSSFSheet sheet = book.getSheet("Ventanas");
			DataFormatter formatter = new DataFormatter();
			// Dia 25 por nombre: Punto Prueba Cuatro (23:50 a 24:00), Punto Prueba Tres; luego Cuatro el 26.
			Row midnight25 = sheet.getRow(5);
			Row first = sheet.getRow(6);
			Row midnight26 = sheet.getRow(7);

			assertThat(first.getCell(0).getCellType()).isEqualTo(CellType.NUMERIC);
			assertThat(formatter.formatCellValue(first.getCell(0))).isEqualTo("25/11/2026");
			assertThat(first.getCell(1).getCellType()).as("el codigo sigue siendo texto").isEqualTo(CellType.STRING);
			assertThat(first.getCell(4).getCellType()).isEqualTo(CellType.NUMERIC);
			assertThat(formatter.formatCellValue(first.getCell(4))).isEqualTo("05:00");
			// P4 el 25: 23:50 a 24:00 y su marca; P4 el 26: 00:00 a 00:20 y su marca.
			assertThat(formatter.formatCellValue(midnight25.getCell(4))).isEqualTo("23:50");
			assertThat(midnight25.getCell(5).getNumericCellValue()).isEqualTo(1.0);
			assertThat(formatter.formatCellValue(midnight25.getCell(5))).isEqualTo("24:00");
			assertThat(formatter.formatCellValue(midnight25.getCell(7))).isEqualTo("Continúa al día siguiente");
			assertThat(midnight26.getCell(4).getNumericCellValue()).isEqualTo(0.0);
			assertThat(formatter.formatCellValue(midnight26.getCell(4))).isEqualTo("00:00");
			assertThat(formatter.formatCellValue(midnight26.getCell(7))).isEqualTo("Viene del día anterior");
			// Total de P3: 12 x 5 min = 60 min = 1:00; los minutos son un entero sumable.
			assertThat(formatter.formatCellValue(first.getCell(4 + 12 * 4))).isEqualTo("1:00");
			assertThat(first.getCell(5 + 12 * 4).getNumericCellValue()).isEqualTo(60.0);
			assertThat(formatter.formatCellValue(first.getCell(3))).as("sin comentario").isEmpty();
			assertThat(formatter.formatCellValue(midnight25.getCell(3))).isEqualTo("Intermitencia");
		}
	}

	@Test
	void anOpenWindowHasAnEmptyEndItsStateAndThePendingCloseWithoutAddingToTheConfirmedTotal() throws Exception {
		try (XSSFWorkbook book = book(true)) {
			XSSFSheet sheet = book.getSheet("Ventanas");
			DataFormatter formatter = new DataFormatter();
			Row open = null;
			for (int index = 5; index <= sheet.getLastRowNum(); index++) {
				if ("29/11/2026".equals(formatter.formatCellValue(sheet.getRow(index).getCell(0)))) {
					open = sheet.getRow(index);
				}
			}

			assertThat(open).isNotNull();
			assertThat(open.getCell(5)).isNull();
			assertThat(formatter.formatCellValue(open.getCell(6))).isEqualTo("Abierta");
			assertThat(formatter.formatCellValue(open.getCell(7)))
					.isEqualTo("Viene del día anterior; Cierre pendiente (provisional 9:23)");
			assertThat(open.getCell(5 + 12 * 4).getNumericCellValue()).isZero();
		}
	}

	@Test
	void theSummarySheetHasTheScopeAndTheSetFiguresAndNeverTheDaysEquipmentConcept() throws Exception {
		try (XSSFWorkbook book = book(true)) {
			StringBuilder all = new StringBuilder();
			DataFormatter formatter = new DataFormatter();
			for (Row row : book.getSheet("Resumen")) {
				row.forEach(cell -> all.append(formatter.formatCellValue(cell)).append(' '));
			}
			for (Row row : book.getSheet("Ventanas")) {
				row.forEach(cell -> all.append(formatter.formatCellValue(cell)).append(' '));
			}

			assertThat(all.toString()).contains("Todos los puntos KIA").contains("Filas (fecha y cargador)")
					.contains("Total inactivo confirmado (minutos)").contains("Abierta (minutos)");
			assertThat(all.toString().toLowerCase().replace('í', 'i')).doesNotContain("dias-equipo")
					.doesNotContain("dia-equipo");
		}
	}
}
