package com.tidsec.sarc_bakend.modules.incident.api.controller;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.tidsec.sarc_bakend.modules.incident.api.response.RegistryPageResponse;
import com.tidsec.sarc_bakend.modules.incident.application.service.IncidentRegistryQuery;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.ElementClass;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.IncidentType;
import com.tidsec.sarc_bakend.modules.incident.domain.model.reference.Priority;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticket.TicketCondition;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery.RecordFilter;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery.RegistryState;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.RegistryQuery.SortField;
import com.tidsec.sarc_bakend.shared.pagination.PageQuery;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Registro unificado de tickets e incidencias sin ticket (feature 012, contracts/incidents-registry-api.md §5). Lo
 * consultan los cinco roles; el caso de uso decide si se incluyen las anuladas.
 */
@RestController
@RequestMapping("/api/v1/incidents/registry")
class IncidentRegistryController {

	private final IncidentRegistryQuery registry;

	IncidentRegistryController(IncidentRegistryQuery registry) {
		this.registry = registry;
	}

	@GetMapping
	RegistryPageResponse list(@RequestParam(name = "record", defaultValue = "ALL") RecordFilter recordFilter,
			@RequestParam(name = "state", required = false) Set<RegistryState> state,
			@RequestParam(required = false) ElementClass elementClass,
			@RequestParam(required = false) IncidentType incidentType,
			@RequestParam(required = false) @Pattern(regexp = "^(KIA|JAC|CONECTZ|NONE)$") String network,
			@RequestParam(required = false) UUID equipmentId,
			@RequestParam(required = false) @Size(max = 100) String search,
			@RequestParam(required = false) Priority priority, @RequestParam(required = false) UUID responsibleId,
			@RequestParam(required = false) TicketCondition condition,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "REPORTED_AT") SortField sort,
			@RequestParam(required = false) Direction direction, @RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "25") @Min(1) @Max(PageQuery.MAX_SIZE) int size) {
		// Sin sentido explicito: las fechas, de la mas reciente a la mas antigua; el resto, ascendente.
		boolean descending = direction == null ? sort == SortField.REPORTED_AT || sort == SortField.LAST_ACTIVITY
				: direction == Direction.DESC;
		RegistryQuery query = new RegistryQuery(recordFilter, state, elementClass, incidentType, network, equipmentId,
				search, priority, responsibleId, condition, null, null, new RegistryQuery.Sort(sort, descending), page,
				size, false);
		return RegistryPageResponse.from(registry.list(query, from, to));
	}

	enum Direction {
		ASC, DESC
	}
}
