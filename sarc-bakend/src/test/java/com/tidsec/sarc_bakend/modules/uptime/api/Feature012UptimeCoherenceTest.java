package com.tidsec.sarc_bakend.modules.uptime.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.jayway.jsonpath.JsonPath;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;
import com.tidsec.sarc_bakend.support.Feature005Fixtures;
import com.tidsec.sarc_bakend.support.WeeklyOfficialFixture;

/**
 * Tablero, PDF y Excel presentan lo mismo para los mismos datos y filtros (FR-135, SC-108, SC-109): cifras, rotulos,
 * metodo, semanas, horas de Enerlink, cobertura y estados.
 */
class Feature012UptimeCoherenceTest extends UptimeReportSupport {

	@Autowired
	Clock clock;

	@Autowired
	OperatingZone zone;

	@BeforeEach
	@AfterEach
	void clean() {
		WeeklyOfficialFixture.clean(jdbc);
	}

	private static String percent(String value) {
		return new BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " %";
	}

	@Test
	void theDashboardTheReportInPdfAndTheReportInExcelAgree() throws Exception {
		LocalDate first = WeeklyOfficialFixture.lastClosedMonday(clock, zone.zone()).minusWeeks(3);
		WeeklyOfficialFixture.report(jdbc, JAC_1, first, "97.68", true);
		WeeklyOfficialFixture.report(jdbc, JAC_2, first, "0", true);
		WeeklyOfficialFixture.percentOnly(jdbc, Feature005Fixtures.connectorId(Feature005Fixtures.JAC_STATION, 3), first,
				"88");
		WeeklyOfficialFixture.capture(jdbc, JAC_1, first.plusWeeks(1), null);
		WeeklyOfficialFixture.report(jdbc, JAC_1, first.plusWeeks(3), "90", true);
		WeeklyOfficialFixture.capture(jdbc, JAC_1, first.plusWeeks(3), "80");
		WeeklyOfficialFixture.enableRecognition(jdbc);
		String equipment = Feature005Fixtures.JAC_STATION.toString();

		String summary = mvc.perform(get("/api/v1/uptime/summary").cookie(manager).param("equipmentId", equipment)
				.param("periodKind", "OFFICIAL")).andReturn().getResponse().getContentAsString();
		String pdf = WeeklyOfficialReportTest.pdfText(mvc.perform(get(REPORT).cookie(manager).param("format", "PDF")
				.param("equipmentId", equipment).param("periodKind", "OFFICIAL")).andReturn().getResponse()
				.getContentAsByteArray());
		List<List<String>> excel = WeeklyOfficialReportTest.sheetRows(mvc.perform(get(REPORT).cookie(manager)
				.param("format", "XLSX").param("equipmentId", equipment).param("periodKind", "OFFICIAL")).andReturn()
				.getResponse().getContentAsByteArray());

		// Metodo, rotulo y cifra del rango.
		assertThat((String) JsonPath.read(summary, "$.weeklyOfficial.label")).isEqualTo("Informe semanal oficial");
		assertThat(pdf).contains("Informe semanal oficial · " + JsonPath.<String>read(summary, "$.weeklyOfficial.methodLabel"));
		String kpi = JsonPath.read(summary, "$.weeklyOfficial.kpi.value");
		assertThat(pdf).contains(percent(kpi));
		List<String> range = excel.stream().filter(r -> "Media de pares del rango".equals(r.get(1))).findFirst().orElseThrow();
		assertThat(new BigDecimal(range.get(4).replace(" %", "").replace(',', '.'))).isEqualByComparingTo(kpi);
		// Cobertura y casos en revision.
		assertThat(pdf).contains(JsonPath.<Integer>read(summary, "$.weeklyOfficial.kpi.coverage") + " %");
		assertThat(pdf).contains("En revisión");
		assertThat(JsonPath.<Integer>read(summary, "$.weeklyOfficial.kpi.inReview")).isEqualTo(1);
		// Semanas: la cifra o el estado de cada una, igual en las tres salidas.
		List<String> weeks = JsonPath.read(summary, "$.weeklyOfficial.weeks[*].status");
		assertThat(weeks).containsExactly("MEASURED", "MEASURED", "NO_MEASUREMENT", "IN_REVIEW");
		assertThat(pdf).contains("Sin medición");
		assertThat(excel.stream().map(r -> r.get(4))).contains("Sin medición", "En revisión");
		// Cada par: procedencia, via, horario real y estados.
		List<Object> connectors = JsonPath.read(summary, "$.weeklyOfficial.connectors");
		assertThat(connectors).hasSize(4);
		for (int i = 0; i < connectors.size(); i++) {
			String base = "$.weeklyOfficial.connectors[" + i + "]";
			String value = JsonPath.read(summary, base + ".value");
			String provenance = JsonPath.read(summary, base + ".provenanceLabel");
			assertThat(pdf).contains(percent(value), provenance);
			boolean found = excel.stream().anyMatch(r -> r.get(5).equals(provenance)
					&& r.get(4).replace(" %", "").replace(',', '.').equals(
							new BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString())
					|| r.get(5).equals(provenance) && r.get(4).equals(value));
			assertThat(found).as("fila de Excel de " + base).isTrue();
		}
		// La captura con horario real muestra sus segundos y la de solo semana lo dice, en las tres salidas.
		assertThat(JsonPath.<List<String>>read(summary, "$.weeklyOfficial.connectors[?(@.route=='CAPTURE')].realStart"))
				.hasSize(1);
		assertThat(pdf).contains("08:00:05", "Horario real no informado");
		assertThat(excel.stream().map(r -> r.get(7))).anyMatch(text -> text.contains("08:00:05"));
		// Lo que Enerlink solo informo como porcentaje no inventa minutos.
		assertThat(JsonPath.<List<Object>>read(summary, "$.weeklyOfficial.connectors[?(!@.states)]")).hasSize(1);
		assertThat(excel.stream().map(r -> r.get(8))).contains("No informado");
	}
}
