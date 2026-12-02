package com.tidsec.sarc_bakend.modules.consumption.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;

interface ImportBatchSuccessionJpaRepository extends JpaRepository<ImportBatchSuccession, UUID> {
	Optional<ImportBatchSuccession> findByPredecessorId(UUID predecessorId);
	Optional<ImportBatchSuccession> findByPredecessorIdAndPredecessorVersionAndPortal(
			UUID predecessorId, long predecessorVersion, EnerlinkPortal portal);
}
