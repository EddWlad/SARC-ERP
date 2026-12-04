package com.tidsec.sarc_bakend.modules.uptime.infrastructure.report;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.uptime.application.port.UptimeReportRenderer;
import com.tidsec.sarc_bakend.modules.uptime.application.result.UptimeReport;
import com.tidsec.sarc_bakend.modules.uptime.application.result.WeeklyOfficialView;
import com.tidsec.sarc_bakend.modules.uptime.domain.policy.UptimeCalculator;
import com.tidsec.sarc_bakend.shared.report.CorporateBranding;
import com.tidsec.sarc_bakend.shared.report.CorporatePdf;
import com.tidsec.sarc_bakend.shared.report.Kpi;
import com.tidsec.sarc_bakend.shared.report.ReportFormat;

/** PDF de disponibilidad: lo oficial y la ventana de captura siempre en apartados separados y rotulados. */
@Component
class UptimePdfRenderer implements UptimeReportRenderer {

	private static final float[] CONNECTOR_WIDTHS = { 0.5f, 3.5f, 1.5f, 2.5f, 1.5f, 1.5f, 1.5f };
	private static final float[] EQUIPMENT_WIDTHS = { 4, 1.5f, 1, 1.5f, 1.5f, 1.5f };

	private final CorporateBranding branding;
	private final DateTimeFormatter dateTime;

	UptimePdfRenderer(CorporateBranding branding) {
		this.branding = branding;
		this.dateTime = branding.dateTimeFormatter();
	}

	@Override
	public ReportFormat format() {
		return ReportFormat.PDF;
	}

	@Override
	public byte[] render(UptimeReport report) {
		CorporatePdf pdf = CorporatePdf.create(branding, "Uptime y disponibilidad", report.scope(), report.cutOff());
		pdf.section("Semanas oficiales");
		if (report.official() == null) {
			pdf.note(UptimeLabels.NO_OFFICIAL);
		}
		else {
			pdf.note(range(report.official()), 8).kpis(kpis(report.official().kpis()));
		}
		if (report.provisional() != null) {
			pdf.section(UptimeLabels.of(report.provisional().periodType()) + " · " + UptimeLabels.CAPTURE_WINDOW)
					.note(range(report.provisional()) + ". Ventana móvil, aparte de las semanas oficiales.", 8)
					.kpis(kpis(report.provisional().kpis()));
		}
		weekly(pdf, report.weeklyOfficial());
		pdf.ensureSpace(UptimePdfCharts.TREND_SPACE).section("Tendencia de semanas oficiales");
		UptimePdfCharts.trend(pdf, report);
		pdf.section("Horas fuera de línea y con falla");
		List<List<String>> hours = hours(report);
		if (hours.isEmpty()) {
			pdf.note(UptimeLabels.NO_DATA);
		}
		else {
			pdf.table(List.of("Período", "Fuera de línea (h)", "Con falla (h)"), hours, new float[] { 3, 1.5f, 1.5f });
		}
		results(pdf, "oficial", report.official());
		results(pdf, "ventana de captura", report.provisional());
        coverage(pdf, report);
        if(report.referenceReport()!=null) {
            var reference=report.referenceReport();
            pdf.section("Informe sin horario real · "+reference.referenceWeek())
                .note("Promedio del informe: media de porcentajes fuente validados. Método REPORT_MEAN; sin duración real ni ponderación de 168 horas.", 8)
                .kpis(List.of(new Kpi("Promedio del informe",UptimeLabels.percent(reference.uptimePercent())),
                    new Kpi("Cobertura",UptimeLabels.percent(reference.coverage().percent())),
                    new Kpi("Conectores",reference.connectorsIncluded()+" de "+reference.connectorsInScope()),
                    new Kpi("Sin atribuir",String.valueOf(report.referencePendingLink()))));
            pdf.table(List.of("#","Equipo","Código","Conector","Promedio del informe","Fuera de línea (h)","Con falla (h)"),
                report.referenceConnectors().stream().map(UptimePdfRenderer::connector).toList(),CONNECTOR_WIDTHS);
            pdf.table(List.of("Equipo","Código","Red","Promedio del informe","Conectores","Fuera de línea (h)"),
                report.referenceEquipment().stream().map(UptimePdfRenderer::equipment).toList(),EQUIPMENT_WIDTHS);
            pdf.table(List.of("Estado del informe","Cantidad"),UptimeLabels.STATES.stream().map(state->List.of(UptimeLabels.of(state),
                String.valueOf(reference.coverage().byState().getOrDefault(state,0)))).toList(),new float[]{3,1});
        }
        if(!report.referenceExclusions().isEmpty())pdf.table(List.of("Equipo sin cifra del informe","Conector","Estado"),
            report.referenceExclusions().stream().map(item->List.of(item.connector().equipmentName(),UptimeLabels.connector(item.connector()),UptimeLabels.of(item.state()))).toList(),new float[]{4,2,2});
        if(report.temporalReconciliationCount()>0)pdf.note(report.temporalReconciliationCount()+" mediciones con apartado temporal por conciliar; fuera de ambos cálculos.");
		pdf.section("Notas de metodología");
        if(report.official()!=null || report.provisional()!=null)
            pdf.note(UptimeLabels.FORMULA).note(UptimeLabels.EQUIPMENT_NOTE);
        if(report.referenceReport()!=null)
            pdf.note("REPORT_MEAN: promedio de porcentajes fuente validados, incluidos ceros. No se calcula duración evaluada ni se pondera por horas supuestas.");
        return pdf.finish();
	}

	/**
	 * «Informe semanal oficial · Porcentaje informado por Enerlink» (contrato de reportes §2.1 y §2.3): la cifra del
	 * rango, su cobertura y los casos en revision, una tabla de tendencia con la cifra de cada semana (0,00 %, «Sin
	 * medición» o «En revisión») y el detalle por conector con su procedencia, via y horario real.
	 */
	private void weekly(CorporatePdf pdf, WeeklyOfficialView view) {
		if (view == null) {
			return;
		}
		var kpi = view.kpi();
		pdf.ensureSpace(200).section(UptimeLabels.OFFICIAL_SECTION);
		pdf.note(view.fromWeek() == null ? UptimeLabels.NO_OFFICIAL
				: "Semanas del " + UptimeLabels.week(view.fromWeek()) + " al " + UptimeLabels.week(view.toWeek())
						+ ". Media de todos los pares conector-semana oficiales.", 8)
				.kpis(List.of(new Kpi("Informe semanal oficial", UptimeLabels.percent(kpi.value())),
						new Kpi("Cobertura", kpi.coverage() + " %"),
						new Kpi("Pares oficiales", kpi.pairs() + " de " + kpi.expectedPairs()),
						new Kpi("En revisión", String.valueOf(kpi.inReview()))));
		pdf.table(List.of("Semana", "Uptime", "Método"),
				view.weeks().stream().map(week -> List.of(UptimeLabels.week(week.weekStart()),
						UptimeLabels.point(week.value(), week.status()), UptimeLabels.OFFICIAL_REPORT)).toList(),
				new float[] { 3, 1.5f, 2.5f });
		if (!view.connectors().isEmpty()) {
			pdf.table(List.of("Semana", "Equipo", "Conector", "Uptime", "Procedencia", "Vía", "Horario real"),
					view.connectors().stream().map(row -> List.of(UptimeLabels.week(row.weekStart()), row.equipmentName(),
							"Conector " + row.ordinal(), UptimeLabels.percent(row.value()),
							UptimeLabels.provenance(row.provenance()), UptimeLabels.route(row.route()),
							UptimeLabels.realWindow(row.realStart(), row.realEnd(), branding.zone()))).toList(),
					new float[] { 2.5f, 2.5f, 1.5f, 1.3f, 3, 1.5f, 3 });
		}
	}

	private String range(UptimeReport.Section section) {
		return UptimeLabels.of(section.periodType()) + ": " + dateTime.format(section.from()) + " a "
				+ dateTime.format(section.to());
	}

	private static List<Kpi> kpis(UptimeCalculator.Kpis kpis) {
		return List.of(new Kpi("Uptime", UptimeLabels.percent(kpis.uptimePercent())),
				new Kpi("Fuera de línea (h)", UptimeLabels.decimal(kpis.offlineHours())),
				new Kpi("Con falla (h)", UptimeLabels.decimal(kpis.faultHours())),
				new Kpi("Equipos evaluados", String.valueOf(kpis.equipmentEvaluated())),
				new Kpi("Equipos sin datos", String.valueOf(kpis.equipmentWithoutData())));
	}

	private static List<List<String>> hours(UptimeReport report) {
		List<List<String>> rows = new ArrayList<>();
		if (report.official() != null) {
			rows.add(hours("Oficial", report.official().kpis()));
		}
		if (report.provisional() != null) {
			rows.add(hours(UptimeLabels.of(report.provisional().periodType()), report.provisional().kpis()));
		}
		return rows;
	}

	private static List<String> hours(String label, UptimeCalculator.Kpis kpis) {
		return List.of(label, UptimeLabels.decimal(kpis.offlineHours()), UptimeLabels.decimal(kpis.faultHours()));
	}

	private static void results(CorporatePdf pdf, String label, UptimeReport.Section section) {
		if (section == null) {
			return;
		}
		pdf.section("Resultado por conector y menor uptime (" + label + ")")
				.table(List.of("#", "Equipo", "Código", "Conector", "Uptime", "Fuera de línea (h)", "Con falla (h)"),
						section.connectors().stream().map(UptimePdfRenderer::connector).toList(), CONNECTOR_WIDTHS)
				.section("Promedio de conectores por equipo (" + label + ")")
				.table(List.of("Equipo", "Código", "Red", "Uptime", "Conectores", "Fuera de línea (h)"),
						section.equipment().stream().map(UptimePdfRenderer::equipment).toList(), EQUIPMENT_WIDTHS);
	}

	private static List<String> connector(UptimeCalculator.ConnectorResult item) {
		return List.of(String.valueOf(item.position()), item.connector().equipmentName(),
				UptimeLabels.code(item.connector()), UptimeLabels.connector(item.connector()),
				UptimeLabels.percent(item.uptimePercent()), UptimeLabels.hours(item.offlineMinutes()),
				UptimeLabels.hours(item.faultMinutes()));
	}

	private static List<String> equipment(UptimeCalculator.EquipmentResult item) {
		return List.of(item.sample().equipmentName(), UptimeLabels.code(item.sample()), item.sample().network().name(),
				UptimeLabels.percent(item.uptimePercent()), item.connectorsIncluded() + " de " + item.connectorsInScope(),
				UptimeLabels.hours(item.offlineMinutes()));
	}

	private static void coverage(CorporatePdf pdf, UptimeReport report) {
		UptimeCalculator.Coverage coverage = report.coverage();
        if(coverage==null)return;
		pdf.ensureSpace(150).section("Cobertura y exclusiones")
				.kpis(List.of(new Kpi("Cobertura", UptimeLabels.percent(coverage.percent())),
						new Kpi("Incluidas", String.valueOf(coverage.included())),
						new Kpi("Evaluables", String.valueOf(coverage.denominator())),
						new Kpi("Pendientes de vincular (sin atribuir)", String.valueOf(report.pendingLink()))))
				.table(List.of("Estado", "Cantidad"),
						UptimeLabels.STATES.stream().map(state -> List.of(UptimeLabels.of(state),
								String.valueOf(coverage.byState().getOrDefault(state, 0)))).toList(),
						new float[] { 3, 1 });
		if (!report.exclusions().isEmpty()) {
			pdf.table(List.of("Equipo", "Código", "Conector", "Estado"),
					report.exclusions().stream().map(item -> List.of(item.connector().equipmentName(),
							UptimeLabels.code(item.connector()), UptimeLabels.connector(item.connector()),
							UptimeLabels.of(item.state()))).toList(),
					new float[] { 4, 1.5f, 2.5f, 2 });
		}
	}
}
