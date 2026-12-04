package com.tidsec.sarc_bakend.modules.consumption.api.response;

import java.time.Instant;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.RowCounts;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionSource;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportOrigin;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportStatus;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;
import com.tidsec.sarc_bakend.modules.consumption.application.service.BatchLineage;
import com.tidsec.sarc_bakend.modules.consumption.application.service.BatchProtection;

import io.swagger.v3.oas.annotations.media.Schema;

public record ImportBatchResponse(
		UUID id,
		SessionSource source,
		String scope,
		@Schema(nullable = true) String scopeLabel,
		BatchLineage lineage,
		@Schema(nullable = true) BatchProtection protectedPeriod,
		ImportOrigin origin,
		String fileName,
		String checksum,
		ImportStatus status,
		@Schema(nullable = true) String failureCode,
		@Schema(nullable = true) String failureMessage,
		int totalRows,
		int newRows,
		int identicalRows,
		int modifiedRows,
		int equipmentChangedRows,
		int invalidRows,
		int duplicateRows,
		int pendingLinkRows,
		int linkableRows,
		@Schema(description = "Filas de sesiones dadas de baja: se informan y no se aplican") int deletedRows,
		int energyReviewRows,
		int appliedRows,
		Instant createdAt,
		@Schema(nullable = true) Instant confirmedAt,
		long version) {

	public static ImportBatchResponse from(ImportBatch batch, BatchLineage lineage, BatchProtection protection) {
		RowCounts counts = batch.getCounts();
		String label = null;
		if (batch.getSource() == SessionSource.ENERLINK) {
			try { label = EnerlinkPortal.valueOf(batch.getSourceScope()).label(); }
			catch (IllegalArgumentException ex) { label = batch.getSourceScope().isEmpty() ? "Sin instancia (histórico)" : batch.getSourceScope(); }
		}
		return new ImportBatchResponse(batch.getId(), batch.getSource(), batch.getSourceScope(), label, lineage, protection, batch.getOrigin(),
				batch.getFileName(), batch.getChecksum(), batch.getStatus(), batch.getFailureCode(),
				batch.getFailureMessage(), counts.total(), counts.newRows(), counts.identical(), counts.modified(), counts.equipmentChanged(),
				counts.invalid(), counts.duplicate(), counts.pendingLink(), counts.linkable(), counts.deleted(), batch.getEnergyReviewRows(), batch.getAppliedRows(),
				batch.getCreatedAt(), batch.getConfirmedAt(), batch.getVersion());
	}
}
