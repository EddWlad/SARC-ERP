package com.tidsec.sarc_bakend.modules.consumption.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.pagination.PageQuery;
import com.tidsec.sarc_bakend.shared.pagination.PageResult;

public interface ImportBatchRepository {

	ImportBatch save(ImportBatch batch);

	Optional<ImportBatch> findById(UUID id);

	ImportBatchSuccession saveSuccession(ImportBatchSuccession succession);

	Optional<ImportBatchSuccession> findAcceptedSuccession(UUID predecessorId, long version, EnerlinkPortal portal);

	Optional<ImportBatchSuccession> findSuccessionBySuccessor(UUID successorId);

	Optional<ImportBatchSuccession> findSuccessionByPredecessor(UUID predecessorId);

	/** El caller serializa el linaje antes de tomar decisiones de escritura. */
	UUID findCurrentBatchId(UUID batchId);

	/** Aristas desde el lote indicado hasta su raiz, de mas reciente a mas antiguo. */
	List<ImportBatchSuccession> findPredecessors(UUID batchId);

	/** Historial, el mas reciente primero. */
	PageResult<ImportBatch> search(PageQuery pageQuery);

	/** Lotes que quedaron interpretandose o confirmandose (p. ej. si la aplicacion se detuvo). */
	List<ImportBatch> findInProgress();
}
