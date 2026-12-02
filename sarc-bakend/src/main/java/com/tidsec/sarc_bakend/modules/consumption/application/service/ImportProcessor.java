package com.tidsec.sarc_bakend.modules.consumption.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.tidsec.sarc_bakend.modules.consumption.application.port.EquipmentLookup;
import com.tidsec.sarc_bakend.modules.consumption.application.port.ParsedSession;
import com.tidsec.sarc_bakend.modules.consumption.application.port.SessionReportParser;
import com.tidsec.sarc_bakend.modules.consumption.application.service.EquipmentResolver.Resolution;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportRow;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.RowClassification;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.RowCounts;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.RowOutcome;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.EnergySession;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.LinkIssue;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionReading;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionSource;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionState;
import com.tidsec.sarc_bakend.modules.consumption.domain.policy.PreferredSourcePolicy;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.EnergySessionRepository;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.ImportBatchRepository;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.ImportRowRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.catalog.EquipmentReference;
import com.tidsec.sarc_bakend.shared.catalog.ExternalKey;
import com.tidsec.sarc_bakend.shared.persistence.AdvisoryLocks;
import jakarta.persistence.EntityManager;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.NotFoundException;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportFailure;
import com.tidsec.sarc_bakend.shared.importing.batch.RowIssue;
import com.tidsec.sarc_bakend.shared.importing.reading.TabularRow;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.time.OperatingZone;

/**
 * Trabajo en segundo plano de un lote (TRD 09.1): interpretar y clasificar para la vista previa, y
 * luego incorporar las filas aprobadas en tramos transaccionales. Cada fila registra su resultado en
 * la misma transaccion que escribe la sesion; por eso reanudar un lote interrumpido continua donde
 * quedo y nunca duplica sesiones (ademas de la clave unica por fuente).
 */
@Service
class ImportProcessor {

	private static final Logger log = LoggerFactory.getLogger(ImportProcessor.class);
	static final int CHUNK_SIZE = 500;

	private final Map<SessionSource, SessionReportParser> parsers;
	private final EquipmentResolver resolver;
	private final ImportBatchRepository batches;
	private final ImportRowRepository rows;
	private final EnergySessionRepository sessions;
	private final AuditTrail audit;
	private final TransactionTemplate transactions;
	private final OperatingZone zone;
	private final CurrentActor currentActor;
	private final Clock clock;
	private final EntityManager entityManager;
	private final EnerlinkPeriodProtection protection;
	private final EnergyPhysicalReviewService physicalReviews;
	private final EnergyWritePause pause;

	ImportProcessor(List<SessionReportParser> parsers, EquipmentResolver resolver, ImportBatchRepository batches,
			ImportRowRepository rows, EnergySessionRepository sessions, AuditTrail audit,
			TransactionTemplate transactions, OperatingZone zone, CurrentActor currentActor, Clock clock,
			EntityManager entityManager, EnerlinkPeriodProtection protection, EnergyPhysicalReviewService physicalReviews,
			EnergyWritePause pause) {
		this.parsers = new EnumMap<>(parsers.stream()
				.collect(Collectors.toMap(SessionReportParser::source, Function.identity())));
		this.resolver = resolver;
		this.batches = batches;
		this.rows = rows;
		this.sessions = sessions;
		this.audit = audit;
		this.transactions = transactions;
		this.zone = zone;
		this.currentActor = currentActor;
		this.clock = clock;
		this.entityManager = entityManager;
		this.protection = protection;
		this.physicalReviews = physicalReviews;
		this.pause = pause;
	}

	/** Interpreta el original y deja la vista previa lista; si no se puede leer, el lote queda fallido. */
	void prepare(UUID batchId, Supplier<List<TabularRow>> original) {
		try {
			pause.requireAllowed();
			List<TabularRow> tabular = original.get();
			transactions.executeWithoutResult(status -> {
				pause.requireAllowed();
				classify(batchId, tabular);
				pause.requireAllowed();
			});
		}
		catch (RuntimeException ex) {
			fail(batchId, ex);
		}
	}

	/** Incorpora las filas aplicables por tramos y cierra el lote. */
	void apply(UUID batchId) {
		try {
			pause.requireAllowed();
			protection.evaluate(batchId).requireAllowed();
			while (Boolean.TRUE.equals(transactions.execute(status -> applyNextChunk(batchId)))) {
				// Cada vuelta confirma un tramo; se repite hasta que no quedan filas por incorporar.
			}
			transactions.executeWithoutResult(status -> { pause.requireAllowed(); complete(batchId); });
		}
		catch (RuntimeException ex) {
			fail(batchId, ex);
		}
	}

	private void classify(UUID batchId, List<TabularRow> tabular) {
		ImportBatch batch = load(batchId);
		List<ParsedSession> parsed = parser(batch.getSource()).parse(tabular);
		if (parsed.isEmpty()) {
			throw new BusinessRuleException("IMPORT_NO_ROWS", "El archivo no tiene filas de sesiones");
		}
		List<ParsedSession> valid = parsed.stream().filter(ParsedSession::isValid).toList();
		Map<EquipmentLookup, Resolution> equipment = resolver.resolve(batch.getSource(), batch.getSourceScope(),
				valid.stream().map(ParsedSession::lookup).distinct().toList());
		Map<String, EnergySession> existing = sessions.findByKeys(batch.getSource(), batch.getSourceScope(),
				valid.stream().map(ParsedSession::externalSessionId).distinct().toList()).stream()
				.collect(Collectors.toMap(EnergySession::getExternalSessionId, Function.identity()));
		Map<PhysicalKey, List<EnergySession>> physicalCandidates = batch.getSource() == SessionSource.ENERLINK
				? previewCandidates(valid, equipment) : Map.of();

		Set<String> seen = new HashSet<>();
		Set<Integer> terminalInLineage = rows.findTerminalRowNumbers(batches.findPredecessors(batchId).stream()
				.map(com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession::getPredecessorId)
				.toList());
		List<ImportRow> allClassified = parsed.stream().map(row -> {
			ImportRow classifiedRow = classifyRow(batch, row, equipment, existing, seen, physicalCandidates);
			classifiedRow.recordDeclaredStartDate(row.declaredStartDate());
			return classifiedRow;
		}).toList();
		List<ImportRow> classified = allClassified.stream().filter(row -> !terminalInLineage.contains(row.getRowNumber())).toList();
		rows.insertAll(classified);
		RowCounts counts = RowCounts.of(classified.stream().map(ImportRow::getClassification).toList());
		batch.previewReady(counts);
		batch.recordEnergyReviewRows((int) classified.stream().filter(r -> r.getEnergyKwh() != null
				&& r.getEnergyKwh().compareTo(new java.math.BigDecimal("1000")) > 0).count());
		ImportBatch savedBatch = batches.save(batch);
		protection.recordPreview(savedBatch, parsed);
		audit.record("ENERGY_IMPORT_PREVIEW_READY", ImportBatch.AUDIT_ENTITY_TYPE, batchId, Map.of(
				"rows", String.valueOf(counts.total()),
				"new", String.valueOf(counts.newRows()),
				"modified", String.valueOf(counts.modified()),
				"invalid", String.valueOf(counts.invalid()),
				"pendingLink", String.valueOf(counts.pendingLink()),
				"linkable", String.valueOf(counts.linkable())));
	}

	private ImportRow classifyRow(ImportBatch batch, ParsedSession parsed,
			Map<EquipmentLookup, Resolution> equipment, Map<String, EnergySession> existing, Set<String> seen,
			Map<PhysicalKey, List<EnergySession>> physicalCandidates) {
		if (!parsed.isValid()) {
			return ImportRow.invalid(batch.getId(), parsed.rowNumber(), parsed.externalSessionId(), parsed.issues());
		}
		String id = parsed.externalSessionId();
		Resolution resolution = equipment.get(parsed.lookup());
		EquipmentReference found = resolution.equipment();
		List<RowIssue> issues = new ArrayList<>(parsed.issues());
		if (!seen.add(id)) {
			issues.add(new RowIssue("DUPLICATED_IN_BATCH", "La sesion " + id + " ya aparece antes en este lote"));
			return ImportRow.classified(batch.getId(), parsed.rowNumber(), id, parsed.reading(), found,
					RowClassification.DUPLICATE, false, null, null, issues);
		}
		EnergySession current = existing.get(id);
		RowClassification classification;
		if (current != null && current.isDeleted()) {
			// FR-015: la identidad se respeta y la baja no se reactiva ni se corrige desde un archivo.
			classification = RowClassification.DELETED;
			issues.add(new RowIssue("SESSION_DELETED", "La sesion " + id
					+ " fue dada de baja; la reimportacion no la reactiva ni la modifica"));
		}
		else if (current != null && current.changesCharger(parsed.reading())) {
			classification = RowClassification.EQUIPMENT_CHANGED;
			issues.add(new RowIssue("SESSION_EQUIPMENT_CHANGED", "La sesion estaba en "
					+ chargerOf(batch.getSource(), current.reading()) + " y ahora llega en "
					+ chargerOf(batch.getSource(), parsed.reading())
					+ (found == null ? ", que no esta identificado en el inventario" : "")
					+ ". Reasignela solo si es la misma carga mal registrada; aprobar no basta"));
		}
		else if (current != null) {
			classification = classifyExisting(current, parsed.reading(), found);
			if (classification == RowClassification.MODIFIED) {
				issues.add(new RowIssue("SESSION_CHANGED",
						"Los datos difieren de los ya importados; apruebe para corregir (se conserva la version anterior)"));
				removedValue(current.reading(), parsed.reading()).ifPresent(issues::add);
			}
		}
		else if (found == null) {
			classification = RowClassification.PENDING_LINK;
			issues.add(unidentified(batch.getSource(), parsed, resolution.issue()));
		}
		else {
			classification = RowClassification.NEW;
		}
		if (found != null && classification.writesSession() && parsed.reading().connector() != null
				&& physicalCandidates.getOrDefault(new PhysicalKey(found.id(), parsed.reading().startedAt()), List.of()).stream()
						.anyMatch(candidate -> !candidate.getSourceScope().equals(batch.getSourceScope())
								&& (current == null || !candidate.getId().equals(current.getId()))
								&& candidate.reading().connector() != null
								&& ExternalKey.normalizeComponent(candidate.reading().connector())
										.equals(ExternalKey.normalizeComponent(parsed.reading().connector())))) {
			issues.add(new RowIssue("POSSIBLE_PHYSICAL_MATCH", "Posible coincidencia física con otra instancia; se verificará al confirmar"));
		}
		boolean nonPreferred = classification.writesSession() && found != null
				&& !PreferredSourcePolicy.isPreferred(batch.getSource(), found.network(), found.type());
		if (nonPreferred) {
			issues.add(new RowIssue("SOURCE_NOT_PREFERRED", "La fuente preferente de este equipo es "
					+ PreferredSourcePolicy.preferredFor(found.network(), found.type())
					+ "; apruebe solo si esta sesion no la reporta tambien esa plataforma"));
		}
		return ImportRow.classified(batch.getId(), parsed.rowNumber(), id, parsed.reading(), found, classification,
				nonPreferred, current == null ? null : current.getId(), current == null ? null : current.getRevision(),
				issues);
	}

	private record PhysicalKey(UUID equipmentId, Instant startedAt) { }

	/** La vista previa es indicativa; consulta las claves por tramos para evitar una consulta por fila. */
	private Map<PhysicalKey, List<EnergySession>> previewCandidates(List<ParsedSession> valid,
			Map<EquipmentLookup, Resolution> equipment) {
		List<PhysicalKey> keys = valid.stream().filter(row -> row.reading().startedAt() != null && row.reading().connector() != null)
				.map(row -> {
					Resolution resolution = equipment.get(row.lookup());
					return resolution == null || resolution.equipment() == null ? null
							: new PhysicalKey(resolution.equipment().id(), row.reading().startedAt());
				}).filter(Objects::nonNull).distinct().toList();
		return loadPhysicalCandidates(keys);
	}

	private Map<PhysicalKey, List<EnergySession>> loadPhysicalCandidates(List<PhysicalKey> keys) {
		Map<PhysicalKey, List<EnergySession>> result = new HashMap<>();
		for (int start = 0; start < keys.size(); start += CHUNK_SIZE) {
			List<PhysicalKey> chunk = keys.subList(start, Math.min(start + CHUNK_SIZE, keys.size()));
			StringBuilder sql = new StringBuilder("select s.* from energy_session s join (values ");
			for (int i = 0; i < chunk.size(); i++) {
				if (i > 0) sql.append(',');
				sql.append("(cast(?").append(i * 2 + 1).append(" as uuid),cast(?")
						.append(i * 2 + 2).append(" as timestamptz))");
			}
			sql.append(") as wanted(equipment_id,started_at) on s.equipment_id=wanted.equipment_id ")
					.append("and s.started_at=wanted.started_at where s.source='ENERLINK'");
			var query = entityManager.createNativeQuery(sql.toString(), EnergySession.class);
			for (int i = 0; i < chunk.size(); i++) {
				query.setParameter(i * 2 + 1, chunk.get(i).equipmentId());
				query.setParameter(i * 2 + 2, chunk.get(i).startedAt().atOffset(ZoneOffset.UTC));
			}
			for (Object value : query.getResultList()) {
				EnergySession session = (EnergySession) value;
				result.computeIfAbsent(new PhysicalKey(session.getEquipmentId(), session.getStartedAt()), ignored -> new ArrayList<>()).add(session);
			}
		}
		return result;
	}

	private static RowClassification classifyExisting(EnergySession current, SessionReading reading,
			EquipmentReference found) {
		if (!current.hasSameReading(reading)) {
			return RowClassification.MODIFIED;
		}
		return current.getState() == SessionState.PENDING_LINK && found != null ? RowClassification.LINKABLE
				: RowClassification.IDENTICAL;
	}

	/** Quitar un dato conocido debe verse al revisar: nunca se pierde en silencio (FR-016). */
	private static Optional<RowIssue> removedValue(SessionReading current, SessionReading incoming) {
		List<String> removed = new ArrayList<>();
		if (current.energyKwh() != null && incoming.energyKwh() == null) {
			removed.add("energia");
		}
		if (current.endedAt() != null && incoming.endedAt() == null) {
			removed.add("termino");
		}
		return removed.isEmpty() ? Optional.empty()
				: Optional.of(new RowIssue("SESSION_VALUE_REMOVED",
						"La reimportacion quita datos conocidos: " + String.join(" y ", removed)));
	}

	/** Como identifica la fuente al cargador: serie en Wallbox, ACTIVO / CARGADOR en Enerlink. */
	private static String chargerOf(SessionSource source, SessionReading reading) {
		return switch (source) {
			case WALLBOX -> "la serie " + Objects.requireNonNullElse(reading.serial(), "(vacia)");
			case ENERLINK -> Objects.requireNonNullElse(reading.site(), "(sin activo)") + " / "
					+ Objects.requireNonNullElse(reading.charger(), "(sin cargador)");
		};
	}

	private static RowIssue unidentified(SessionSource source, ParsedSession parsed, LinkIssue issue) {
		if (issue != null) {
			return new RowIssue(issue.name(), issue.label() + ": " + chargerOf(source, parsed.reading())
					+ "; quedara pendiente de vincular");
		}
		String serial = parsed.lookup() instanceof EquipmentLookup.BySerial bySerial ? bySerial.serial() : "";
		return new RowIssue("EQUIPMENT_NOT_IDENTIFIED", "No hay en el inventario un equipo con la serie " + serial
				+ " ni una identidad " + source + " verificada con ese valor");
	}

	private boolean applyNextChunk(UUID batchId) {
		pause.requireAllowed();
		ImportBatch batch = load(batchId);
		if (batch.getSource() == SessionSource.ENERLINK) {
			var ancestors = batches.findPredecessors(batchId);
			UUID root = ancestors.isEmpty() ? batchId : ancestors.getFirst().getRootId();
			AdvisoryLocks.lockOrdered(entityManager, List.of(new AdvisoryLocks.Key(AdvisoryLocks.Kind.BATCH_LINEAGE, root.toString())));
			entityManager.refresh(batch);
			if (!batches.findCurrentBatchId(batchId).equals(batchId)) {
				throw new com.tidsec.sarc_bakend.shared.error.ConflictException("IMPORT_BATCH_SUPERSEDED", "El lote fue sustituido");
			}
			if (EquipmentResolver.canonicalPortal(batch.getSourceScope()) == null) {
				throw new com.tidsec.sarc_bakend.shared.error.ConflictException("IMPORT_PREVIEW_REQUIRED", "Seleccione un portal y revise el lote");
			}
		}
		List<ImportRow> next = rows.nextToApply(batchId, CHUNK_SIZE);
		if (next.isEmpty()) {
			return false;
		}
		var portal = batch.getSource() == SessionSource.ENERLINK ? EquipmentResolver.canonicalPortal(batch.getSourceScope()) : null;
		if (portal != null) {
			var pairs = next.stream().map(ImportRow::reading).map(reading -> new ExternalKey(reading.site(), reading.charger()))
					.filter(ExternalKey::isComplete).map(pair -> AdvisoryLocks.portalPair(portal, pair)).toList();
			AdvisoryLocks.lockOrdered(entityManager, pairs);
		}
		Map<EquipmentLookup, Resolution> resolved = resolveAgain(batch, next);
		if (portal != null) {
			List<AdvisoryLocks.Key> sessionLocks = new ArrayList<>();
			for (ImportRow row : next) {
				sessionLocks.add(AdvisoryLocks.externalSession(batch.getSourceScope(), row.getExternalSessionId()));
				Resolution resolution = resolutionAtApply(batch, row, resolved);
				if (resolution.equipment() != null && row.reading().connector() != null) {
					sessionLocks.add(AdvisoryLocks.physicalSession(resolution.equipment().id(), row.reading().startedAt()));
				}
			}
			AdvisoryLocks.lockOrdered(entityManager, sessionLocks);
		}
		Map<String, EnergySession> current = sessions.findByKeys(batch.getSource(), batch.getSourceScope(),
				next.stream().map(ImportRow::getExternalSessionId).toList()).stream()
				.collect(Collectors.toMap(EnergySession::getExternalSessionId, Function.identity()));
		Map<PhysicalKey, List<EnergySession>> candidates = Map.of();
		Set<String> activeReviews = Set.of();
		if (portal != null) {
			List<PhysicalKey> keys = next.stream().map(row -> {
				EquipmentReference equipment = resolutionAtApply(batch, row, resolved).equipment();
				return equipment == null || row.reading().connector() == null || row.reading().startedAt() == null ? null
						: new PhysicalKey(equipment.id(), row.reading().startedAt());
			}).filter(Objects::nonNull).distinct().toList();
			candidates = loadPhysicalCandidates(keys);
			activeReviews = activePhysicalReviews(batch.getSourceScope(), next);
		}
		UUID actorId = currentActor.id().orElse(null);
		for (ImportRow row : next) {
			EnergySession incoming = current.get(row.getExternalSessionId());
			Resolution resolution = resolutionAtApply(batch, row, resolved);
			boolean needsPhysicalCheck = portal != null && (incoming == null || (!incoming.isDeleted()
					&& (row.getClassification() == RowClassification.LINKABLE || !incoming.hasSameReading(row.reading()))));
			boolean hasCandidate = resolution.equipment() != null && row.reading().connector() != null
					&& candidates.getOrDefault(new PhysicalKey(resolution.equipment().id(), row.reading().startedAt()), List.of()).stream()
							.anyMatch(s -> !s.getSourceScope().equals(batch.getSourceScope())
									&& s.reading().connector() != null
									&& ExternalKey.normalizeComponent(s.reading().connector())
											.equals(ExternalKey.normalizeComponent(row.reading().connector())));
			boolean needsReviewLookup = activeReviews.contains(row.getExternalSessionId()) || hasCandidate;
			Outcome outcome = needsPhysicalCheck && needsReviewLookup && physicalReviews.retain(batch, row, incoming, resolution.equipment())
					? Outcome.skipped("Posible coincidencia física pendiente de revisión")
					: applyRow(batch, row, incoming, resolution, actorId);
			row.recordOutcome(outcome.result(), outcome.detail());
		}
		pause.requireAllowed();
		return true;
	}

	/** Se consulta despues de adquirir todas las claves del tramo, antes de escribir ninguna sesion. */
	private Set<String> activePhysicalReviews(String scope, List<ImportRow> next) {
		List<String> ids = next.stream().map(ImportRow::getExternalSessionId).distinct().toList();
		if (ids.isEmpty()) return Set.of();
		StringBuilder sql = new StringBuilder("select external_session_id from energy_physical_review "
				+ "where source_scope=?1 and status <> 'SUPERSEDED' and external_session_id in (");
		for (int i = 0; i < ids.size(); i++) {
			if (i > 0) sql.append(',');
			sql.append('?').append(i + 2);
		}
		sql.append(')');
		var query = entityManager.createNativeQuery(sql.toString()).setParameter(1, scope);
		for (int i = 0; i < ids.size(); i++) query.setParameter(i + 2, ids.get(i));
		Set<String> result = new HashSet<>();
		for (Object id : query.getResultList()) result.add((String) id);
		return result;
	}

	/** El inventario puede cambiar tras la vista previa: Enerlink revalida sus pares al aplicar (FR-005). */
	private Map<EquipmentLookup, Resolution> resolveAgain(ImportBatch batch, List<ImportRow> rows) {
		if (batch.getSource() != SessionSource.ENERLINK) {
			return Map.of();
		}
		return resolver.resolve(batch.getSource(), batch.getSourceScope(), rows.stream()
				.map(row -> EquipmentResolver.lookupOf(batch.getSource(), row.reading())).distinct().toList());
	}

	/** Un equipo revisado que dejo de ser la coincidencia unica no se aplica; la sesion queda pendiente. */
	private static Resolution resolutionAtApply(ImportBatch batch, ImportRow row,
			Map<EquipmentLookup, Resolution> resolved) {
		if (batch.getSource() != SessionSource.ENERLINK) {
			return new Resolution(row.equipment(), null);
		}
		Resolution now = resolved.get(EquipmentResolver.lookupOf(batch.getSource(), row.reading()));
		EquipmentReference reviewed = row.equipment();
		boolean stale = reviewed != null && (now.equipment() == null || !reviewed.id().equals(now.equipment().id()));
		return stale ? new Resolution(null, now.issue()) : now;
	}

	private record Outcome(RowOutcome result, String detail) {

		static Outcome of(RowOutcome result) {
			return new Outcome(result, null);
		}

		static Outcome skipped(String detail) {
			return new Outcome(RowOutcome.SKIPPED, detail);
		}
	}

	private Outcome applyRow(ImportBatch batch, ImportRow row, EnergySession session, Resolution resolution,
			UUID actorId) {
		if (session == null) {
			EnergySession created = EnergySession.record(batch.getSource(), batch.getSourceScope(),
					row.getExternalSessionId(), row.reading(), resolution.equipment(), row.isApproved(), row.isTest(),
					batch.getId(), zone);
			created.markUnlinkable(resolution.issue());
			sessions.save(created);
			return new Outcome(RowOutcome.INSERTED, row.equipment() != null && resolution.equipment() == null
					? "El inventario cambio despues de la vista previa; la sesion queda pendiente de vincular" : null);
		}
		if (session.isDeleted()) {
			// Dada de baja despues de la vista previa o en un lote antiguo: nunca se reactiva.
			return Outcome.skipped("La sesion esta dada de baja; la reimportacion no la reactiva");
		}
		if (row.getExistingSessionRevision() != null && row.getExistingSessionRevision() != session.getRevision()) {
			// La decision se tomo sobre otra version: aplicarla seria corregir algo que nadie reviso.
			return Outcome.skipped("La sesion cambio despues de la vista previa; vuelva a cargar el archivo para revisarla");
		}
		if (row.getClassification() == RowClassification.LINKABLE) {
			return linkPending(batch, row, session, resolution);
		}
		if (session.hasSameReading(row.reading())) {
			return Outcome.of(RowOutcome.UNCHANGED);
		}
		if (row.getClassification() == RowClassification.EQUIPMENT_CHANGED) {
			sessions.saveRevision(session.reassign(row.reading(), resolution.equipment(), row.isApproved(),
					batch.getId(), zone, actorId, clock.instant()));
			session.markUnlinkable(resolution.issue());
			if (row.isTest()) {
				session.markTest(true);
			}
			return Outcome.of(RowOutcome.REASSIGNED);
		}
		if (row.getClassification() != RowClassification.MODIFIED || !row.isApproved()) {
			// Otra importacion trajo la sesion despues de la vista previa: no se corrige sin aprobacion.
			return Outcome.skipped("La sesion ya existe con otros datos; no se corrige sin una aprobacion explicita");
		}
		if (session.changesCharger(row.reading())) {
			return Outcome.skipped("La correccion cambia el cargador de la sesion; debe reasignarse");
		}
		sessions.saveRevision(session.correct(row.reading(), batch.getId(), zone, actorId, clock.instant()));
		if (session.getEquipmentId() == null) {
			linkOrKeepPending(batch, row, session, resolution);
		}
		if (row.isTest()) {
			session.markTest(true);
		}
		return Outcome.of(RowOutcome.CORRECTED);
	}

	/** Tras una decision DISTINCT, con evidencia y bloqueos ya revalidados por el servicio de revision. */
	void applyReviewed(ImportBatch batch, ImportRow row, EnergySession incoming, UUID equipmentId) {
		var lookup = EquipmentResolver.lookupOf(batch.getSource(), row.reading());
		Resolution resolution = resolver.resolve(batch.getSource(), batch.getSourceScope(), List.of(lookup)).get(lookup);
		if (resolution == null || resolution.equipment() == null || !resolution.equipment().id().equals(equipmentId)) {
			throw new com.tidsec.sarc_bakend.shared.error.ConflictException("ENERLINK_IDENTITY_CHANGED", "La asociacion del equipo cambio; revise la propuesta");
		}
		Outcome outcome = applyRow(batch, row, incoming, resolution, currentActor.id().orElse(null));
		row.recordOutcome(outcome.result(), outcome.detail());
		entityManager.flush();
		batch.recountAppliedRows(rows.countWritten(batch.getId()));
		batches.save(batch);
	}

	private Outcome linkPending(ImportBatch batch, ImportRow row, EnergySession session, Resolution resolution) {
		if (session.getEquipmentId() != null) {
			return Outcome.of(RowOutcome.UNCHANGED);
		}
		if (!linkOrKeepPending(batch, row, session, resolution)) {
			return Outcome.skipped("El inventario cambio despues de la vista previa; la sesion sigue pendiente");
		}
		if (row.isTest()) {
			session.markTest(true);
		}
		return Outcome.of(RowOutcome.LINKED);
	}

	/** Vincula si el par sigue resolviendo un unico equipo; si no, actualiza el motivo de la pendiente. */
	private boolean linkOrKeepPending(ImportBatch batch, ImportRow row, EnergySession session, Resolution resolution) {
		if (resolution.equipment() == null) {
			session.markUnlinkable(resolution.issue());
			return false;
		}
		session.link(resolution.equipment(), row.isApproved());
		audit.record("ENERGY_SESSION_LINKED", EnergySession.AUDIT_ENTITY_TYPE, session.getId(),
				EquipmentResolver.linkDetails(session, "batch:" + batch.getId()));
		return true;
	}

	private void complete(UUID batchId) {
		ImportBatch batch = load(batchId);
		rows.markUnapprovedAsSkipped(batchId);
		int written = rows.countWritten(batchId);
		batch.complete(written);
		batches.save(batch);
		audit.record("ENERGY_IMPORT_COMPLETED", ImportBatch.AUDIT_ENTITY_TYPE, batchId,
				Map.of("written", String.valueOf(written)));
	}

	private void fail(UUID batchId, RuntimeException ex) {
		ImportFailure failure = ImportFailure.of(ex);
		if (failure.unexpected()) {
			log.error("Fallo el procesamiento del lote {}", batchId, ex);
		}
		transactions.executeWithoutResult(status -> {
			ImportBatch batch = load(batchId);
			if (batch.isInProgress()) {
				batch.fail(failure.code(), failure.message());
				batches.save(batch);
				audit.record("ENERGY_IMPORT_FAILED", ImportBatch.AUDIT_ENTITY_TYPE, batchId,
						Map.of("code", failure.code()));
			}
		});
	}

	private SessionReportParser parser(SessionSource source) {
		SessionReportParser parser = parsers.get(source);
		if (parser == null) {
			throw new BusinessRuleException("IMPORT_SOURCE_NOT_SUPPORTED", "No hay un importador para " + source);
		}
		return parser;
	}

	private ImportBatch load(UUID batchId) {
		return batches.findById(batchId)
				.orElseThrow(() -> new NotFoundException("IMPORT_NOT_FOUND", "El lote de importacion no existe"));
	}
}
