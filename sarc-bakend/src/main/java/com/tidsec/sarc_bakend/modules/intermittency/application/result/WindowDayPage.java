package com.tidsec.sarc_bakend.modules.intermittency.application.result;

import java.util.List;

import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid;
import com.tidsec.sarc_bakend.modules.intermittency.domain.model.window.WindowDayGrid.Row;

/**
 * Pagina de grupos completos de una cuadricula (FR-007). {@code pairCount} es el maximo de tramos de las filas de
 * esta pagina, con el que el cliente genera sus columnas; {@code totalGroups} cuenta grupos, no ventanas.
 */
public record WindowDayPage(WindowDayGrid grid, List<Row> rows, int pairCount, int page, int size, int totalGroups,
		int totalPages) {
}
