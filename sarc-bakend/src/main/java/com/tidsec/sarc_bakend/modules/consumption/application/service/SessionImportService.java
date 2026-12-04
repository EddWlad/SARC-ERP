package com.tidsec.sarc_bakend.modules.consumption.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.tidsec.sarc_bakend.modules.consumption.application.command.PasteImportCommand;
import com.tidsec.sarc_bakend.modules.consumption.application.command.RowDecisionCommand;
import com.tidsec.sarc_bakend.modules.consumption.application.command.UploadImportCommand;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportRow;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession.Reason;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.RowClassification;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionSource;
import com.tidsec.sarc_bakend.modules.consumption.domain.policy.EnerlinkProtectedPeriod;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.ImportBatchRepository;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.ImportRowRepository;
import com.tidsec.sarc_bakend.shared.audit.AuditTrail;
import com.tidsec.sarc_bakend.shared.audit.ContentFingerprint;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.InvalidRequestException;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.error.NotFoundException;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportFiles;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportJobs;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportOrigin;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportStatus;
import com.tidsec.sarc_bakend.shared.persistence.AdvisoryLocks;
import com.tidsec.sarc_bakend.shared.importing.reading.TabularReader;
import com.tidsec.sarc_bakend.shared.importing.reading.TabularRow;
import com.tidsec.sarc_bakend.shared.pagination.PageQuery;
import com.tidsec.sarc_bakend.shared.pagination.PageResult;
import com.tidsec.sarc_bakend.shared.security.CurrentActor;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;
import jakarta.persistence.EntityManager;

/**
 * Importacion de sesiones (PRD 3.1 y RF-003): cargar el original, revisar la vista previa, decidir
 * y confirmar. Interpretar y confirmar ocurren en segundo plano; el cliente consulta el estado del
 * lote. Solo administradores y analistas.
 */
@Service
@Transactional
@PreAuthorize(ConsumptionPermissions.EDITORS)
public class SessionImportService {

	private static final String STORAGE_FOLDER = "imports/energy/";
	private static final String PASTE_FILE_NAME = "pegado.txt";

	private final ImportBatchRepository batches;
	private final ImportRowRepository rows;
	private final ImportProcessor processor;
	private final TabularReader reader;
	private final FileStorage fileStorage;
	private final ImportJobs jobs;
	private final AuditTrail audit;
	private final TransactionTemplate transactions;
	private final CurrentActor currentActor;
	private final Clock clock;
	private final EnerlinkBatchOriginal original;
	private final EntityManager entityManager;
	private final EnerlinkPeriodProtection protection;
	private final EnergyWritePause pause;

	SessionImportService(ImportBatchRepository batches, ImportRowRepository rows, ImportProcessor processor,
			TabularReader reader, FileStorage fileStorage, ImportJobs jobs, AuditTrail audit,
			TransactionTemplate transactions, CurrentActor currentActor, Clock clock,
			EnerlinkBatchOriginal original, EntityManager entityManager, EnerlinkPeriodProtection protection, EnergyWritePause pause) {
		this.batches = batches;
		this.rows = rows;
		this.processor = processor;
		this.reader = reader;
		this.fileStorage = fileStorage;
		this.jobs = jobs;
		this.audit = audit;
		this.transactions = transactions;
		this.currentActor = currentActor;
		this.clock = clock;
		this.original = original;
		this.entityManager = entityManager;
		this.protection = protection;
		this.pause = pause;
	}

	/** Carga un CSV/XLSX original; la vista previa se prepara en segundo plano. */
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public ImportBatch upload(UploadImportCommand command) {
		pause.requireAllowed();
		byte[] content = command.content();
		ImportFiles.requireContent(content.length);
		return open(command.source(), command.scope(), ImportOrigin.FILE,
				ImportFiles.safeName(command.fileName(), "importacion"), content,
				() -> reader.read(content));
	}

	/** Filas pegadas desde la hoja de la plataforma, con su encabezado. */
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public ImportBatch paste(PasteImportCommand command) {
		pause.requireAllowed();
		String text = command.text() == null ? "" : command.text();
		byte[] content = text.getBytes(StandardCharsets.UTF_8);
		ImportFiles.requireContent(text.isBlank() ? 0 : content.length);
		return open(command.source(), command.scope(), ImportOrigin.PASTE, PASTE_FILE_NAME, content,
				() -> reader.readText(text));
	}

	@Transactional(readOnly = true)
	public ImportBatch get(UUID id) {
		return load(id);
	}

	@Transactional(readOnly = true)
	public BatchLineage lineage(UUID id) {
		load(id);
		var incoming = batches.findSuccessionBySuccessor(id);
		var outgoing = batches.findSuccessionByPredecessor(id);
		return new BatchLineage(incoming.map(ImportBatchSuccession::getRootId).orElse(id),
				incoming.map(ImportBatchSuccession::getPredecessorId).orElse(null),
				outgoing.map(ImportBatchSuccession::getSuccessorId).orElse(null),
				incoming.map(ImportBatchSuccession::getReason).orElse(null),
				incoming.map(ImportBatchSuccession::getPredecessorVersion).orElse(null), outgoing.isEmpty());
	}

	@Transactional(readOnly = true)
	public BatchProtection protection(UUID id) {
		// Las evaluaciones previas incluyen un día más. El rango vigente se aplica a las fechas registradas.
		var result = entityManager.createNativeQuery("""
				select p.evaluation_state,
				  case when p.policy_version = ?4 then p.protected_rows
				    else (select count(*) from energy_import_protected_row r
				      where r.batch_id = p.batch_id and r.declared_start_date >= ?2 and r.declared_start_date < ?3)
				  end
				from energy_import_protection p where p.batch_id = ?1
				""").setParameter(1, id)
				.setParameter(2, EnerlinkProtectedPeriod.FROM_INCLUSIVE)
				.setParameter(3, EnerlinkProtectedPeriod.TO_EXCLUSIVE)
				.setParameter(4, EnerlinkPeriodProtection.POLICY_VERSION).getResultList();
		if (result.isEmpty()) return null;
		Object[] row = (Object[]) result.getFirst();
		return new BatchProtection(EnerlinkProtectedPeriod.FROM_INCLUSIVE, EnerlinkProtectedPeriod.TO_EXCLUSIVE,
				(String) row[0], ((Number) row[1]).intValue());
	}

	@Transactional(readOnly = true)
	public PageResult<ImportBatch> history(PageQuery pageQuery) {
		return batches.search(pageQuery);
	}

	@Transactional(readOnly = true)
	public PageResult<ImportRow> rows(UUID batchId, RowClassification classification, PageQuery pageQuery) {
		return rows(batchId, classification, null, pageQuery);
	}

	@Transactional(readOnly = true)
	public PageResult<ImportRow> rows(UUID batchId, RowClassification classification, Boolean aboveThreshold, PageQuery pageQuery) {
		return rows(batchId, classification, aboveThreshold, null, pageQuery);
	}

	@Transactional(readOnly = true)
	public PageResult<ImportRow> rows(UUID batchId, RowClassification classification, Boolean aboveThreshold,
			Boolean protectedRow, PageQuery pageQuery) {
		load(batchId);
		return rows.search(batchId, classification, aboveThreshold, protectedRow, pageQuery);
	}

	/** Marca filas como prueba o aprueba correcciones mientras la vista previa esta abierta. */
	public List<ImportRow> decide(RowDecisionCommand command) {
		pause.requireAllowed();
		if (command.test() == null && command.approved() == null && command.reassign() == null) {
			throw new BusinessRuleException("ROW_DECISION_EMPTY",
					"Indique si las filas son de prueba, si se aprueban o si se reasignan");
		}
		ImportBatch reviewBatch = load(command.batchId());
		lockAndRequireCurrent(reviewBatch);
		reviewBatch.requireReviewable();
		Set<UUID> requested = Set.copyOf(command.rowIds());
		List<ImportRow> found = rows.findByIds(command.batchId(), requested);
		if (found.size() != requested.size()) {
			throw new NotFoundException("IMPORT_ROW_NOT_FOUND", "Alguna fila no pertenece a este lote");
		}
		found.forEach(row -> row.decide(command.test(), command.approved(), command.reassign()));
		return found;
	}

	/** Incorpora las filas aplicables en segundo plano. */
	public ImportBatch confirm(UUID id, long version) {
		pause.requireAllowed();
		ImportBatch batch = loadForChange(id, version);
		batch.requireReviewable();
		requireEnerlinkAllowed(batch);
		batch.confirm(currentActor.id().orElse(null), clock.instant());
		batches.save(batch);
		audit.record("ENERGY_IMPORT_CONFIRMED", ImportBatch.AUDIT_ENTITY_TYPE, id, Map.of());
		jobs.submitAfterCommit(() -> processor.apply(id), failWhenBusy(id));
		return batch;
	}

	/** Reanuda un lote que fallo al confirmarse; continua con las filas que faltaban. */
	public ImportBatch retry(UUID id, long version) {
		pause.requireAllowed();
		ImportBatch batch = loadForChange(id, version);
		requireEnerlinkAllowed(batch);
		batch.retry();
		batches.save(batch);
		audit.record("ENERGY_IMPORT_RETRIED", ImportBatch.AUDIT_ENTITY_TYPE, id, Map.of());
		jobs.submitAfterCommit(() -> processor.apply(id), failWhenBusy(id));
		return batch;
	}

	public ImportBatch discard(UUID id, long version) {
		pause.requireAllowed();
		ImportBatch batch = loadForChange(id, version);
		batch.discard();
		batches.save(batch);
		audit.record("ENERGY_IMPORT_DISCARDED", ImportBatch.AUDIT_ENTITY_TYPE, id, Map.of());
		return batch;
	}

	/** Crea o recupera el sucesor de la misma peticion aceptada. */
	public ImportBatch portalPreview(UUID id, String scope, long version) {
		pause.requireAllowed();
		EnerlinkPortal portal = requirePortal(scope);
		ImportBatch predecessor = load(id);
		if (predecessor.getSource() != SessionSource.ENERLINK) {
			throw new BusinessRuleException("ENERLINK_PORTAL_NOT_APPLICABLE", "El lote no es de Enerlink");
		}
		UUID root = lockLineage(id);
		entityManager.refresh(predecessor);
		var accepted = batches.findAcceptedSuccession(id, version, portal);
		if (accepted.isPresent()) {
			ImportBatch successor = load(accepted.get().getSuccessorId());
			if (successor.getStatus() == ImportStatus.FAILED && successor.getConfirmedAt() == null
					&& batches.findCurrentBatchId(successor.getId()).equals(successor.getId())) {
				byte[] bytes = original.read(successor);
				successor.retryPreparation();
				batches.save(successor);
				jobs.submitAfterCommit(() -> processor.prepare(successor.getId(), () -> reader.read(bytes)),
						failWhenBusy(successor.getId()));
			}
			return successor;
		}
		requireCurrent(id);
		predecessor.requireVersion(version);
		boolean legacy = EquipmentResolver.canonicalPortal(predecessor.getSourceScope()) == null;
		boolean partialLegacy = legacy && predecessor.getStatus() == ImportStatus.FAILED && predecessor.getConfirmedAt() != null;
		if (!partialLegacy) predecessor.requireReviewable();
		if (legacy) protection.evaluate(predecessor.getId()).requireAllowed();
		if (scope.equals(predecessor.getSourceScope())) {
			throw new BusinessRuleException("ENERLINK_PORTAL_UNCHANGED", "Seleccione otro portal");
		}
		byte[] bytes = original.read(predecessor);
		UUID successorId = UUID.randomUUID();
		ImportBatch successor = batches.save(ImportBatch.open(successorId, SessionSource.ENERLINK, portal.name(),
				predecessor.getOrigin(), predecessor.getFileName(), predecessor.getChecksum(), predecessor.getOriginalRef()));
		Reason reason = legacy ? Reason.LEGACY_CONTINUATION : Reason.PORTAL_CHANGED;
		batches.saveSuccession(new ImportBatchSuccession(successorId, root, id, reason, version, portal,
				currentActor.id().orElseThrow(), Instant.now(clock)));
		audit.record("ENERGY_IMPORT_PORTAL_CHANGED", ImportBatch.AUDIT_ENTITY_TYPE, successorId,
				Map.of("predecessorId", id.toString(), "portal", portal.name()));
		jobs.submitAfterCommit(() -> processor.prepare(successorId, () -> reader.read(bytes)), failWhenBusy(successorId));
		return successor;
	}

	/**
	 * El original se guarda antes de abrir la transaccion para no retener una conexion durante la
	 * subida. Si luego no se pudiera registrar el lote, el original queda sin referencia en el
	 * almacenamiento privado; no se expone ni se procesa.
	 */
	private ImportBatch open(SessionSource source, String scope, ImportOrigin origin, String fileName, byte[] content,
			Supplier<List<TabularRow>> original) {
		if (source == null) {
			throw new BusinessRuleException("IMPORT_SOURCE_REQUIRED", "Indique la plataforma de origen");
		}
		if (source == SessionSource.ENERLINK) requirePortal(scope);
		UUID id = UUID.randomUUID();
		String reference = fileStorage.storeDocument(STORAGE_FOLDER + id, fileName, content);
		return transactions.execute(status -> {
			ImportBatch batch = batches.save(
					ImportBatch.open(id, source, scope, origin, fileName, ContentFingerprint.sha256(content), reference));
			audit.record("ENERGY_IMPORT_UPLOADED", ImportBatch.AUDIT_ENTITY_TYPE, id, Map.of(
					"source", source.name(),
					"origin", origin.name(),
					"fileName", fileName,
					"sha256", batch.getChecksum()));
			jobs.submitAfterCommit(() -> processor.prepare(id, original), failWhenBusy(id));
			return batch;
		});
	}

	private ImportBatch loadForChange(UUID id, long version) {
		ImportBatch batch = load(id);
		lockAndRequireCurrent(batch);
		batch.requireVersion(version);
		return batch;
	}

	private void lockAndRequireCurrent(ImportBatch batch) {
		if (batch.getSource() != SessionSource.ENERLINK) return;
		lockLineage(batch.getId());
		entityManager.refresh(batch);
		requireCurrent(batch.getId());
	}

	private UUID lockLineage(UUID id) {
		var ancestors = batches.findPredecessors(id);
		UUID root = ancestors.isEmpty() ? id : ancestors.getFirst().getRootId();
		AdvisoryLocks.lockOrdered(entityManager, List.of(new AdvisoryLocks.Key(AdvisoryLocks.Kind.BATCH_LINEAGE, root.toString())));
		return root;
	}

	private void requireCurrent(UUID id) {
		if (!batches.findCurrentBatchId(id).equals(id)) {
			throw new ConflictException("IMPORT_BATCH_SUPERSEDED", "El lote fue sustituido por una nueva vista previa");
		}
	}

	private static EnerlinkPortal requirePortal(String scope) {
		if (scope == null || scope.isBlank()) throw new InvalidRequestException("ENERLINK_PORTAL_REQUIRED", "Seleccione el portal de Enerlink");
		try { return EnerlinkPortal.valueOf(scope); }
		catch (IllegalArgumentException ex) { throw new InvalidRequestException("ENERLINK_PORTAL_INVALID", "Seleccione un portal de Enerlink valido"); }
	}

	private void requireEnerlinkAllowed(ImportBatch batch) {
		if (batch.getSource() != SessionSource.ENERLINK) return;
		protection.evaluate(batch.getId()).requireAllowed();
		if (EquipmentResolver.canonicalPortal(batch.getSourceScope()) == null) {
			throw new ConflictException("IMPORT_PREVIEW_REQUIRED", "Seleccione un portal y revise una nueva vista previa");
		}
	}

	/**
	 * Si la cola de trabajos esta llena el lote falla de inmediato y el analista lo reintenta luego. Corre
	 * despues del commit del lote, cuando ya no hay transaccion activa: necesita una propia.
	 */
	private Runnable failWhenBusy(UUID id) {
		TransactionTemplate independent = new TransactionTemplate(transactions.getTransactionManager());
		independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		return () -> independent.executeWithoutResult(status -> batches.findById(id).ifPresent(batch -> {
			batch.failBecauseBusy();
			batches.save(batch);
		}));
	}

	private ImportBatch load(UUID id) {
		return batches.findById(id)
				.orElseThrow(() -> new NotFoundException("IMPORT_NOT_FOUND", "El lote de importacion no existe"));
	}
}
