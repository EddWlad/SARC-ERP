package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.persistence.BaseAuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * Ejecucion del reconocimiento del historico (data-model §2.3). Solo existe una no revocada por version de politica.
 * Una ejecucion {@code FAILED} por {@code CHECKSUM_CHANGED} no se continua: se revoca y se vuelve a aplicar.
 */
@Entity
@Table(name = "upt_weekly_recognition_run")
public class WeeklyRecognitionRun extends BaseAuditableEntity {

	/** Version de la politica de reconocimiento vigente. */
	public static final String POLICY_VERSION = "012-WEEKLY-1";

	@Column(nullable = false, updatable = false, length = 20)
	private String policyVersion;

	@Column(nullable = false, updatable = false, length = 80)
	private String requestKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 12)
	private RecognitionRunStatus status;

	@Column(nullable = false)
	private int attempt;

	private LocalDate scopeFrom;

	private LocalDate scopeTo;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private Map<String, Object> summary;

	@Column(length = 64)
	private String beforeChecksum;

	@Column(length = 64)
	private String afterChecksum;

	@Enumerated(EnumType.STRING)
	@Column(length = 20)
	private RecognitionFailureReason failureReason;

	private Instant startedAt;

	private Instant finishedAt;

	private UUID requestedBy;

	private Instant revokedAt;

	private UUID revokedBy;

	@Column(length = 500)
	private String revokeReason;

	protected WeeklyRecognitionRun() {
	}

	private WeeklyRecognitionRun(String requestKey, UUID requestedBy, LocalDate from, LocalDate to) {
		super(UUID.randomUUID());
		if (requestKey == null || requestKey.isBlank() || requestKey.length() > 80) {
			throw new BusinessRuleException("UPTIME_RECOGNITION_KEY_INVALID",
					"La clave de la solicitud es obligatoria y no pasa de 80 caracteres.");
		}
		this.policyVersion = POLICY_VERSION;
		this.requestKey = requestKey;
		this.requestedBy = Objects.requireNonNull(requestedBy);
		this.scopeFrom = from;
		this.scopeTo = to;
		this.status = RecognitionRunStatus.QUEUED;
		this.attempt = 1;
	}

	public static WeeklyRecognitionRun queue(String requestKey, UUID requestedBy, LocalDate from, LocalDate to) {
		return new WeeklyRecognitionRun(requestKey, requestedBy, from, to);
	}

	/** {@code QUEUED -> RUNNING}; guarda la huella de las mediciones antes de empezar. */
	public void start(String checksum, Instant at) {
		require(RecognitionRunStatus.QUEUED);
		beforeChecksum = checksum;
		startedAt = at;
		status = RecognitionRunStatus.RUNNING;
	}

	/**
	 * {@code RUNNING -> COMPLETED}. La huella final debe ser igual a la inicial porque las mediciones no cambian
	 * (FR-122); si difiere, la ejecucion queda {@code FAILED} con {@code CHECKSUM_CHANGED}.
	 */
	public void complete(String checksum, Map<String, Object> summary, Instant at) {
		require(RecognitionRunStatus.RUNNING);
		if (!Objects.equals(beforeChecksum, checksum)) {
			fail(RecognitionFailureReason.CHECKSUM_CHANGED, checksum, at);
			return;
		}
		afterChecksum = checksum;
		this.summary = summary;
		finishedAt = at;
		status = RecognitionRunStatus.COMPLETED;
	}

	/** {@code RUNNING -> FAILED}. */
	public void fail(RecognitionFailureReason reason, String checksum, Instant at) {
		require(RecognitionRunStatus.RUNNING);
		afterChecksum = checksum;
		failureReason = Objects.requireNonNull(reason);
		finishedAt = at;
		status = RecognitionRunStatus.FAILED;
	}

	/** {@code RUNNING -> INTERRUPTED}, al arrancar la aplicacion con una ejecucion en curso. */
	public void interrupt(Instant at) {
		if (status != RecognitionRunStatus.RUNNING) {
			return;
		}
		finishedAt = at;
		status = RecognitionRunStatus.INTERRUPTED;
	}

	/**
	 * {@code INTERRUPTED | FAILED(ERROR) -> RUNNING}. Un fallo por {@code CHECKSUM_CHANGED} no se continua porque su
	 * huella inicial ya no representa las mediciones (409 {@code UPTIME_RECOGNITION_RETRY_NOT_ALLOWED}).
	 */
	public void retry(Instant at) {
		boolean interrupted = status == RecognitionRunStatus.INTERRUPTED;
		boolean failedByError = status == RecognitionRunStatus.FAILED && failureReason != null
				&& failureReason.retryable();
		if (!interrupted && !failedByError) {
			throw new ConflictException("UPTIME_RECOGNITION_RETRY_NOT_ALLOWED",
					"Esta ejecucion no se puede continuar. Reviertala y aplique el reconocimiento con una clave nueva.");
		}
		attempt++;
		failureReason = null;
		finishedAt = null;
		startedAt = at;
		status = RecognitionRunStatus.RUNNING;
	}

	/** Cualquier estado no final {@code -> REVOKED}, con motivo. */
	public void revoke(UUID by, String reason, Instant at) {
		if (status == RecognitionRunStatus.REVOKED) {
			throw new ConflictException("UPTIME_RECOGNITION_ALREADY_REVOKED", "La ejecucion ya esta revertida.");
		}
		if (reason == null || reason.isBlank()) {
			throw new BusinessRuleException("UPTIME_RECOGNITION_REASON_REQUIRED",
					"Indique el motivo de la reversion.");
		}
		failureReason = null;
		revokedBy = by;
		revokedAt = at;
		revokeReason = reason.strip();
		status = RecognitionRunStatus.REVOKED;
	}

	private void require(RecognitionRunStatus expected) {
		if (status != expected) {
			throw new ConflictException("UPTIME_RECOGNITION_STATE_INVALID",
					"La ejecucion esta en estado " + status + " y no admite esta operacion.");
		}
	}

	public String getPolicyVersion() {
		return policyVersion;
	}

	public String getRequestKey() {
		return requestKey;
	}

	public RecognitionRunStatus getStatus() {
		return status;
	}

	public int getAttempt() {
		return attempt;
	}

	public LocalDate getScopeFrom() {
		return scopeFrom;
	}

	public LocalDate getScopeTo() {
		return scopeTo;
	}

	public Map<String, Object> getSummary() {
		return summary;
	}

	public String getBeforeChecksum() {
		return beforeChecksum;
	}

	public String getAfterChecksum() {
		return afterChecksum;
	}

	public RecognitionFailureReason getFailureReason() {
		return failureReason;
	}

	public Instant getStartedAt() {
		return startedAt;
	}

	public Instant getFinishedAt() {
		return finishedAt;
	}

	public UUID getRequestedBy() {
		return requestedBy;
	}

	public Instant getRevokedAt() {
		return revokedAt;
	}

	public UUID getRevokedBy() {
		return revokedBy;
	}

	public String getRevokeReason() {
		return revokeReason;
	}
}
