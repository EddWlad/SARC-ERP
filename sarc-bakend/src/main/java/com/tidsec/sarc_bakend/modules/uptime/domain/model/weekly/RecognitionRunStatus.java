package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

/** Estados de una ejecucion del reconocimiento historico (data-model §2.3). {@code REVOKED} es final. */
public enum RecognitionRunStatus {
	QUEUED, RUNNING, COMPLETED, FAILED, INTERRUPTED, REVOKED;

	/** Ocupa el lugar de «una sola ejecucion no revocada por version de politica». */
	public boolean occupiesPolicySlot() {
		return this != REVOKED;
	}
}
