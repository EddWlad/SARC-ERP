package com.tidsec.sarc_bakend.modules.consumption.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.ImportBatchRepository;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportStatus;
import com.tidsec.sarc_bakend.shared.pagination.PageQuery;
import com.tidsec.sarc_bakend.shared.pagination.PageResult;

@Component
class ImportBatchRepositoryAdapter implements ImportBatchRepository {

	private final ImportBatchJpaRepository jpa;
	private final ImportBatchSuccessionJpaRepository successions;

	ImportBatchRepositoryAdapter(ImportBatchJpaRepository jpa, ImportBatchSuccessionJpaRepository successions) {
		this.jpa = jpa;
		this.successions = successions;
	}

	@Override
	public ImportBatchSuccession saveSuccession(ImportBatchSuccession succession) {
		return successions.saveAndFlush(succession);
	}

	@Override
	public Optional<ImportBatchSuccession> findAcceptedSuccession(UUID predecessorId, long version, EnerlinkPortal portal) {
		return successions.findByPredecessorIdAndPredecessorVersionAndPortal(predecessorId, version, portal);
	}

	@Override public Optional<ImportBatchSuccession> findSuccessionBySuccessor(UUID successorId) {
		return successions.findById(successorId);
	}

	@Override public Optional<ImportBatchSuccession> findSuccessionByPredecessor(UUID predecessorId) {
		return successions.findByPredecessorId(predecessorId);
	}

	@Override
	public UUID findCurrentBatchId(UUID batchId) {
		Set<UUID> visited = new HashSet<>();
		UUID current = batchId;
		while (visited.add(current)) {
			Optional<ImportBatchSuccession> next = successions.findByPredecessorId(current);
			if (next.isEmpty()) return current;
			current = next.get().getSuccessorId();
		}
		throw new IllegalStateException("Ciclo en el linaje de importacion");
	}

	@Override
	public List<ImportBatchSuccession> findPredecessors(UUID batchId) {
		List<ImportBatchSuccession> result = new ArrayList<>();
		Set<UUID> visited = new HashSet<>();
		UUID current = batchId;
		while (visited.add(current)) {
			Optional<ImportBatchSuccession> previous = successions.findById(current);
			if (previous.isEmpty()) return List.copyOf(result);
			result.add(previous.get());
			current = previous.get().getPredecessorId();
		}
		throw new IllegalStateException("Ciclo en el linaje de importacion");
	}

	@Override
	public ImportBatch save(ImportBatch batch) {
		return jpa.saveAndFlush(batch);
	}

	@Override
	public Optional<ImportBatch> findById(UUID id) {
		return jpa.findById(id);
	}

	@Override
	public PageResult<ImportBatch> search(PageQuery pageQuery) {
		Page<ImportBatch> page = jpa.findAll(PageRequest.of(pageQuery.page(), pageQuery.size(),
				Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))));
		return new PageResult<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
				page.getTotalPages());
	}

	@Override
	public List<ImportBatch> findInProgress() {
		return jpa.findByStatusIn(List.of(ImportStatus.PARSING, ImportStatus.CONFIRMING));
	}
}
