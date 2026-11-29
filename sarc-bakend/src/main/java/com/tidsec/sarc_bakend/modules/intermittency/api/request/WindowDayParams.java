package com.tidsec.sarc_bakend.modules.intermittency.api.request;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;

import com.tidsec.sarc_bakend.modules.intermittency.application.service.WindowDayGridService;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;
import com.tidsec.sarc_bakend.shared.pagination.PageQuery;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Filtros de la lectura de ventanas por dia y punto. {@code from} es el primer dia y {@code to} el dia exclusivo; sin
 * {@code from} no hay limite inferior y sin {@code to} el rango llega al dia del corte, incluido. {@code states}
 * solo lo respeta un editor. La zona es siempre America/Guayaquil: no es un parametro.
 */
public record WindowDayParams(@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
		@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, @Size(max = 200) List<UUID> equipmentIds,
		List<WindowState> states, @Schema(defaultValue = "0") @Min(0) Integer page,
		@Schema(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE) Integer size) {

	public WindowDayGridService.Query toQuery() {
		return new WindowDayGridService.Query(from, to, equipmentIds, states);
	}

	public PageQuery toPage() {
		return new PageQuery(page == null ? 0 : page, size == null ? 20 : size);
	}
}
