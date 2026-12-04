package com.tidsec.sarc_bakend.modules.uptime.infrastructure.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * Los rotulos del informe semanal oficial tienen una sola fuente por lado y deben ser iguales en el backend
 * ({@code UptimeLabels}) y en el frontend ({@code uptime-labels.ts}): tablero, PDF y Excel dicen lo mismo (FR-135).
 */
class UptimeLabelsParityTest {

	private static final Path FRONTEND_LABELS = Path.of("..", "sarc-frontend", "src", "app", "features", "uptime",
			"domain", "uptime-labels.ts");

	@Test
	void backendAndFrontendWeeklyLabelsAreIdentical() throws IOException {
		assertThat(FRONTEND_LABELS).as("el frontend esta junto al backend en el repositorio").exists();
		String source = Files.readString(FRONTEND_LABELS, StandardCharsets.UTF_8);
		String block = source.substring(source.indexOf("export const WEEKLY_LABELS"));
		block = block.substring(0, block.indexOf("} as const"));

		Map<String, String> frontend = new LinkedHashMap<>();
		Matcher matcher = Pattern.compile("(\\w+): '([^']*)'").matcher(block);
		while (matcher.find()) {
			frontend.put(matcher.group(1), matcher.group(2));
		}

		assertThat(frontend).isNotEmpty().containsExactlyInAnyOrderEntriesOf(UptimeLabels.WEEKLY);
	}

	@Test
	void theWeeklyLabelsUseTheWordsOfTheContract() {
		assertThat(UptimeLabels.WEEKLY.values()).contains("Informe semanal oficial",
				"Porcentaje informado por Enerlink",
				"Uptime calculado con minutos de la semana calendario exacta",
				"Calculado con los cuatro estados entregados por Enerlink", "Sin medición", "En revisión",
				"No informado", "Horario real no informado", "Excel semanal", "Captura");
	}
}
