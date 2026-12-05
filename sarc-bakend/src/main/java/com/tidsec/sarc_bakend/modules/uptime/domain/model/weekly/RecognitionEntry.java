package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Una fila del libro del reconocimiento: que se decidio de una lectura y por que (data-model §2.4). */
public record RecognitionEntry(UUID runId, UUID measurementId, long measurementVersion, int revision,
		UUID connectorId, LocalDate referenceWeek, String policyVersion, RecognitionOutcome outcome,
		RecognitionReason reason, BigDecimal marginDays, RecognitionTrigger trigger, Instant recordedAt,
		UUID recordedBy) {
}
