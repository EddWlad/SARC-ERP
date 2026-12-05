package com.tidsec.sarc_bakend.modules.incident.api.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.application.result.RegistryPageView;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Una pagina del Registro unificado (contracts/incidents-registry-api.md §5). {@code code} va vacio en una incidencia
 * sin ticket, que muestra «Sin ticket · » y el comienzo de su identidad como numero.
 */
public record RegistryPageResponse(List<RegistryItem> items, int page, int size, long totalElements, int totalPages,
		@Schema(nullable = true) String notice) {

	public record RegistryItem(String kind, UUID id, @Schema(nullable = true) String code, String numberLabel,
			String state, String stateLabel, String elementLabel, @Schema(nullable = true) String network,
			ElementClass elementClass, IncidentType incidentType, String incidentTypeLabel, Instant reportedAt,
			Instant lastActivityAt, @Schema(nullable = true) Priority priority,
			@Schema(nullable = true) String responsibleName) {
	}

	public static RegistryPageResponse from(RegistryPageView view) {
		return new RegistryPageResponse(view.items().stream()
				.map(item -> new RegistryItem(item.kind(), item.id(), item.code(), item.numberLabel(), item.state(),
						item.stateLabel(), item.elementLabel(), item.network(), item.elementClass(), item.incidentType(),
						item.incidentTypeLabel(), item.reportedAt(), item.lastActivityAt(), item.priority(),
						item.responsibleName()))
				.toList(), view.page(), view.size(), view.totalElements(), view.totalPages(), view.notice());
	}
}
