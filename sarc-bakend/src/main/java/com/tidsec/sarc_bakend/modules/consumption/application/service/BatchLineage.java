package com.tidsec.sarc_bakend.modules.consumption.application.service;

import java.util.UUID;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession.Reason;
import io.swagger.v3.oas.annotations.media.Schema;

/** Procedencia publica; nunca contiene la referencia privada del archivo. */
public record BatchLineage(UUID rootId, @Schema(nullable = true) UUID predecessorId,
		@Schema(nullable = true) UUID successorId, @Schema(nullable = true) Reason reason,
		@Schema(nullable = true) Long predecessorVersion, boolean current) { }
