package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

/**
 * Motivo de un fallo. {@code CHECKSUM_CHANGED} no admite reintento: la huella inicial ya no representa las
 * mediciones, asi que se revoca y se vuelve a aplicar. {@code ERROR} si se puede continuar.
 */
public enum RecognitionFailureReason {
	CHECKSUM_CHANGED, ERROR;

	public boolean retryable() {
		return this == ERROR;
	}
}
