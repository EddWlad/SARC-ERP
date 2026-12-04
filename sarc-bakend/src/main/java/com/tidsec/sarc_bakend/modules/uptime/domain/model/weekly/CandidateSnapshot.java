package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Una candidata de una decision. {@code validatedRevisionId} es la revision validada vigente: una correccion pendiente
 * no la cambia, una validada si (FR-124, 005 FR-021).
 */
public record CandidateSnapshot(UUID measurementId, UUID validatedRevisionId, int revision, BigDecimal percent) {
}
