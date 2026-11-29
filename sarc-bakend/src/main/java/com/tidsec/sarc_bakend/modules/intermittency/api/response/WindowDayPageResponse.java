package com.tidsec.sarc_bakend.modules.intermittency.api.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDayPage;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.shared.report.ReportPublication;

/**
 * Pagina de grupos por fecha y punto. Un grupo nunca se parte entre paginas y {@code totalGroups} cuenta grupos, no
 * ventanas. {@code pairCount} es el maximo de tramos de las filas de esta pagina; {@code cutOff} es el instante de la
 * lectura, con el que se calculan las ventanas abiertas y con el que se compara un informe emitido.
 */
public record WindowDayPageResponse(List<WindowDayRowResponse> rows, int pairCount, int page, int size,
		int totalGroups, int totalPages, Instant cutOff, LocalDate from, LocalDate to,
		List<WindowState> appliedStates, String timeZone) {

	public static WindowDayPageResponse from(WindowDayPage page) {
		return new WindowDayPageResponse(page.rows().stream().map(WindowDayRowResponse::from).toList(),
				page.pairCount(), page.page(), page.size(), page.totalGroups(), page.totalPages(),
				page.grid().cutOff(), page.grid().from(), page.grid().to(), page.grid().appliedStates(),
				ReportPublication.TIME_ZONE);
	}
}
