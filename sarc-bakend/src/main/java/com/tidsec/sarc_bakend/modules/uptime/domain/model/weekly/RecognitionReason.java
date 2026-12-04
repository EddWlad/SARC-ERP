package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

/** Motivo de un resultado del libro. Los tres primeros coinciden con {@link WeeklyReviewReason}. */
public enum RecognitionReason {
	DUPLICATE, NO_REFERENCE_WEEK, INCOHERENT_WEEK, NOT_VALIDATED, HAS_OBSERVATIONS, EXCLUDED, OUT_OF_SCOPE,
	NOT_WEEKLY, WEEK_NOT_CLOSED, WINDOW_MARGIN
}
