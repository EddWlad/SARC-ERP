package com.tidsec.sarc_bakend.modules.incident.api.controller;

import java.io.IOException;
import java.net.URI;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.tidsec.sarc_bakend.modules.incident.api.request.AnnulTicketlessRequest;
import com.tidsec.sarc_bakend.modules.incident.api.request.CorrectTicketlessRequest;
import com.tidsec.sarc_bakend.modules.incident.api.request.OpenTicketFromTicketlessRequest;
import com.tidsec.sarc_bakend.modules.incident.api.request.RegisterTicketlessRequest;
import com.tidsec.sarc_bakend.modules.incident.api.response.TicketDetailResponse;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketCreation;
import com.tidsec.sarc_bakend.modules.incident.application.service.TicketReadService;
import com.tidsec.sarc_bakend.modules.incident.application.service.TicketlessConversionService;
import com.tidsec.sarc_bakend.modules.incident.api.response.TicketlessDetailResponse;
import com.tidsec.sarc_bakend.modules.incident.application.result.TicketlessCreation;
import com.tidsec.sarc_bakend.modules.incident.application.service.EvidenceService;
import com.tidsec.sarc_bakend.modules.incident.application.service.TicketlessIncidentService;

import jakarta.validation.Valid;

/**
 * Incidencias que se guardan sin ticket (feature 012, contracts/incidents-registry-api.md): registro, corrección con
 * justificación, anulación con motivo, evidencias y consulta. La escritura es de Administrador y Analista; los
 * permisos se comprueban en los servicios.
 */
@RestController
@RequestMapping("/api/v1/incidents/ticketless")
class TicketlessIncidentController {

	private final TicketlessIncidentService service;
	private final EvidenceService evidence;
	private final TicketlessConversionService conversion;
	private final TicketReadService tickets;

	TicketlessIncidentController(TicketlessIncidentService service, EvidenceService evidence,
			TicketlessConversionService conversion, TicketReadService tickets) {
		this.service = service;
		this.evidence = evidence;
		this.conversion = conversion;
		this.tickets = tickets;
	}

	/** 201 con la incidencia registrada, o 200 con la misma si el envío se repitió. */
	@PostMapping
	ResponseEntity<TicketlessDetailResponse> register(@Valid @RequestBody RegisterTicketlessRequest request) {
		TicketlessCreation created = service.register(request.toCommand());
		TicketlessDetailResponse body = TicketlessDetailResponse.from(service.detail(created.incidentId()));
		if (!created.created()) {
			return ResponseEntity.ok(body);
		}
		return ResponseEntity.created(URI.create("/api/v1/incidents/ticketless/" + created.incidentId())).body(body);
	}

	@GetMapping("/{id}")
	TicketlessDetailResponse detail(@PathVariable UUID id) {
		return TicketlessDetailResponse.from(service.detail(id));
	}

	@PostMapping("/{id}/corrections")
	TicketlessDetailResponse correct(@PathVariable UUID id, @Valid @RequestBody CorrectTicketlessRequest request) {
		service.correct(id, request.version(), request.justification(), request.toCorrection());
		return TicketlessDetailResponse.from(service.detail(id));
	}

	@PostMapping("/{id}/annul")
	TicketlessDetailResponse annul(@PathVariable UUID id, @Valid @RequestBody AnnulTicketlessRequest request) {
		service.annul(id, request.version(), request.reason());
		return TicketlessDetailResponse.from(service.detail(id));
	}

	/** 201 con el ticket abierto, o 200 con el mismo ticket si el envio se repitio (FR-111, FR-113). */
	@PostMapping("/{id}/open-ticket")
	ResponseEntity<TicketDetailResponse> openTicket(@PathVariable UUID id,
			@Valid @RequestBody OpenTicketFromTicketlessRequest request) {
		TicketCreation opened = conversion.openTicket(request.toCommand(id));
		TicketDetailResponse body = TicketDetailResponse.from(tickets.detail(opened.ticketId()));
		if (!opened.created()) {
			return ResponseEntity.ok(body);
		}
		return ResponseEntity.created(URI.create("/api/v1/incidents/tickets/" + opened.ticketId())).body(body);
	}

	@PostMapping(path = "/{id}/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	TicketlessDetailResponse addEvidence(@PathVariable UUID id, @RequestPart("file") MultipartFile file,
			@RequestParam(required = false) String description) throws IOException {
		evidence.requireWithinLimit(file.getSize());
		evidence.addToTicketless(id, file.getBytes(), file.getOriginalFilename(), description);
		return TicketlessDetailResponse.from(service.detail(id));
	}
}
