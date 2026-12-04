package com.tidsec.sarc_bakend.modules.uptime.infrastructure.report;

import java.math.BigDecimal;
import java.util.Map;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.uptime.application.port.UptimeReportRenderer;
import com.tidsec.sarc_bakend.modules.uptime.application.result.UptimeReport;
import com.tidsec.sarc_bakend.modules.uptime.application.result.WeeklyOfficialView;
import com.tidsec.sarc_bakend.modules.uptime.application.result.UptimeView;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.UptimeCalculator;
import com.tidsec.sarc_bakend.shared.report.CorporateBranding;
import com.tidsec.sarc_bakend.shared.report.CorporateWorkbook;
import com.tidsec.sarc_bakend.shared.report.DomainLabels;
import com.tidsec.sarc_bakend.shared.report.ReportFormat;

/** Excel de disponibilidad. Las cifras van como numeros; la falta de cifra, como texto. */
@Component
class UptimeExcelRenderer implements UptimeReportRenderer {

	private static final List<String> PERIOD_HEADERS = List.of("Tipo", "Desde", "Hasta", "Uptime (%)",
			"Fuera de línea (h)", "Con falla (h)", "Equipos evaluados", "Equipos sin datos");
	private static final List<String> WEEKLY_HEADERS = List.of("Semana", "Conector", "Equipo", "Red", "Uptime",
			"Procedencia", "Vía", "Horario real", "Disponible (min)", "Ocupado (min)", "Falla (min)",
			"Fuera de línea (min)", "Método");
	private static final String OFFICIAL = "Oficial";
	private static final String CAPTURE_WINDOW = UptimeLabels.CAPTURE_WINDOW;

	private final CorporateBranding branding;
	private final DateTimeFormatter dateTime;

	UptimeExcelRenderer(CorporateBranding branding) {
		this.branding = branding;
		this.dateTime = branding.dateTimeFormatter();
	}

	@Override
	public ReportFormat format() {
		return ReportFormat.XLSX;
	}

	@Override
	public byte[] render(UptimeReport report) {
		CorporateWorkbook workbook = CorporateWorkbook.create(branding, report.scope(), report.cutOff())
				.sheet("Resumen", "Uptime y disponibilidad - indicadores", List.of("Indicador", "Valor"), summary(report));
		if (report.weeklyOfficial() != null) {
			workbook.sheet(UptimeLabels.OFFICIAL_REPORT, UptimeLabels.OFFICIAL_SECTION, WEEKLY_HEADERS,
					weekly(report.weeklyOfficial()), new CorporateWorkbook.SheetOptions(0, Map.of(4, "0.00\" %\"")));
		}
		return workbook
				.sheet("Semanas oficiales", "Cifras oficiales por semana exacta",
						List.of("Semana desde", "Uptime (%)", "Fuera de línea (h)", "Con falla (h)", "Equipos evaluados",
								"Conectores incluidos", "Conectores evaluables"), weeks(report))
				.sheet(UptimeLabels.CAPTURE_WINDOW, "Ventana móvil, aparte de las semanas oficiales", PERIOD_HEADERS, provisional(report))
				.sheet("Por conector", "Resultado por conector, de menor a mayor uptime",
						List.of("Período", "#", "Equipo", "Código", "Red", "Tipo", "Conector", "Uptime (%)",
								"Fuera de línea (min)", "Con falla (min)", "Evaluado (min)"), connectors(report))
				.sheet("Por equipo", "Promedio de conectores por equipo",
						List.of("Período", "Equipo", "Código", "Red", "Tipo", "Uptime (%)", "Conectores incluidos",
								"Conectores evaluables", "Fuera de línea (min)", "Con falla (min)"), equipment(report))
				.sheet("Cobertura y exclusiones", "Cantidades por estado y conectores sin cifra",
						List.of("Estado", "Cantidad", "Equipo", "Código", "Conector"), coverage(report))
				.charts("Gráficos", "Gráficos oficiales: datos y representaciones", charts(report))
				.finish();
	}

	/**
	 * La hoja del informe semanal oficial (contrato de reportes §2.2): una fila por par oficial, una por semana sin
	 * cifra, una de media de pares por semana y una final del rango. Un 0 % es el numero 0; «Sin medición», «En
	 * revisión» y «No informado» son texto.
	 */
	private List<List<Object>> weekly(WeeklyOfficialView view) {
		List<List<Object>> rows = new ArrayList<>();
		for (WeeklyOfficialView.Week week : view.weeks()) {
			String label = UptimeLabels.week(week.weekStart());
			List<WeeklyOfficialView.ConnectorRow> pairs = view.connectors().stream()
					.filter(row -> row.weekStart().equals(week.weekStart())).toList();
			for (WeeklyOfficialView.ConnectorRow row : pairs) {
				rows.add(pair(label, row));
			}
			rows.add(summaryRow(label, "Media de pares de la semana", week.value(), week.status() == null ? null
					: UptimeLabels.point(week.value(), week.status())));
		}
		rows.add(summaryRow(view.fromWeek() == null ? "" : UptimeLabels.week(view.fromWeek()) + " a "
				+ UptimeLabels.week(view.toWeek()), "Media de pares del rango", view.kpi().value(),
				UptimeLabels.NO_MEASUREMENT));
		return rows;
	}

	private List<Object> pair(String week, WeeklyOfficialView.ConnectorRow row) {
		var states = row.states();
		boolean reported = states != null && states.reported();
		return List.of(week, "Conector " + row.ordinal(), row.equipmentName(), row.network() == null ? "" : row.network(),
				row.value(), UptimeLabels.provenance(row.provenance()), UptimeLabels.route(row.route()),
				UptimeLabels.realWindow(row.realStart(), row.realEnd(), branding.zone()),
				reported ? known(states.available()) : UptimeLabels.NOT_REPORTED,
				reported ? known(states.occupied()) : UptimeLabels.NOT_REPORTED,
				reported ? known(states.fault()) : UptimeLabels.NOT_REPORTED,
				reported ? known(states.offline()) : UptimeLabels.NOT_REPORTED, UptimeLabels.OFFICIAL_REPORT);
	}

	/** Fila de totales: la cifra como numero, o el texto que dice por que no hay. */
	private static List<Object> summaryRow(String week, String title, BigDecimal value, String missing) {
		return List.of(week, title, "", "", value == null ? missing : value, "", "", "", "", "", "", "",
				UptimeLabels.OFFICIAL_REPORT);
	}

	private static List<List<Object>> summary(UptimeReport report) {
		List<List<Object>> rows = new ArrayList<>();
		if (report.official() == null) {
			rows.add(List.of("Cifra oficial", UptimeLabels.NO_OFFICIAL));
		}
		else {
			rows.addAll(block("oficial", "oficiales", report.official().kpis()));
		}
		if (report.provisional() != null) {
			rows.add(List.of(UptimeLabels.CAPTURE_WINDOW, UptimeLabels.of(report.provisional().periodType())));
			rows.addAll(block("de la ventana", "de la ventana", report.provisional().kpis()));
		}
		rows.add(List.of("Cobertura (%)", value(report.coverage()==null?null:report.coverage().percent())));
		if (report.weeklyOfficial() != null) {
			var kpi = report.weeklyOfficial().kpi();
			rows.add(List.of(UptimeLabels.OFFICIAL_REPORT + " (%)", value(kpi.value())));
			rows.add(List.of("Método del informe semanal oficial", UptimeLabels.REPORTED_PERCENT));
			rows.add(List.of("Cobertura del informe semanal oficial (%)", kpi.coverage()));
			rows.add(List.of("Pares oficiales", kpi.pairs()));
			rows.add(List.of("Pares en revisión", kpi.inReview()));
		}
        if(report.referenceReport()!=null) {
            var r=report.referenceReport();
            rows.add(List.of("Semana de referencia",r.referenceWeek().toString()));
            rows.add(List.of("Precisión","Informe sin horario real"));rows.add(List.of("Método","REPORT_MEAN"));
            rows.add(List.of("Promedio del informe (%)",value(r.uptimePercent())));
            rows.add(List.of("Cobertura del informe (%)",value(r.coverage().percent())));
            rows.add(List.of("Conciliaciones sin apartado",report.temporalReconciliationCount()));
        }
		rows.add(List.of("Metodología", UptimeLabels.FORMULA));
		rows.add(List.of("Promedio por equipo", UptimeLabels.EQUIPMENT_NOTE));
		return rows;
	}

	private static List<List<Object>> block(String singular, String plural, UptimeCalculator.Kpis kpis) {
		return List.of(List.of("Uptime " + singular + " (%)", value(kpis.uptimePercent())),
				List.of("Horas fuera de línea " + plural, kpis.offlineHours()),
				List.of("Horas con falla " + plural, kpis.faultHours()),
				List.of("Equipos evaluados " + plural, kpis.equipmentEvaluated()),
				List.of("Equipos sin datos " + plural, kpis.equipmentWithoutData()));
	}

	private List<List<Object>> weeks(UptimeReport report) {
		return report.weeks().stream().map(week -> List.<Object>of(dateTime.format(week.weekStart()),
				value(week.kpis().uptimePercent()), week.kpis().offlineHours(), week.kpis().faultHours(),
				week.kpis().equipmentEvaluated(), week.kpis().connectorsIncluded(), week.kpis().connectorsInScope())).toList();
	}

	private List<List<Object>> provisional(UptimeReport report) {
		UptimeReport.Section section = report.provisional();
		if (section == null) {
			return List.of();
		}
		UptimeCalculator.Kpis kpis = section.kpis();
		return List.of(List.of(UptimeLabels.of(section.periodType()), dateTime.format(section.from()),
				dateTime.format(section.to()), value(kpis.uptimePercent()), kpis.offlineHours(), kpis.faultHours(),
				kpis.equipmentEvaluated(), kpis.equipmentWithoutData()));
	}

	private static List<List<Object>> connectors(UptimeReport report) {
		List<List<Object>> rows = new ArrayList<>();
		if (report.official() != null) {
			report.official().connectors().forEach(item -> rows.add(connector(OFFICIAL, item)));
		}
		if (report.provisional() != null) {
			report.provisional().connectors().forEach(item -> rows.add(connector(CAPTURE_WINDOW, item)));
		}
        report.referenceConnectors().forEach(item->rows.add(connector("Informe sin horario real / "+report.referenceReport().referenceWeek()+" / REPORT_MEAN",item)));
		return rows;
	}

	private static List<Object> connector(String period, UptimeCalculator.ConnectorResult item) {
		return List.of(period, item.position(), item.connector().equipmentName(), UptimeLabels.code(item.connector()),
				item.connector().network().name(), DomainLabels.of(item.connector().type()),
				UptimeLabels.connector(item.connector()), value(item.uptimePercent()), known(item.offlineMinutes()),
                known(item.faultMinutes()), known(item.evaluatedMinutes()));
	}

	private static List<List<Object>> equipment(UptimeReport report) {
		List<List<Object>> rows = new ArrayList<>();
		if (report.official() != null) {
			report.official().equipment().forEach(item -> rows.add(equipment(OFFICIAL, item)));
		}
		if (report.provisional() != null) {
			report.provisional().equipment().forEach(item -> rows.add(equipment(CAPTURE_WINDOW, item)));
		}
        report.referenceEquipment().forEach(item->rows.add(equipment("Informe sin horario real / "+report.referenceReport().referenceWeek()+" / REPORT_MEAN",item)));
		return rows;
	}

	private static List<Object> equipment(String period, UptimeCalculator.EquipmentResult item) {
		return List.of(period, item.sample().equipmentName(), UptimeLabels.code(item.sample()),
				item.sample().network().name(), DomainLabels.of(item.sample().type()), value(item.uptimePercent()),
				item.connectorsIncluded(), item.connectorsInScope(), known(item.offlineMinutes()), known(item.faultMinutes()));
	}

	private static List<List<Object>> coverage(UptimeReport report) {
		List<List<Object>> rows = new ArrayList<>();
		rows.add(List.of("Pendientes de vincular (sin atribuir)", report.pendingLink(), "", "", ""));
		if(report.coverage()!=null) UptimeLabels.STATES.forEach(state -> rows.add(List.of(UptimeLabels.of(state),
				report.coverage().byState().getOrDefault(state, 0), "", "", "")));
        report.referenceExclusions().forEach(item->rows.add(List.of("Informe sin horario / "+UptimeLabels.of(item.state()),"",item.connector().equipmentName(),UptimeLabels.code(item.connector()),UptimeLabels.connector(item.connector()))));
        if(report.referenceReport()!=null) {
            rows.add(List.of("Informe sin horario / pendientes de vincular",report.referencePendingLink(),"","",""));
            UptimeLabels.STATES.forEach(state->rows.add(List.of("Informe sin horario / "+UptimeLabels.of(state),
                report.referenceReport().coverage().byState().getOrDefault(state,0),"","","")));
        }
		report.exclusions().forEach(item -> rows.add(List.of(UptimeLabels.of(item.state()), "",
				item.connector().equipmentName(), UptimeLabels.code(item.connector()),
				UptimeLabels.connector(item.connector()))));
		return rows;
	}

	private static List<CorporateWorkbook.Chart> charts(UptimeReport report) {
		if (report.trend().isEmpty()) {
			return List.of();
		}
		List<BigDecimal> values = new ArrayList<>();
		report.trend().forEach(point -> values.add(point.uptimePercent()));
		return List.of(new CorporateWorkbook.Chart("Uptime oficial por semana", "%", true, report.trend().stream()
				.map(UptimeView.TrendPoint::weekStart).map(UptimePdfCharts.WEEK::format).toList(), values));
	}

    private static Object known(Long value){return value==null?"No informado":value;}
	private static Object value(BigDecimal value) {
		return value == null ? UptimeLabels.NO_DATA : value;
	}
}
