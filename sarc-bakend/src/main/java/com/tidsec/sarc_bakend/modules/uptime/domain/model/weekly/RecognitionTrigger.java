package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

/** Que causo una fila del libro (data-model §2.4). */
public enum RecognitionTrigger {
	HISTORICAL_RUN, VALIDATION, CORRECTION, EXCLUSION, RESTORATION, IMPORT_CONFIRMED, REVIEW_DECISION
}
