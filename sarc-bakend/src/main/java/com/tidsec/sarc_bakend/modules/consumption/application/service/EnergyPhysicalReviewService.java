package com.tidsec.sarc_bakend.modules.consumption.application.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportRow;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.EnergySession;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.PhysicalSessionMatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionReading;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.EnergySessionRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.audit.ContentFingerprint;
import com.tidsec.sarc_bakend.shared.catalog.EquipmentReference;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.catalog.ExternalKey;
import com.tidsec.sarc_bakend.shared.error.ConflictException;

import jakarta.persistence.EntityManager;

/** Cuarentena transaccional de una lectura con candidatas fisicas de otro portal. */
@Service
class EnergyPhysicalReviewService {
	private final EnergySessionRepository sessions;
	private final EntityManager em;
	private final AuditTrail audit;
	private final Clock clock;

	EnergyPhysicalReviewService(EnergySessionRepository sessions, EntityManager em, AuditTrail audit, Clock clock) {
		this.sessions = sessions; this.em = em; this.audit = audit; this.clock = clock;
	}

	/** El caller ya tomo los bloqueos del par y de equipo/instante en esta misma transaccion. */
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean retain(ImportBatch batch, ImportRow row, EnergySession incoming, EquipmentReference equipment) {
		return retainCore(batch.getSourceScope(), row.getExternalSessionId(), batch.getId(), row.getId(), incoming,
				row.reading(), equipment, incoming == null ? "INSERT" : "UPDATE");
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public boolean retainPending(EnergySession incoming, EquipmentReference equipment) {
		return retainCore(incoming.getSourceScope(), incoming.getExternalSessionId(), incoming.getImportBatchId(), null,
				incoming, incoming.reading(), equipment, "LINK_PENDING");
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void requireNoRetainedProposal(UUID sessionId) {
		Number count = (Number) em.createNativeQuery("select count(*) from energy_physical_review "
				+ "where session_id=?1 and status in ('PENDING','DUPLICATE')")
				.setParameter(1, sessionId).getSingleResult();
		if (count.longValue() > 0) throw new ConflictException("ENERGY_PHYSICAL_REVIEW_PENDING",
				"La propuesta de esta sesión requiere resolver su coincidencia física");
	}

	/**
	 * Impide que una edicion individual eluda la cuarentena de una nueva coincidencia. El rechazo aporta cero y no
	 * cambia nada; el mensaje nombra la sesion con la que coincide y las salidas (decision de producto, 2026-12-02).
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void requireNoNewEditMatch(EnergySession incoming, SessionReading reading, EquipmentReference equipment) {
		if (equipment == null || reading.startedAt() == null || reading.connector() == null) return;
		String connector = ExternalKey.normalizeComponent(reading.connector());
		sessions.findByEquipmentAndStart(equipment.id(), reading.startedAt()).stream()
				.filter(candidate -> !candidate.getId().equals(incoming.getId())
						&& !candidate.getSourceScope().equals(incoming.getSourceScope())
						&& candidate.reading().connector() != null
						&& ExternalKey.normalizeComponent(candidate.reading().connector()).equals(connector))
				.findFirst().ifPresent(match -> {
					throw new ConflictException("ENERGY_PHYSICAL_EDIT_REQUIRES_REVIEW",
							"La edición deja el mismo equipo, conector e instante de inicio que la sesión " + match.getExternalSessionId()
									+ " de " + portalLabel(match.getSourceScope()) + ". No se aplicó ningún cambio. Si es la misma carga, "
									+ "dé de baja esta sesión; si no, corrija el equipo o las fechas. Para que otra persona revise la "
									+ "coincidencia, importe la corrección desde el portal de origen.");
				});
	}

	private static String portalLabel(String scope) {
		try {
			return scope == null || scope.isBlank() ? "una importación anterior sin instancia" : EnerlinkPortal.valueOf(scope).label();
		}
		catch (IllegalArgumentException ex) {
			return "otra instancia";
		}
	}

	private boolean retainCore(String scope, String externalId, UUID batchId, UUID rowId, EnergySession incoming,
			SessionReading reading, EquipmentReference equipment, String operation) {
		if (equipment == null || reading.connector() == null || reading.connector().isBlank()) return false;
		String connector = ExternalKey.normalizeComponent(reading.connector());
		List<PhysicalSessionMatch> candidates = sessions.findByEquipmentAndStart(equipment.id(), reading.startedAt()).stream()
				.filter(s -> !s.getSourceScope().equals(scope))
				.filter(s -> incoming == null || !s.getId().equals(incoming.getId()))
				.filter(s -> s.reading().connector() != null && !s.reading().connector().isBlank())
				.filter(s -> ExternalKey.normalizeComponent(s.reading().connector()).equals(connector))
				.map(s -> new PhysicalSessionMatch(s.getId(), s.getVersion(), s.getSourceScope(), s.getExternalSessionId(), s.reading().connector(),
						s.getStartedAt(), s.reading().endedAt(), s.reading().energyKwh(), s.getState(), s.isDeleted()))
				.toList();
		String fingerprint = fingerprint(equipment.id(), connector, reading);
		List<?> active = em.createNativeQuery("select id, reading_fingerprint, status from energy_physical_review "
				+ "where source_scope=?1 and external_session_id=?2 and status <> 'SUPERSEDED'")
				.setParameter(1, scope).setParameter(2, externalId).getResultList();
		if (!active.isEmpty()) {
			Object[] existing = (Object[]) active.getFirst();
			UUID id = (UUID) existing[0];
			if (fingerprint.equals(existing[1])) {
				if (rowId != null) occurrence(id, rowId);
				// Sin validacion completa de evidencia, incluso DISTINCT permanece retenido hasta revalidarse.
				return true;
			}
			em.createNativeQuery("update energy_physical_review set status='SUPERSEDED', updated_at=?2, version=version+1 where id=?1")
					.setParameter(1, id).setParameter(2, clock.instant()).executeUpdate();
		}
		if (candidates.isEmpty()) return false;
		UUID id = UUID.randomUUID();
		em.createNativeQuery("""
				insert into energy_physical_review(id, source_scope, external_session_id, batch_id, row_id, session_id,
				 session_version, reading_fingerprint, equipment_id, connector, started_at, ended_at, energy_kwh,
				 operation, status, created_at, updated_at, version)
				values (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,'PENDING',?15,?15,0)
				""").setParameter(1, id).setParameter(2, scope).setParameter(3, externalId)
				.setParameter(4, batchId).setParameter(5, rowId)
				.setParameter(6, incoming == null ? null : incoming.getId()).setParameter(7, incoming == null ? null : incoming.getVersion())
				.setParameter(8, fingerprint).setParameter(9, equipment.id()).setParameter(10, connector)
				.setParameter(11, reading.startedAt()).setParameter(12, reading.endedAt()).setParameter(13, reading.energyKwh())
				.setParameter(14, operation).setParameter(15, clock.instant()).executeUpdate();
		for (PhysicalSessionMatch match : candidates) {
			em.createNativeQuery("""
					insert into energy_physical_review_candidate(review_id,session_id,session_version,evidence)
					values (?1,?2,?3,jsonb_build_object('scope',cast(?4 as text),'state',cast(?5 as text),
					 'connector',cast(?6 as text),'endedAt',cast(?7 as text),'energyKwh',cast(?8 as numeric),
					 'deleted',cast(?9 as boolean),'externalSessionId',cast(?10 as text)))
					""").setParameter(1, id).setParameter(2, match.id()).setParameter(3, match.version())
					.setParameter(4, match.scope()).setParameter(5, match.state().name()).setParameter(6, match.connector())
					.setParameter(7, match.endedAt() == null ? null : match.endedAt().toString())
					.setParameter(8, match.energyKwh()).setParameter(9, match.deleted()).setParameter(10, match.externalSessionId()).executeUpdate();
		}
		if (rowId != null) occurrence(id, rowId);
		audit.record("ENERGY_PHYSICAL_REVIEW_CREATED", "ENERGY_PHYSICAL_REVIEW", id,
				java.util.Map.of("batchId", batchId.toString(), "equipmentId", equipment.id().toString()));
		return true;
	}

	private void occurrence(UUID review, UUID row) {
		em.createNativeQuery("insert into energy_physical_review_occurrence(review_id,row_id) values(?1,?2) on conflict (row_id) do nothing")
				.setParameter(1, review).setParameter(2, row).executeUpdate();
	}

	private static String fingerprint(UUID equipment, String connector, SessionReading reading) {
		StringBuilder input = new StringBuilder();
		for (Object value : new Object[] { equipment, connector, reading.startedAt(), reading.endedAt(),
				reading.energyKwh() == null ? null : reading.energyKwh().setScale(3).toPlainString() }) {
			String field = value == null ? "" : value.toString();
			input.append(value == null ? "N;" : "V" + field.length() + ":" + field + ";");
		}
		return ContentFingerprint.sha256(input.toString().getBytes(StandardCharsets.UTF_8));
	}
}
