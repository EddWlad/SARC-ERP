package com.tidsec.sarc_bakend.modules.incident.domain.repository;

import java.util.List;
import java.util.UUID;

/**
 * Puerto de lectura del Registro unificado: una sola lista de tickets e incidencias sin ticket, sin las ya convertidas
 * (FR-108, FR-113). Devuelve la pagina como identidades; el detalle de cada fila lo arma el caso de uso.
 */
public interface IncidentRegistryRepository {

	Page find(RegistryQuery query);

	enum Kind {
		TICKET, TICKETLESS
	}

	record Row(Kind kind, UUID id) {
	}

	record Page(List<Row> rows, long total) {
	}
}
