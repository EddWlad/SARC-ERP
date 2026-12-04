package com.tidsec.sarc_bakend.modules.uptime.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.WeeklyOfficialFixture;

/**
 * Trazado del 0 % (Feature 012, US5, SC-109): el conector C10 recorre captura, validacion, cifra semanal, tendencia,
 * PDF y Excel con 98 %, 0 %, 0 %, sin medicion y 95 %. Tambien el 0 % de solo porcentaje y los errores por campo.
 */
class ZeroPercentTraceTest extends UptimeReportSupport {

	private static final UUID C10 = JAC_1;

	@Autowired
	Clock clock;

	@Autowired
	OperatingZone zone;

	@BeforeEach
	@AfterEach
	void clean() {
		WeeklyOfficialFixture.clean(jdbc);
	}

	private LocalDate first() {
		return WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone()).minusWeeks(4);
	}

	private static String weekly(UUID connector, LocalDate week, String available, String offline, String percent) {
		return """
				{"connectorId":"%s","source":"ENERLINK","captureMode":"WEEKLY_REPORT","referenceWeek":"%s",
				 "exactConfirmed":false,"availableMinutes":%s,"occupiedMinutes":0,"faultMinutes":0,
				 "offlineMinutes":%s,"reportedPercent":%s,"origin":"MANUAL"}
				""".formatted(connector, week, available, offline, percent);
	}

	private static String percentOnly(UUID connector, LocalDate week, String percent) {
		return """
				{"connectorId":"%s","source":"ENERLINK","captureMode":"WEEKLY_REPORT","referenceWeek":"%s",
				 "exactConfirmed":false,"statesReported":false,"reportedPercent":%s,"origin":"MANUAL"}
				""".formatted(connector, week, percent);
	}

	private String register(String body) throws Exception {
		String response = send(analyst, "/measurements", body).andExpect(status().isCreated())
				.andExpect(jsonPath("$.observations").isEmpty()).andExpect(jsonPath("$.validatable").value(true))
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(response, "$.id");
	}

	private void seedTrace() throws Exception {
		LocalDate first = first();
		validate(register(weekly(C10, first, "9878", "202", "98")));
		validate(register(weekly(C10, first.plusWeeks(1), "0", "10080", "0")));
		validate(register(weekly(C10, first.plusWeeks(2), "0", "10080", "0")));
		// Semana 4: nada.
		validate(register(weekly(C10, first.plusWeeks(4), "9576", "504", "95")));
		WeeklyOfficialFixture.enableRecognition(jdbc);
	}

	private byte[] report(String format) throws Exception {
		return mvc.perform(get(REPORT).cookie(manager).param("format", format)
				.param("equipmentId", Feature005Fixtures.JAC_STATION.toString()).param("periodKind", "OFFICIAL")
				.param("from", first().toString()).param("to", first().plusWeeks(5).toString()))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
	}

	@Test
	void twoFullOfflineWeeksAreZeroAndTheMissingWeekIsNoMeasurement() throws Exception {
		seedTrace();

		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_measurement WHERE connector_id = ?", Integer.class,
				C10)).as("dos semanas iguales no chocan: cuatro lecturas propias").isEqualTo(4);
		mvc.perform(get("/api/v1/uptime/summary").cookie(manager)
				.param("equipmentId", Feature005Fixtures.JAC_STATION.toString()).param("periodKind", "OFFICIAL")
				.param("from", first().toString()).param("to", first().plusWeeks(5).toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.weeklyOfficial.weeks.length()").value(5))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[0].value").value("98.00"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[1].value").value("0.00"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[1].status").value("MEASURED"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[2].value").value("0.00"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[3].value").doesNotExist())
				.andExpect(jsonPath("$.weeklyOfficial.weeks[3].status").value("NO_MEASUREMENT"))
				.andExpect(jsonPath("$.weeklyOfficial.weeks[4].value").value("95.00"));
	}

	@Test
	void thePdfAndTheExcelShowZeroAsAFigureAndTheMissingWeekAsText() throws Exception {
		seedTrace();

		assertThat(WeeklyOfficialReportTest.pdfText(report("PDF"))).contains("0,00 %", "Sin medición", "98,00 %",
				"95,00 %");
		boolean zero = false;
		boolean noMeasurement = false;
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(report("XLSX")))) {
			for (Row row : workbook.getSheet("Informe semanal oficial")) {
				Cell uptime = row.getCell(4);
				if (uptime == null) {
					continue;
				}
				if (uptime.getCellType() == CellType.NUMERIC) {
					zero |= uptime.getNumericCellValue() == 0.0;
				}
				else {
					assertThat(uptime.getStringCellValue()).as("nunca vacia").isNotBlank();
					noMeasurement |= "Sin medición".equals(uptime.getStringCellValue());
				}
			}
		}
		assertThat(zero).as("0 % es el numero 0").isTrue();
		assertThat(noMeasurement).as("la semana sin lecturas dice Sin medición").isTrue();
	}

	@Test
	void aPercentOnlyZeroKeepsTheStatesUnreportedAndIsValidatable() throws Exception {
		LocalDate week = first();

		String body = send(analyst, "/measurements", percentOnly(C10, week, "0")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.statesReported").value(false))
				.andExpect(jsonPath("$.uptimeBasis").value("REPORTED_PERCENT"))
				.andExpect(jsonPath("$.availableMinutes").doesNotExist())
				.andExpect(jsonPath("$.offlineMinutes").doesNotExist())
				.andExpect(jsonPath("$.observations").isEmpty()).andExpect(jsonPath("$.validatable").value(true))
				.andReturn().getResponse().getContentAsString();
		validate(JsonPath.read(body, "$.id"));

		assertThat(jdbc.queryForObject("""
				SELECT states_reported FROM upt_measurement_revision r JOIN upt_measurement m ON m.id = r.measurement_id
				WHERE m.connector_id = ?""", Boolean.class, C10)).isFalse();
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM upt_measurement_revision WHERE offline_minutes IS NOT NULL
				   OR available_minutes IS NOT NULL""", Integer.class)).as("ningún minuto completado").isZero();
	}

	@Test
	void aPercentOnlyReadingNeedsThePercentNoStatesAndNoSchedule() throws Exception {
		LocalDate week = first();
		String withState = percentOnly(C10, week, "0").replace("\"statesReported\":false,",
				"\"statesReported\":false,\"offlineMinutes\":10080,");
		String withoutPercent = percentOnly(C10, week, "null");
		String withSchedule = percentOnly(C10, week, "0").replace("\"statesReported\":false,",
				"\"statesReported\":false,\"periodStart\":\"%sT08:00:00-05:00\",\"periodEnd\":\"%sT08:00:00-05:00\","
						.formatted(week.plusDays(7), week.plusDays(14)));

		for (String body : List.of(withState, withoutPercent, withSchedule)) {
			send(analyst, "/measurements", body).andExpect(status().is4xxClientError())
					.andExpect(jsonPath("$.code").value("UPTIME_STATES_NOT_REPORTED_INVALID"));
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM upt_measurement", Integer.class)).isZero();
	}

	@Test
	void zeroPercentWithAvailableTimeComesBackWithTheFieldTheEnteredAndTheExpectedValue() throws Exception {
		send(analyst, "/measurements", weekly(C10, first(), "720", "9360", "0")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.validatable").value(false))
				.andExpect(jsonPath("$.observations[0]").value("ZERO_PERCENT_WITH_UPTIME_STATES"))
				.andExpect(jsonPath("$.observationDetails[0].code").value("ZERO_PERCENT_WITH_UPTIME_STATES"))
				.andExpect(jsonPath("$.observationDetails[0].field").value("availableMinutes"))
				.andExpect(jsonPath("$.observationDetails[0].entered").value("720"))
				.andExpect(jsonPath("$.observationDetails[0].expected").value("0"))
				.andExpect(jsonPath("$.observationDetails[0].message")
						.value("Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h"));
	}

	@Test
	void aFullOfflineWeekWithAPercentPointsAtThePercent() throws Exception {
		send(analyst, "/measurements", weekly(C10, first(), "0", "10080", "40")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.validatable").value(false))
				.andExpect(jsonPath("$.observationDetails[0].code").value("FULL_OFFLINE_WITH_PERCENT"))
				.andExpect(jsonPath("$.observationDetails[0].field").value("reportedPercent"))
				.andExpect(jsonPath("$.observationDetails[0].expected").value("0"));
	}
}
