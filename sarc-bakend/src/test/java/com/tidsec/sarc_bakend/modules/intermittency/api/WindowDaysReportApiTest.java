package com.tidsec.sarc_bakend.modules.intermittency.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.modules.identity.domain.model.Role;
import com.tidsec.sarc_bakend.support.Feature008Fixtures;

import jakarta.servlet.http.Cookie;

/**
 * Informe PDF y Excel de Ventanas por dia: conjunto completo en el servidor, archivo, perfil de acceso, rechazo sin
 * filas y paridad con la vista (US3).
 */
class WindowDaysReportApiTest extends IntermittencyApiSupport {

	private static final UUID POINT = Feature008Fixtures.BLOCKED;
	private static final String RANGE = "from=2026-10-01&to=2026-11-01";

	private byte[] report(Cookie session, String format, String query) throws Exception {
		return get(session, "/windows/daily/report?format=" + format + "&" + query).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();
	}

	private void manyGroups() {
		for (int day = 1; day <= 25; day++) {
			String date = LocalDate.of(2026, 10, day).toString();
			insertWindow(POINT, at(date, "08:00"), at(date, "08:30"), "CONFIRMED");
		}
	}

	private static String pdfText(byte[] pdf) throws Exception {
		StringBuilder all = new StringBuilder();
		try (var reader = new PdfReader(pdf)) {
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				all.append(new PdfTextExtractor(reader).getTextFromPage(page)).append('\n');
			}
		}
		return all.toString().replaceAll("[\\s\\u00a0]+", " ");
	}

	@org.junit.jupiter.api.BeforeEach
	void cleanArchive() {
		jdbc.execute("TRUNCATE report_issued CASCADE");
	}

	private static List<List<String>> excelRows(byte[] xlsx) throws Exception {
		List<List<String>> rows = new ArrayList<>();
		DataFormatter formatter = new DataFormatter();
		try (var book = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
			Sheet sheet = book.getSheet("Ventanas");
			for (int index = 5; index <= sheet.getLastRowNum(); index++) {
				Row row = sheet.getRow(index);
				List<String> cells = new ArrayList<>();
				for (int column = 0; column < row.getLastCellNum(); column++) {
					cells.add(row.getCell(column) == null ? "" : formatter.formatCellValue(row.getCell(column)));
				}
				rows.add(cells);
			}
		}
		return rows;
	}

	@Test
	void issuesAPdfAndAnExcelWithTheHeadersTheNameAndTheArchive() throws Exception {
		insertWindow(POINT, at("08:00"), at("08:30"), "CONFIRMED");

		for (String format : new String[] { "PDF", "XLSX" }) {
			get(analyst(), "/windows/daily/report?format=" + format + "&from=2026-10-15&to=2026-10-16")
					.andExpect(status().isOk()).andExpect(header().exists("X-Report-Id"))
					.andExpect(header().exists("X-Report-Cut-Off"))
					.andExpect(header().string("Content-Disposition",
							org.hamcrest.Matchers.containsString("ventanas-intermitencias-")));
		}
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM report_issued WHERE kind = 'INTERMITTENCY_WINDOWS'", Integer.class))
				.isEqualTo(2);
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM audit_event WHERE action = 'INTERMITTENCY_WINDOWS_REPORT_GENERATED'",
				Integer.class)).isEqualTo(2);
	}

	@Test
	void theReportHasTheWholeSetWhateverThePageTheViewShows() throws Exception {
		manyGroups();

		byte[] excel = report(analyst(), "XLSX", RANGE);
		byte[] again = report(analyst(), "XLSX", RANGE);

		assertThat(excelRows(excel)).hasSize(25);
		assertThat(excelRows(again)).isEqualTo(excelRows(excel));
		assertThat(pdfText(report(analyst(), "PDF", RANGE))).contains("08:00");
	}

	@Test
	void anEditorGetsExactlyTheStatesChosenAndNoneChosenMeansAllTheyMayRead() throws Exception {
		insertWindow(POINT, at("09:00"), at("09:20"), "CONFIRMED");
		insertWindow(POINT, at("13:00"), at("17:30"), "REVIEW");
		insertWindow(POINT, at("19:00"), at("19:05"), "ANNULLED");

		assertThat(excelRows(report(analyst(), "XLSX", "from=2026-10-15&to=2026-10-16&states=CONFIRMED"))
				.get(0).get(4 + 2)).isEqualTo("Confirmada");
		String all = excelRows(report(analyst(), "XLSX", "from=2026-10-15&to=2026-10-16")).get(0).toString();
		assertThat(all).contains("Confirmada", "Por revisar", "Anulada");
		assertThat(jdbc.queryForObject("SELECT content_profile FROM report_issued ORDER BY created_at LIMIT 1",
				String.class)).isEqualTo("OFFICIAL_ONLY");
		assertThat(jdbc.queryForObject("SELECT content_profile FROM report_issued ORDER BY created_at DESC LIMIT 1",
				String.class)).isEqualTo("WITH_OPERATIONS");
	}

	@Test
	void readOnlyRolesGetOnlyConfirmedWindowsEvenByDirectAccess() throws Exception {
		insertWindow(POINT, at("09:00"), at("09:20"), "CONFIRMED");
		insertWindow(POINT, at("13:00"), at("17:30"), "REVIEW");

		for (Role role : new Role[] { Role.GERENTE, Role.SUPERVISOR, Role.ASISTENTE }) {
			String row = excelRows(report(as(role), "XLSX", "from=2026-10-15&to=2026-10-16&states=REVIEW")).toString();
			assertThat(row).contains("Confirmada").doesNotContain("Por revisar");
		}
		assertThat(jdbc.queryForObject("SELECT content_profile FROM report_issued ORDER BY created_at DESC LIMIT 1",
				String.class)).isEqualTo("OFFICIAL_ONLY");
	}

	@Test
	void rejectsWithoutRowsAndArchivesNothing() throws Exception {
		assertProblem(get(analyst(), "/windows/daily/report?format=PDF&from=2026-10-15&to=2026-10-16"), 422,
				"REPORT_NO_DATA");
		assertProblem(get(analyst(), "/windows/daily/report?format=XLSX&from=2026-10-16&to=2026-10-16"), 422,
				"PERIOD_INVALID");
		get(analyst(), "/windows/daily/report?from=2026-10-15&to=2026-10-16").andExpect(status().isBadRequest());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM report_issued", Integer.class)).isZero();
	}

	@Test
	void theHeaderHasTheScopeZoneAndNoDaysEquipmentConcept() throws Exception {
		insertWindow(POINT, at("08:00"), at("08:30"), "CONFIRMED");

		String text = pdfText(report(analyst(), "PDF", "from=2026-10-15&to=2026-10-16"));

		assertThat(text).contains("Ventanas de intermitencia KIA por día").contains("15/10/2026 al 15/10/2026")
				.contains("America/Guayaquil").contains("Todos los puntos KIA").contains("Estados: todos los permitidos")
				.contains("Fecha de corte").contains("QA008 Punto Bloqueado");
		assertThat(text.toLowerCase().replace('í', 'i')).doesNotContain("dias-equipo").doesNotContain("dia-equipo");
	}

	@Test
	void viewAndExcelShowTheSameSlicesAndConfirmedTotals() throws Exception {
		insertWindow(POINT, at("2026-10-15", "23:50"), at("2026-10-16", "00:20"), "CONFIRMED");
		insertWindow(POINT, at("2026-10-16", "08:00"), at("2026-10-16", "08:30"), "CONFIRMED");
		insertWindow(Feature008Fixtures.FREE, at("2026-10-15", "10:00"), at("2026-10-15", "10:10"), "CONFIRMED");
		String query = "from=2026-10-15&to=2026-10-17";

		String view = get(analyst(), "/windows/daily?" + query).andReturn().getResponse().getContentAsString();
		List<List<String>> excel = excelRows(report(analyst(), "XLSX", query));

		int rows = JsonPath.read(view, "$.rows.length()");
		assertThat(excel).hasSize(rows);
		for (int index = 0; index < rows; index++) {
			List<String> cells = excel.get(index);
			assertThat(cells.get(2)).isEqualTo(JsonPath.read(view, "$.rows[" + index + "].name"));
			int slices = JsonPath.read(view, "$.rows[" + index + "].slices.length()");
			for (int slice = 0; slice < slices; slice++) {
				String base = "$.rows[" + index + "].slices[" + slice + "]";
				int column = 4 + slice * 4;
				assertThat(cells.get(column)).isEqualTo(JsonPath.read(view, base + ".startTime"));
				assertThat(cells.get(column + 1)).isEqualTo(JsonPath.read(view, base + ".endTime"));
			}
			int confirmed = JsonPath.read(view, "$.rows[" + index + "].confirmedMinutes");
			assertThat(cells.get(cells.size() - 1)).isEqualTo(String.valueOf(confirmed));
		}
		// Un limite de dia nunca es una hora real: 24:00 y 00:00 llevan su marca.
		assertThat(excel.get(0).toString()).contains("24:00", "Continúa al día siguiente");
		assertThat(excel.get(2).toString()).contains("Viene del día anterior");
	}
}
