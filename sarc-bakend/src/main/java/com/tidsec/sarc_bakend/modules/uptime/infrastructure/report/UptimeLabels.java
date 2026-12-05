package com.tidsec.sarc_bakend.modules.uptime.infrastructure.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement.PeriodType;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.UptimeCalculator.UnitState;
import com.tidsec.sarc_bakend.shared.catalog.MeasurableConnector;

/** Textos comunes de PDF y Excel. La falta de cifra se dice con palabras, nunca como 0. */
final class UptimeLabels {

	static final String NO_DATA = "Sin datos";
	static final String NO_OFFICIAL = "No hay cifra semanal oficial para este alcance.";
	static final String FORMULA = "Uptime = (tiempo evaluado - fuera de línea) / tiempo evaluado. El tiempo con falla se "
			+ "informa aparte y no se descuenta.";
	static final String EQUIPMENT_NOTE = "El promedio por equipo pondera sus conectores por minutos evaluados; no es una "
			+ "medición del equipo completo.";

	// Rotulos del informe semanal oficial (feature 012, contrato §6). Iguales a uptime-labels.ts; una prueba lo comprueba.
	static final String OFFICIAL_REPORT = "Informe semanal oficial";
	static final String REPORTED_PERCENT = "Porcentaje informado por Enerlink";
	static final String EXACT_WEEK_METHOD = "Uptime calculado con minutos de la semana calendario exacta";
	static final String DERIVED_FROM_STATES = "Calculado con los cuatro estados entregados por Enerlink";
	static final String NO_MEASUREMENT = "Sin medición";
	static final String IN_REVIEW = "En revisión";
	static final String NOT_REPORTED = "No informado";
	static final String NO_REAL_SCHEDULE = "Horario real no informado";
	static final String SOURCE_REPORT_FILE = "Excel semanal";
	static final String SOURCE_CAPTURE = "Captura";
	/** Las ventanas de 24 horas, 7 y 30 días se nombran por su período; ya no se rotulan «provisional». */
	static final String CAPTURE_WINDOW = "Ventana de captura";

	/** Los mismos rotulos por clave, para compararlos con el frontend. */
	static final Map<String, String> WEEKLY = Map.ofEntries(Map.entry("officialReport", OFFICIAL_REPORT),
			Map.entry("reportedPercent", REPORTED_PERCENT), Map.entry("exactWeekMethod", EXACT_WEEK_METHOD),
			Map.entry("derivedFromStates", DERIVED_FROM_STATES), Map.entry("noMeasurement", NO_MEASUREMENT),
			Map.entry("inReview", IN_REVIEW), Map.entry("notReported", NOT_REPORTED),
			Map.entry("noRealSchedule", NO_REAL_SCHEDULE), Map.entry("sourceReportFile", SOURCE_REPORT_FILE),
			Map.entry("sourceCapture", SOURCE_CAPTURE), Map.entry("captureWindow", CAPTURE_WINDOW));

	/** Orden de presentacion de la cobertura. */
	static final List<UnitState> STATES = List.of(UnitState.VALIDATED, UnitState.PENDING_REVIEW, UnitState.NO_DATA,
			UnitState.WITHOUT_MEASUREMENT, UnitState.OUT_OF_SCOPE, UnitState.RETIRED, UnitState.EXCLUDED);

	private static final Map<UnitState, String> STATE_LABELS = Map.of(UnitState.VALIDATED, "Validadas",
			UnitState.PENDING_REVIEW, "Pendientes de revisión", UnitState.NO_DATA, NO_DATA, UnitState.WITHOUT_MEASUREMENT,
			"Sin medición", UnitState.OUT_OF_SCOPE, "Fuera de alcance", UnitState.RETIRED, "Retirado", UnitState.EXCLUDED,
			"Excluidas");
	private static final Map<PeriodType, String> PERIOD_LABELS = Map.of(PeriodType.ROLLING_24H, "Últimas 24 horas",
			PeriodType.ROLLING_7D, "Últimos 7 días", PeriodType.ROLLING_30D, "Últimos 30 días", PeriodType.EXACT_WEEK,
			"Semana exacta");

	/** Titulo de la seccion y de la hoja del informe semanal oficial (contrato de reportes §2.1). */
	static final String OFFICIAL_SECTION = OFFICIAL_REPORT + " · " + REPORTED_PERCENT;

	private static final java.time.format.DateTimeFormatter WITH_SECONDS = java.time.format.DateTimeFormatter
			.ofPattern("dd/MM/yyyy HH:mm:ss");

	private UptimeLabels() {
	}

	/** «23 nov – 29 nov 2026»: el mismo texto del selector de semanas. */
	static String week(java.time.LocalDate monday) {
		return com.tidsec.sarc_bakend.modules.uptime.application.service.UptimeWeeksQuery.label(monday);
	}

	static String provenance(com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.PercentProvenance provenance) {
		return provenance == com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.PercentProvenance.REPORTED
				? REPORTED_PERCENT : DERIVED_FROM_STATES;
	}

	static String route(com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute route) {
		return route == com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRoute.CAPTURE ? SOURCE_CAPTURE
				: SOURCE_REPORT_FILE;
	}

	/** Desde y Hasta con segundos en hora de Ecuador, o la leyenda de que no se informo (FR-127). */
	static String realWindow(java.time.Instant start, java.time.Instant end, java.time.ZoneId zone) {
		if (start == null || end == null) {
			return NO_REAL_SCHEDULE;
		}
		return WITH_SECONDS.format(start.atZone(zone)) + " – " + WITH_SECONDS.format(end.atZone(zone));
	}

	/** Un punto de la tendencia: la cifra, o «Sin medición» / «En revisión»; un 0 % se dice 0,00 %. */
	static String point(java.math.BigDecimal value,
			com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.TrendPointStatus status) {
		if (value != null) {
			return percent(value);
		}
		return status == com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.TrendPointStatus.IN_REVIEW ? IN_REVIEW
				: NO_MEASUREMENT;
	}

	static String of(UnitState state) {
		return STATE_LABELS.get(state);
	}

	static String of(PeriodType type) {
		return PERIOD_LABELS.get(type);
	}

	static String percent(BigDecimal value) {
		return value == null ? NO_DATA : decimal(value) + " %";
	}

	static String decimal(BigDecimal value) {
		return value.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
	}

	static String hours(Long minutes) {
        if(minutes==null)return "No informado";
		return decimal(BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
	}

	static String code(MeasurableConnector connector) {
		return connector.assignedCode() == null ? "" : connector.assignedCode();
	}

	static String connector(MeasurableConnector connector) {
		return "Conector " + connector.ordinal() + " · " + connector.connectorTypeName();
	}
}
