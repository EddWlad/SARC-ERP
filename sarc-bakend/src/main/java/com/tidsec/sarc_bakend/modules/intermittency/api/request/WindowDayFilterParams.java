package com.tidsec.sarc_bakend.modules.intermittency.api.request;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;

import com.tidsec.sarc_bakend.modules.intermittency.application.service.WindowDayGridService;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowState;

import jakarta.validation.constraints.Size;

/**
 * Filtros del informe de Ventanas por dia: los de la lectura, sin pagina ni tamano, porque el informe toma todo el
 * conjunto autorizado en el servidor y nunca recorre las paginas de la vista.
 */
public record WindowDayFilterParams(@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
		@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, @Size(max = 200) List<UUID> equipmentIds,
		List<WindowState> states) {

	public WindowDayGridService.Query toQuery() {
		return new WindowDayGridService.Query(from, to, equipmentIds, states);
	}
}
