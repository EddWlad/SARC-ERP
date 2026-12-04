package com.tidsec.sarc_bakend.modules.uptime.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;
import com.tidsec.sarc_bakend.support.WeeklyOfficialFixture;

/** PDF y Excel del «Informe semanal oficial» (FR-129 a FR-135, contrato de reportes §2). */
class WeeklyOfficialReportTest extends UptimeReportSupport {

	private static final String SHEET = "Informe semanal oficial";
	private static final String TITLE = "Informe semanal oficial · Porcentaje informado por Enerlink";

	@Autowired
	Clock clock;

	@Autowired
	OperatingZone zone;

	@BeforeEach
	@AfterEach
	void clean() {
		WeeklyOfficialFixture.clean(jdbc);
	}

	private LocalDate lastClosed() {
		return WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone());
	}

	static String pdfText(byte[] pdf) throws IOException {
		try (PdfReader reader = new PdfReader(pdf)) {
			StringBuilder text = new StringBuilder();
			PdfTextExtractor extractor = new PdfTextExtractor(reader);
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				text.append(extractor.getTextFromPage(page)).append('\n');
			}
			return text.toString().replaceAll("[\\s\\u00a0]+", " ");
		}
	}

	/** Las filas de la hoja oficial como texto; los numeros, tal como Excel los muestra. */
	static List<List<String>> sheetRows(byte[] excel) throws IOException {
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(excel))) {
			Sheet sheet = workbook.getSheet(SHEET);
			assertThat(sheet).as("hoja " + SHEET).isNotNull();
			DataFormatter formatter = new DataFormatter();
			List<List<String>> rows = new ArrayList<>();
			for (Row row : sheet) {
				List<String> cells = new ArrayList<>();
				for (int i = 0; i < 13; i++) {
					cells.add(formatter.formatCellValue(row.getCell(i)));
				}
				rows.add(cells);
			}
			return rows;
		}
	}

	private void seed() {
		LocalDate first = lastClosed().minusWeeks(3);
		WeeklyOfficialFixture.report(jdbc, JAC_1, first, "97.68", true);
		WeeklyOfficialFixture.report(jdbc, JAC_2, first, "0", true);
		WeeklyOfficialFixture.percentOnly(jdbc, Feature005Fixtures.connectorId(Feature005Fixtures.JAC_STATION, 3), first,
				"88");
		WeeklyOfficialFixture.capture(jdbc, JAC_1, first.plusWeeks(1), null);
		// La semana siguiente no tiene lecturas; la ultima tiene un duplicado en revision.
		WeeklyOfficialFixture.report(jdbc, JAC_1, lastClosed(), "90", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_1, lastClosed(), "80");
		WeeklyOfficialFixture.enableRecognition(jdbc);
	}

	private byte[] pdf() throws Exception {
		return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(REPORT)
				.cookie(manager).param("format", "PDF").param("equipmentId", Feature005Fixtures.JAC_STATION.toString())
				.param("periodKind", "OFFICIAL")).andReturn().getResponse().getContentAsByteArray();
	}

	private byte[] excel() throws Exception {
		return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(REPORT)
				.cookie(manager).param("format", "XLSX").param("equipmentId", Feature005Fixtures.JAC_STATION.toString())
				.param("periodKind", "OFFICIAL")).andReturn().getResponse().getContentAsByteArray();
	}

	@Test
	void withoutTheRecognitionTheReportsAreTheOnesOf006() throws Exception {
		WeeklyOfficialFixture.report(jdbc, JAC_1, lastClosed().minusWeeks(1), "97.68", true);

		assertThat(pdfText(pdf())).doesNotContain(TITLE);
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(excel()))) {
			assertThat(workbook.getSheet(SHEET)).isNull();
		}
	}

	@Test
	void thePdfHasTheOfficialSectionWithTheTrendTableAndTheDetailPerConnector() throws Exception {
		seed();

		String text = pdfText(pdf());

		assertThat(text).contains(TITLE, "Informe semanal oficial", "Porcentaje informado por Enerlink",
				"Excel semanal", "Captura", "Sin medición", "En revisión", "0,00 %", "97,68 %",
				"Calculado con los cuatro estados entregados por Enerlink", "Horario real");
		// La captura conserva sus segundos y la lectura de solo semana lo dice.
		assertThat(text).contains("08:00:05").contains("Horario real no informado");
		assertThat(text).doesNotContain("Últimos 7 días · Ventana de captura").doesNotContainIgnoringCase("provisional");
	}

	@Test
	void theExcelSheetHasOneRowPerPairAndTheWeekAndRangeAverages() throws Exception {
		seed();

		List<List<String>> rows = sheetRows(excel());

		assertThat(rows.get(3)).as("encabezados").containsExactly("Semana", "Conector", "Equipo", "Red", "Uptime",
				"Procedencia", "Vía", "Horario real", "Disponible (min)", "Ocupado (min)", "Falla (min)",
				"Fuera de línea (min)", "Método");
		List<String> methods = rows.subList(4, rows.size()).stream().map(r -> r.get(12)).toList();
		assertThat(methods).allMatch("Informe semanal oficial"::equals);
		assertThat(rows.stream().map(r -> r.get(1))).contains("Media de pares de la semana", "Media de pares del rango");
		// 97,68 (informado), 0 y 97,02 (calculado con los cuatro estados): el ultimo par esta en revision.
		assertThat(rows.stream().map(r -> r.get(5))).contains("Porcentaje informado por Enerlink",
				"Calculado con los cuatro estados entregados por Enerlink");
		assertThat(rows.stream().map(r -> r.get(6))).contains("Excel semanal", "Captura");
		assertThat(rows.stream().map(r -> r.get(7))).contains("Horario real no informado");
		assertThat(rows.stream().map(r -> r.get(8))).contains("No informado");
	}

	@Test
	void aZeroPercentIsTheNumberZeroAndMissingFiguresAreText() throws Exception {
		seed();
		byte[] excel = excel();

		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(excel))) {
			Sheet sheet = workbook.getSheet(SHEET);
			boolean zero = false;
			boolean noMeasurement = false;
			boolean inReview = false;
			for (Row row : sheet) {
				Cell uptime = row.getCell(4);
				if (uptime == null) {
					continue;
				}
				if (uptime.getCellType() == CellType.NUMERIC) {
					zero |= uptime.getNumericCellValue() == 0.0;
					assertThat(uptime.getCellStyle().getDataFormatString()).isEqualTo("0.00\" %\"");
				}
				else {
					noMeasurement |= "Sin medición".equals(uptime.getStringCellValue());
					inReview |= "En revisión".equals(uptime.getStringCellValue());
				}
			}
			assertThat(zero).as("el 0 % es un numero 0").isTrue();
			assertThat(noMeasurement).as("una semana sin lecturas dice Sin medición").isTrue();
			assertThat(inReview).as("un duplicado dice En revisión").isTrue();
		}
	}

	@Test
	void anIssuedReportKeepsItsFingerprintWhenTheRecognitionIsEnabledLater() throws Exception {
		WeeklyOfficialFixture.report(jdbc, JAC_1, lastClosed().minusWeeks(1), "97.68", true);
		pdf();
		String before = jdbc.queryForObject("SELECT checksum FROM report_issued", String.class);

		WeeklyOfficialFixture.enableRecognition(jdbc);

		assertThat(jdbc.queryForObject("SELECT checksum FROM report_issued", String.class)).isEqualTo(before);
	}
}
