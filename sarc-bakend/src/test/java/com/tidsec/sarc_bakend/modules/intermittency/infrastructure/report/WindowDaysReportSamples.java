package com.tidsec.sarc_bakend.modules.intermittency.infrastructure.report;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.BeanUtils;

import com.tidsec.sarc_bakend.modules.intermittency.application.result.WindowDaysReport;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.IntermittencyWindow;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowSource;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.PeriodSlicer;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.WindowDayGridBuilder;
import com.tidsec.sarc_bakend.modules.intermittency.domain.policy.WindowDayGridBuilder.PointInfo;
import com.tidsec.sarc_bakend.shared.report.CorporateBranding;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/** Informes de Ventanas con datos sinteticos: puntos y codigos ficticios, reloj fijo de la Feature 011. */
final class WindowDaysReportSamples {

	static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
	static final Instant CUT_OFF = at("2026-11-29T09:23");
	static final UUID P3 = UUID.fromString("00000000-0000-4000-8000-000000000003");
	static final UUID P4 = UUID.fromString("00000000-0000-4000-8000-000000000004");

	private WindowDaysReportSamples() {
	}

	static CorporateBranding branding() throws Exception {
		return BeanUtils.instantiateClass(CorporateBranding.class.getDeclaredConstructor(OperatingZone.class),
				new OperatingZone(ZONE));
	}

	static Instant at(String local) {
		return LocalDateTime.parse(local).atZone(ZONE).toInstant();
	}

	static IntermittencyWindow window(UUID point, String start, String end, String comment, boolean test) {
		return IntermittencyWindow.register(point, "Punto Prueba", at(start), end == null ? null : at(end), comment,
				WindowSource.MANUAL, null, test, CUT_OFF);
	}

	/** Doce ventanas confirmadas de 5 min el 25 (P3), una que cruza medianoche (P4) y una abierta (P4, el 28). */
	static WindowDaysReport twelvePairs(boolean withNonConfirmed) {
		List<IntermittencyWindow> windows = new ArrayList<>();
		for (int index = 0; index < 12; index++) {
			String start = "2026-11-25T%02d:%02d".formatted(5 + index / 2, (index % 2) * 30);
			String end = "2026-11-25T%02d:%02d".formatted(5 + index / 2, (index % 2) * 30 + 5);
			windows.add(window(P3, start, end, null, false));
		}
		windows.add(window(P4, "2026-11-25T23:50", "2026-11-26T00:20", "Intermitencia", false));
		if (withNonConfirmed) {
			windows.add(window(P4, "2026-11-28T18:00", null, null, false));
			windows.add(window(P4, "2026-11-27T10:00", "2026-11-27T10:10", null, true));
		}
		List<WindowState> states = withNonConfirmed ? List.of(WindowState.values())
				: List.of(WindowState.CONFIRMED);
		WindowDayGrid grid = new WindowDayGridBuilder(new PeriodSlicer(ZONE)).build(windows,
				Map.of(P3, new PointInfo("910003", "Punto Prueba Tres"), P4,
						new PointInfo("910004", "Punto Prueba Cuatro")),
				at("2026-11-25T00:00"), at("2026-11-30T00:00"), CUT_OFF, states);
		return new WindowDaysReport("Ventanas por día · 25/11/2026 al 29/11/2026 · Zona America/Guayaquil · Todos los"
				+ " puntos KIA · Estados: todos los permitidos", CUT_OFF, grid);
	}

	static WindowDaysReport onePair() {
		IntermittencyWindow single = window(P3, "2026-11-25T08:00", "2026-11-25T08:30", null, false);
		WindowDayGrid grid = new WindowDayGridBuilder(new PeriodSlicer(ZONE)).build(List.of(single),
				Map.of(P3, new PointInfo("910003", "Punto Prueba Tres")), at("2026-11-25T00:00"),
				at("2026-11-26T00:00"), CUT_OFF, List.of(WindowState.CONFIRMED));
		return new WindowDaysReport("Ventanas por día · 25/11/2026 al 25/11/2026 · Zona America/Guayaquil · Todos los"
				+ " puntos KIA · Estados: Confirmada", CUT_OFF, grid);
	}
}
