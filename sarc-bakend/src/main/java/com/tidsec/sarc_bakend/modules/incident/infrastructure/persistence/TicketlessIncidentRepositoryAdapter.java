package com.tidsec.sarc_bakend.modules.incident.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvent;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessEvidence;
import com.tidsec.sarc_bakend.modules.incident.domain.model.ticketless.TicketlessIncident;
import com.tidsec.sarc_bakend.modules.incident.domain.repository.TicketlessIncidentRepository;

@Component
class TicketlessIncidentRepositoryAdapter implements TicketlessIncidentRepository {

	private final TicketlessIncidentJpaRepository incidents;
	private final TicketlessEventJpaRepository events;
	private final TicketlessEvidenceJpaRepository evidence;

	TicketlessIncidentRepositoryAdapter(TicketlessIncidentJpaRepository incidents, TicketlessEventJpaRepository events,
			TicketlessEvidenceJpaRepository evidence) {
		this.incidents = incidents;
		this.events = events;
		this.evidence = evidence;
	}

	@Override
	public TicketlessIncident save(TicketlessIncident incident) {
		return incidents.saveAndFlush(incident);
	}

	@Override
	public Optional<TicketlessIncident> findById(UUID id) {
		return incidents.findById(id);
	}

	@Override
	public Optional<TicketlessIncident> findByIdForUpdate(UUID id) {
		return incidents.findForUpdateById(id);
	}

	@Override
	public Optional<TicketlessIncident> findByClientRequestId(UUID clientRequestId) {
		return incidents.findByClientRequestId(clientRequestId);
	}

	@Override
	public List<TicketlessIncident> findReportedBetween(java.time.Instant from, java.time.Instant to) {
		return incidents.findByReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAsc(from, to);
	}

	@Override
	public TicketlessEvent saveEvent(TicketlessEvent event) {
		return events.save(event);
	}

	@Override
	public List<TicketlessEvent> findEvents(UUID incidentId) {
		return events.findByIncidentIdOrderByRecordedAtAsc(incidentId);
	}

	@Override
	public TicketlessEvidence saveEvidence(TicketlessEvidence item) {
		return evidence.save(item);
	}

	@Override
	public List<TicketlessEvidence> findEvidence(UUID incidentId) {
		return evidence.findByIncidentIdOrderByUploadedAtAsc(incidentId);
	}

	@Override
	public Optional<TicketlessEvidence> findEvidenceById(UUID evidenceId) {
		return evidence.findById(evidenceId);
	}
}

interface TicketlessIncidentJpaRepository extends JpaRepository<TicketlessIncident, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<TicketlessIncident> findForUpdateById(UUID id);

	Optional<TicketlessIncident> findByClientRequestId(UUID clientRequestId);

	List<TicketlessIncident> findByReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAsc(
			java.time.Instant from, java.time.Instant to);
}

interface TicketlessEventJpaRepository extends JpaRepository<TicketlessEvent, UUID> {

	List<TicketlessEvent> findByIncidentIdOrderByRecordedAtAsc(UUID incidentId);
}

interface TicketlessEvidenceJpaRepository extends JpaRepository<TicketlessEvidence, UUID> {

	List<TicketlessEvidence> findByIncidentIdOrderByUploadedAtAsc(UUID incidentId);
}
