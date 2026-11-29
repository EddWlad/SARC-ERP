package com.tidsec.sarc_bakend.shared.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import com.tidsec.sarc_bakend.shared.report.CorporatePdf.GridCell;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/** Tabla de cuadricula de la Feature 011: tamano de letra explicito, piso de 6 pt y encabezados repetidos. */
class CorporatePdfTest {

	private static final Instant CUT_OFF = Instant.parse("2026-11-29T14:23:00Z");
	private static final Pattern FONT_SIZE = Pattern.compile("([0-9]+(?:[.][0-9]+)?) Tf");

	private static CorporateBranding branding() {
		return new CorporateBranding(new OperatingZone(ZoneId.of("America/Guayaquil")));
	}

	private static byte[] pdf(int rows, float fontSize) {
		List<List<GridCell>> body = new ArrayList<>();
		for (int index = 1; index <= rows; index++) {
			body.add(List.of(new GridCell("Fila " + index), new GridCell("23:50", "Continúa al día siguiente", true)));
		}
		return CorporatePdf.create(branding(), "Titulo", "Alcance", CUT_OFF).section("Detalle")
				.gridTable(List.of("Nombre", "Inicio 1"), body, new float[] { 1, 1 }, fontSize).finish();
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

	private static String text(byte[] pdf) throws Exception {
		StringBuilder all = new StringBuilder();
		try (var reader = new PdfReader(pdf)) {
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				all.append(new PdfTextExtractor(reader).getTextFromPage(page)).append('\n');
			}
		}
		return all.toString();
	}

	@Test
	void writesTheBodyAtTheRequestedSize() throws Exception {
		TreeSet<Float> sizes = sizes(pdf(3, 7));

		assertThat(sizes).contains(7f);
	}

	@Test
	void neverGoesBelowTheSixPointFloor() throws Exception {
		assertThat(sizes(pdf(3, 4)).contains(4f)).isFalse();
		assertThat(sizes(pdf(3, 4))).contains(6f);
		assertThat(CorporatePdf.MIN_GRID_FONT).isEqualTo(6f);
	}

	@Test
	void repeatsTheHeaderOnEveryPage() throws Exception {
		byte[] pdf = pdf(120, 8);

		try (var reader = new PdfReader(pdf)) {
			assertThat(reader.getNumberOfPages()).isGreaterThan(1);
			for (int page = 2; page <= reader.getNumberOfPages(); page++) {
				assertThat(new PdfTextExtractor(reader).getTextFromPage(page)).contains("Inicio 1");
			}
		}
		assertThat(text(pdf)).contains("Fila 120").contains("Continúa al día siguiente");
	}

	@Test
	void measuresTextWidthByFontSize() {
		float at8 = CorporatePdf.textWidth("24:00", 8);
		float at6 = CorporatePdf.textWidth("24:00", 6);

		assertThat(at8).isGreaterThan(at6);
		assertThat(at6).isGreaterThan(0);
		assertThat(at8 / at6).isBetween(1.3f, 1.37f);
	}
}
