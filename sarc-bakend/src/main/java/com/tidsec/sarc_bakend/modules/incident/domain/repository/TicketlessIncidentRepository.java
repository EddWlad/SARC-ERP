package com.tidsec.sarc_bakend.modules.incident.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvent;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvidence;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessIncident;

/** Puerto de persistencia de las incidencias sin ticket, su historia de solo anexión y sus evidencias. */
public interface TicketlessIncidentRepository {

	TicketlessIncident save(TicketlessIncident incident);

	Optional<TicketlessIncident> findById(UUID id);

	/** La incidencia con bloqueo de escritura: serializa dos aperturas simultaneas de ticket (research R4). */
	Optional<TicketlessIncident> findByIdForUpdate(UUID id);

	Optional<TicketlessIncident> findByClientRequestId(UUID clientRequestId);

	/** Las incidencias con la hora del aviso en {@code [from, to)}, en cualquier estado: el corte se aplica despues. */
	List<TicketlessIncident> findReportedBetween(java.time.Instant from, java.time.Instant to);

	TicketlessEvent saveEvent(TicketlessEvent event);

	List<TicketlessEvent> findEvents(UUID incidentId);

	TicketlessEvidence saveEvidence(TicketlessEvidence evidence);

	List<TicketlessEvidence> findEvidence(UUID incidentId);

	Optional<TicketlessEvidence> findEvidenceById(UUID evidenceId);
}
