package com.tidsec.sarc_bakend.modules.intermittency.infrastructure.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDaysReport;
import com.tidsec.sarc_bakend.modules.intermittency.infrastructure.report.WindowDaysPdfRenderer.Plan;

/** PDF de Ventanas por dia: bloques de continuacion, numeracion consecutiva y letra legible (US5). */
class WindowDaysPdfRendererTest {

	private static final Pattern FONT_SIZE = Pattern.compile("([0-9]+(?:[.][0-9]+)?) Tf");

	private static byte[] render(WindowDaysReport report) throws Exception {
		return new WindowDaysPdfRenderer(WindowDaysReportSamples.branding()).render(report);
	}

	private static String text(byte[] pdf) throws Exception {
		StringBuilder all = new StringBuilder();
		try (var reader = new PdfReader(pdf)) {
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				all.append(new PdfTextExtractor(reader).getTextFromPage(page)).append(' ');
			}
		}
		return all.toString().replaceAll("[\\s\\u00a0]+", " ");
	}

	private static TreeSet<Float> sizes(byte[] pdf) throws Exception {
		TreeSet<Float> sizes = new TreeSet<>();
		try (var reader = new PdfReader(pdf)) {
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				Matcher matcher = FONT_SIZE.matcher(new String(reader.getPageContent(page), "ISO-8859-1"));
				while (matcher.find()) {
					sizes.add(Float.parseFloat(matcher.group(1)));
				}
			}
		}
		return sizes;
	}

	@Test
	void aSetThatFitsGoesInOneBlockWithoutContinuation() throws Exception {
		byte[] pdf = render(WindowDaysReportSamples.onePair());

		assertThat(text(pdf)).doesNotContain("Continuación").contains("Inicio 1").contains("Fin 1");
		try (var reader = new PdfReader(pdf)) {
			assertThat(reader.getPageSizeWithRotation(1).getWidth()).as("apaisado").isGreaterThan(reader.getPageSizeWithRotation(1).getHeight());
		}
	}

	@Test
	void theBlockPlanKeepsAllPairsInOneLineWhenTheyFitAndUsesSevenPointsBlocksOtherwise() throws Exception {
		Plan small = WindowDaysPdfRenderer.plan(WindowDaysReportSamples.onePair().grid(), 778);
		Plan wide = WindowDaysPdfRenderer.plan(WindowDaysReportSamples.twelvePairs(false).grid(), 778);

		assertThat(small.size()).isEqualTo(8f);
		assertThat(small.pairsPerBlock()).isEqualTo(1);
		assertThat(wide.size()).isEqualTo(7f);
		assertThat(wide.pairsPerBlock()).isBetween(1, 11);
		// Con ancho de sobra, todos los pares caben en un bloque a la letra mayor.
		assertThat(WindowDaysPdfRenderer.plan(WindowDaysReportSamples.twelvePairs(false).grid(), 3000).pairsPerBlock())
				.isEqualTo(12);
	}

	@Test
	void twelvePairsContinueInBlocksWithConsecutiveNumberingAndEveryWindowPresent() throws Exception {
		byte[] pdf = render(WindowDaysReportSamples.twelvePairs(false));
		String text = text(pdf);

		assertThat(text).contains("Continuación: pares");
		for (int pair = 1; pair <= 12; pair++) {
			assertThat(text).contains("Inicio " + pair).contains("Fin " + pair);
		}
		// Las doce ventanas de 5 min del 25: 05:00, 05:30, ..., 10:30.
		for (String start : new String[] { "05:00", "05:30", "06:00", "08:30", "10:00", "10:30" }) {
			assertThat(text).contains(start);
		}
		// El total confirmado va una sola vez en el ultimo bloque; antes, «continúa».
		assertThat(text).contains("continúa");
		assertThat(text.split("1:00 60 min", -1).length - 1).as("total de P3 una sola vez").isEqualTo(1);
	}

	@Test
	void everyBlockRepeatsTheHeaderAndTheIdentificationData() throws Exception {
		String text = text(render(WindowDaysReportSamples.twelvePairs(false)));

		assertThat(text.split("Total confirmado", -1).length - 1).isGreaterThanOrEqualTo(2);
		assertThat(text.split("Punto Prueba Tres", -1).length - 1).as("el nombre se repite en cada bloque")
				.isGreaterThanOrEqualTo(2);
		assertThat(text.split("910003", -1).length - 1).isGreaterThanOrEqualTo(2);
	}

	@Test
	void noBodyTextIsBelowSixPointsAndBlocksUseSevenPoints() throws Exception {
		TreeSet<Float> sizes = sizes(render(WindowDaysReportSamples.twelvePairs(false)));

		assertThat(sizes).contains(7f);
		assertThat(sizes.first()).isGreaterThanOrEqualTo(6f);
	}

	@Test
	void marksDayBoundariesPendingCloseAndNonConfirmedStatesWithTextAndNeverDaysEquipment() throws Exception {
		String text = text(render(WindowDaysReportSamples.twelvePairs(true)));

		assertThat(text).contains("Continúa al día siguiente").contains("Viene del día anterior")
				.contains("Cierre pendiente (provisional").contains("Abierta").contains("Prueba")
				.contains("Fuera de lo confirmado").contains("no suman al total inactivo confirmado")
				.contains("Zona America/Guayaquil");
		assertThat(text.toLowerCase().replace('í', 'i')).doesNotContain("dias-equipo").doesNotContain("dia-equipo");
	}
}
