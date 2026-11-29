package com.tidsec.sarc_bakend.modules.intermittency.application.port;

import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDaysReport;
import com.tidsec.sarc_bakend.shared.report.ReportFormat;

/** Puerto de salida: dibuja el informe de Ventanas por dia en un formato (PDF, Excel). */
public interface WindowDaysReportRenderer {

	ReportFormat format();

	byte[] render(WindowDaysReport report);
}
