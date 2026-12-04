package com.tidsec.sarc_bakend.modules.consumption.application.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportRow;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.EnergySession;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionReading;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionSource;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.EnergySessionRepository;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.ImportBatchRepository;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.ImportRowRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.catalog.EquipmentReference;
import com.tidsec.sarc_bakend.shared.catalog.EquipmentDirectory;
import com.tidsec.sarc_bakend.shared.catalog.ExternalKey;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.error.NotFoundException;
import com.tidsec.sarc_bakend.shared.persistence.AdvisoryLocks;
import com.tidsec.sarc_bakend.shared.pagination.PageResult;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;

import jakarta.persistence.EntityManager;

/** Lectura y resolucion versionada de la evidencia de coincidencia. */
@Service
@Transactional
public class PhysicalReviewDecisionService {
	public enum Decision { DUPLICATE, DISTINCT }
	public record Candidate(UUID sessionId, long version, String scope, String externalSessionId, String state, boolean deleted,
			String connector, Instant endedAt, BigDecimal energyKwh, boolean eligible) { }
	public record View(UUID id, long version, String status, UUID batchId, UUID rowId, UUID sessionId,
			String scope, String externalSessionId, UUID equipmentId, String equipmentName, String connector, Instant startedAt,
			Instant endedAt, BigDecimal energyKwh, String operation, List<Candidate> candidates,
			UUID originalSessionId, String reason, UUID decidedBy, Instant decidedAt) { }
	private record Review(View view, Long sessionVersion) { }

	private final JdbcTemplate jdbc;
	private final EntityManager em;
	private final ImportBatchRepository batches;
	private final ImportRowRepository rows;
	private final EnergySessionRepository sessions;
	private final EquipmentResolver resolver;
	private final EnerlinkPeriodProtection protection;
	private final ObjectProvider<ImportProcessor> processor;
	private final AuditTrail audit;
	private final CurrentActor actor;
	private final Clock clock;
	private final EquipmentDirectory directory;
	private final EnergyWritePause pause;

	PhysicalReviewDecisionService(JdbcTemplate jdbc, EntityManager em, ImportBatchRepository batches,
			ImportRowRepository rows, EnergySessionRepository sessions, EquipmentResolver resolver,
			EnerlinkPeriodProtection protection, ObjectProvider<ImportProcessor> processor, AuditTrail audit,
			CurrentActor actor, Clock clock, EquipmentDirectory directory, EnergyWritePause pause) {
		this.jdbc = jdbc; this.em = em; this.batches = batches; this.rows = rows; this.sessions = sessions;
		this.resolver = resolver; this.protection = protection; this.processor = processor; this.audit = audit;
		this.actor = actor; this.clock = clock;
		this.directory = directory;
		this.pause = pause;
	}

	@PreAuthorize(ConsumptionPermissions.EDITORS)
	@Transactional(readOnly = true)
	public View get(UUID id) { return read(id).view(); }

	@PreAuthorize(ConsumptionPermissions.EDITORS)
	@Transactional(readOnly = true)
	public PageResult<View> list(int page, int size, String status, UUID batchId) {
		if (page < 0 || size < 1 || size > 100) throw new BusinessRuleException("INVALID_PAGE", "Paginacion invalida");
		Long total = jdbc.queryForObject("select count(*) from energy_physical_review where (cast(? as text) is null or status=?) "
				+ "and (cast(? as uuid) is null or batch_id=cast(? as uuid))", Long.class, status, status, batchId, batchId);
		List<View> content = jdbc.query("select id from energy_physical_review where (cast(? as text) is null or status=?) "
				+ "and (cast(? as uuid) is null or batch_id=cast(? as uuid)) order by created_at desc,id limit ? offset ?",
				(rs, n) -> rs.getObject(1, UUID.class), status, status, batchId, batchId, size, (long) page * size)
				.stream().map(id -> read(id).view()).toList();
		long count = total == null ? 0 : total;
		return new PageResult<>(content, page, size, count, (int) Math.ceil((double) count / size));
	}

	@PreAuthorize(ConsumptionPermissions.EDITORS)
	public View refresh(UUID id, long expectedVersion) {
		pause.requireAllowed();
		Review initial = read(id);
		View item = initial.view();
		ImportRow row = item.rowId() == null ? null : rows.findByIds(item.batchId(), List.of(item.rowId())).stream().findFirst()
				.orElseThrow(() -> new ConflictException("PHYSICAL_REVIEW_STALE", "La fila de origen ya no está disponible"));
		EnergySession incoming = item.sessionId() == null ? null : sessions.findById(item.sessionId()).orElseThrow(
				() -> new ConflictException("PHYSICAL_REVIEW_STALE", "La sesión de origen ya no está disponible"));
		SessionReading reading = row != null ? row.reading() : incoming == null ? null : incoming.reading();
		if (reading == null) throw new ConflictException("PHYSICAL_REVIEW_STALE", "No se puede acreditar la lectura");
		var predecessors = batches.findPredecessors(item.batchId());
		UUID root = predecessors.isEmpty() ? item.batchId() : predecessors.getFirst().getRootId();
		List<AdvisoryLocks.Key> locks = new ArrayList<>();
		locks.add(new AdvisoryLocks.Key(AdvisoryLocks.Kind.BATCH_LINEAGE, root.toString()));
		var portal = EquipmentResolver.canonicalPortal(item.scope());
		ExternalKey pair = new ExternalKey(reading.site(), reading.charger());
		if (portal != null && pair.isComplete()) locks.add(AdvisoryLocks.portalPair(portal, pair));
		locks.add(AdvisoryLocks.externalSession(item.scope(), item.externalSessionId()));
		locks.add(AdvisoryLocks.physicalSession(item.equipmentId(), item.startedAt()));
		AdvisoryLocks.lockOrdered(em, locks);
		Review locked = read(id);
		item = locked.view();
		if (!item.status().equals("PENDING") || item.version() != expectedVersion)
			throw new ConflictException("PHYSICAL_REVIEW_STALE", "La revisión cambió; vuelva a cargarla");
		if (incoming != null) {
			em.refresh(incoming);
			if (!Objects.equals(incoming.getVersion(), locked.sessionVersion()))
				throw new ConflictException("PHYSICAL_REVIEW_STALE", "La sesión de entrada cambió; prepare una nueva propuesta");
		}
		View evidence = item;
		String connector = ExternalKey.normalizeComponent(item.connector());
		List<EnergySession> candidates = sessions.findByEquipmentAndStart(item.equipmentId(), item.startedAt()).stream()
				.filter(s -> !s.getSourceScope().equals(evidence.scope()))
				.filter(s -> incoming == null || !s.getId().equals(incoming.getId()))
				.filter(s -> s.reading().connector() != null && ExternalKey.normalizeComponent(s.reading().connector()).equals(connector))
				.toList();
		jdbc.update("""
				insert into energy_physical_review_candidate_history
				(review_id,review_version,session_id,session_version,evidence,superseded_at)
				select review_id,?,session_id,session_version,evidence,? from energy_physical_review_candidate where review_id=?
				""", expectedVersion, clock.instant().atOffset(java.time.ZoneOffset.UTC), id);
		jdbc.update("delete from energy_physical_review_candidate where review_id=?", id);
		for (EnergySession candidate : candidates) {
			SessionReading value = candidate.reading();
			jdbc.update("""
					insert into energy_physical_review_candidate(review_id,session_id,session_version,evidence)
					values (?,?,?,jsonb_build_object('scope',cast(? as text),'state',cast(? as text),
					 'connector',cast(? as text),'endedAt',cast(? as text),'energyKwh',cast(? as numeric),
					 'deleted',cast(? as boolean),'externalSessionId',cast(? as text)))
					""", id, candidate.getId(), candidate.getVersion(), candidate.getSourceScope(), candidate.getState().name(),
					value.connector(), value.endedAt() == null ? null : value.endedAt().toString(), value.energyKwh(),
					candidate.isDeleted(), candidate.getExternalSessionId());
		}
		int updated = jdbc.update("update energy_physical_review set version=version+1, updated_at=? where id=? and version=? and status='PENDING'",
				clock.instant().atOffset(java.time.ZoneOffset.UTC), id, expectedVersion);
		if (updated != 1) throw new ConflictException("CONCURRENT_MODIFICATION", "La revisión cambió");
		audit.record("ENERGY_PHYSICAL_REVIEW_REFRESHED", "ENERGY_PHYSICAL_REVIEW", id,
				Map.of("candidates", Integer.toString(candidates.size())));
		pause.requireAllowed();
		return read(id).view();
	}

	@PreAuthorize(ConsumptionPermissions.EDITORS)
	public View decide(UUID id, long expectedVersion, Decision decision, String reason, UUID originalSessionId) {
		pause.requireAllowed();
		String justification = reason == null ? "" : reason.strip();
		if (decision == null || justification.isEmpty() || justification.length() > 500)
			throw new BusinessRuleException("PHYSICAL_REVIEW_REASON_REQUIRED", "Indique una justificación de 1 a 500 caracteres");
		Review initial = read(id);
		View item = initial.view();
		ImportBatch batch = batches.findById(item.batchId()).orElseThrow();
		ImportRow row = item.rowId() == null ? null : rows.findByIds(item.batchId(), List.of(item.rowId())).stream().findFirst()
				.orElseThrow(() -> new ConflictException("PHYSICAL_REVIEW_STALE", "La fila de origen ya no está disponible"));
		EnergySession incoming = item.sessionId() == null ? null : sessions.findById(item.sessionId()).orElseThrow(
				() -> new ConflictException("PHYSICAL_REVIEW_STALE", "La sesión de origen ya no está disponible"));
		SessionReading reading = row != null ? row.reading() : incoming == null ? null : incoming.reading();
		if (reading == null) throw new ConflictException("PHYSICAL_REVIEW_STALE", "No se puede acreditar la lectura");
		var predecessors = batches.findPredecessors(item.batchId());
		UUID root = predecessors.isEmpty() ? item.batchId() : predecessors.getFirst().getRootId();
		List<AdvisoryLocks.Key> locks = new ArrayList<>();
		locks.add(new AdvisoryLocks.Key(AdvisoryLocks.Kind.BATCH_LINEAGE, root.toString()));
		var portal = EquipmentResolver.canonicalPortal(item.scope());
		ExternalKey pair = new ExternalKey(reading.site(), reading.charger());
		if (portal != null && pair.isComplete()) locks.add(AdvisoryLocks.portalPair(portal, pair));
		locks.add(AdvisoryLocks.externalSession(item.scope(), item.externalSessionId()));
		locks.add(AdvisoryLocks.physicalSession(item.equipmentId(), item.startedAt()));
		AdvisoryLocks.lockOrdered(em, locks);
		Review locked = read(id);
		item = locked.view();
		if (!item.status().equals("PENDING")) {
			if (item.version() == expectedVersion + 1 && item.status().equals(decision.name())
					&& Objects.equals(item.reason(), justification) && Objects.equals(item.originalSessionId(), originalSessionId)) return item;
			throw new ConflictException("PHYSICAL_REVIEW_STALE", "La revisión ya cambió; recargue la evidencia");
		}
		if (item.version() != expectedVersion) throw new ConflictException("CONCURRENT_MODIFICATION", "La revisión cambió");
		if (incoming != null) {
			em.refresh(incoming);
			if (!Objects.equals(incoming.getVersion(), locked.sessionVersion()))
				throw new ConflictException("PHYSICAL_REVIEW_STALE", "La sesión de entrada cambió");
		}
		Map<UUID, Long> observed = item.candidates().stream().collect(Collectors.toMap(Candidate::sessionId, Candidate::version));
		String normalized = ExternalKey.normalizeComponent(item.connector());
		View evidence = item;
		Map<UUID, Long> current = sessions.findByEquipmentAndStart(item.equipmentId(), item.startedAt()).stream()
				.filter(s -> !s.getSourceScope().equals(evidence.scope()))
				.filter(s -> incoming == null || !s.getId().equals(incoming.getId()))
				.filter(s -> s.reading().connector() != null && ExternalKey.normalizeComponent(s.reading().connector()).equals(normalized))
				.collect(Collectors.toMap(EnergySession::getId, EnergySession::getVersion));
		if (!current.equals(observed)) throw new ConflictException("PHYSICAL_REVIEW_STALE", "Las candidatas cambiaron; revise nuevamente");
		if (observed.isEmpty()) throw new ConflictException("PHYSICAL_REVIEW_INSUFFICIENT_EVIDENCE",
				"No hay candidatas vigentes; conserve la revisión pendiente");
		if (decision == Decision.DUPLICATE && (originalSessionId == null || !observed.containsKey(originalSessionId)))
			throw new BusinessRuleException("PHYSICAL_REVIEW_ORIGINAL_REQUIRED", "Seleccione una candidata vigente como original");
		if (decision == Decision.DISTINCT && originalSessionId != null)
			throw new BusinessRuleException("PHYSICAL_REVIEW_ORIGINAL_INVALID", "Una distinción no elige sesión original");
		if (decision == Decision.DISTINCT && row != null) protection.evaluate(batch.getId()).requireAllowed();
		int updated = jdbc.update("update energy_physical_review set status=?, original_session_id=?, decision_reason=?, "
				+ "decided_by=?, decided_at=?, updated_at=?, version=version+1 where id=? and version=? and status='PENDING'",
				decision.name(), originalSessionId, justification, actor.id().orElseThrow(),
				clock.instant().atOffset(java.time.ZoneOffset.UTC), clock.instant().atOffset(java.time.ZoneOffset.UTC), id, expectedVersion);
		if (updated != 1) throw new ConflictException("CONCURRENT_MODIFICATION", "La revisión cambió");
		if (decision == Decision.DISTINCT) {
			if (row != null) {
				EnergySession currentIncoming = sessions.findByKey(SessionSource.ENERLINK, item.scope(), item.externalSessionId()).orElse(null);
				if (!Objects.equals(currentIncoming == null ? null : currentIncoming.getId(), item.sessionId()))
					throw new ConflictException("PHYSICAL_REVIEW_STALE", "La sesión de entrada cambió");
				processor.getObject().applyReviewed(batch, row, currentIncoming, item.equipmentId());
			} else {
				var lookup = EquipmentResolver.lookupOf(incoming);
				var match = resolver.resolve(SessionSource.ENERLINK, incoming.getSourceScope(), List.of(lookup)).get(lookup);
				EquipmentReference equipment = match == null ? null : match.equipment();
				if (equipment == null || !equipment.id().equals(item.equipmentId()))
					throw new ConflictException("ENERLINK_IDENTITY_CHANGED", "La asociación del equipo cambió");
				incoming.link(equipment);
				sessions.save(incoming);
				audit.record("ENERGY_SESSION_LINKED", EnergySession.AUDIT_ENTITY_TYPE, incoming.getId(),
						EquipmentResolver.linkDetails(incoming, "PHYSICAL_REVIEW"));
			}
		}
		audit.record("ENERGY_PHYSICAL_REVIEW_DECIDED", "ENERGY_PHYSICAL_REVIEW", id,
				Map.of("decision", decision.name(), "reason", justification));
		pause.requireAllowed();
		return read(id).view();
	}

	private Review read(UUID id) {
		try {
			return jdbc.queryForObject("select * from energy_physical_review where id=?", (rs, n) -> {
				List<Candidate> candidates = jdbc.query("""
						select session_id,session_version,evidence->>'scope' scope,evidence->>'externalSessionId' external_id,evidence->>'state' state,
						evidence->>'connector' connector,evidence->>'endedAt' ended_at,
						(evidence->>'energyKwh')::numeric energy_kwh,(evidence->>'deleted')::boolean deleted
						from energy_physical_review_candidate where review_id=? order by session_id
						""", (cr, cn) -> {
					String state = cr.getString("state"); boolean deleted = cr.getBoolean("deleted");
					String ended = cr.getString("ended_at");
					return new Candidate(cr.getObject("session_id", UUID.class), cr.getLong("session_version"),
							cr.getString("scope"), cr.getString("external_id"), state, deleted, cr.getString("connector"),
							ended == null ? null : Instant.parse(ended), cr.getBigDecimal("energy_kwh"), !deleted && "VALIDATED".equals(state));
				}, id);
				UUID equipmentId = rs.getObject("equipment_id", UUID.class);
				EquipmentReference equipment = directory.findByIds(List.of(equipmentId)).get(equipmentId);
				View view = new View(id, rs.getLong("version"), rs.getString("status"), rs.getObject("batch_id", UUID.class),
						rs.getObject("row_id", UUID.class), rs.getObject("session_id", UUID.class), rs.getString("source_scope"),
						rs.getString("external_session_id"), equipmentId, equipment == null ? equipmentId.toString() : equipment.name(), rs.getString("connector"),
						instant(rs, "started_at"), instant(rs, "ended_at"), rs.getBigDecimal("energy_kwh"), rs.getString("operation"),
						candidates, rs.getObject("original_session_id", UUID.class), rs.getString("decision_reason"),
						rs.getObject("decided_by", UUID.class), instant(rs, "decided_at"));
				return new Review(view, rs.getObject("session_version", Long.class));
			}, id);
		} catch (EmptyResultDataAccessException ex) {
			throw new NotFoundException("PHYSICAL_REVIEW_NOT_FOUND", "La revisión no existe");
		}
	}
	private static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
		OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
		return value == null ? null : value.toInstant();
	}
}
