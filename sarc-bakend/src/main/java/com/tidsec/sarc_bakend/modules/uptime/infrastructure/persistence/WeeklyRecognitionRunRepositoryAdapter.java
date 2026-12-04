package com.tidsec.sarc_bakend.modules.uptime.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.tidsec.sarc_bakend.modules.uptime.application.port.WeeklyRecognitionGate;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionRunStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRecognitionRun;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionRunRepository;

/** Adaptador JPA de las ejecuciones del reconocimiento; tambien responde si la presentacion oficial esta habilitada. */
@Repository
class WeeklyRecognitionRunRepositoryAdapter implements WeeklyRecognitionRunRepository, WeeklyRecognitionGate {

	private final WeeklyRecognitionRunJpaRepository runs;

	WeeklyRecognitionRunRepositoryAdapter(WeeklyRecognitionRunJpaRepository runs) {
		this.runs = runs;
	}

	@Override
	public WeeklyRecognitionRun save(WeeklyRecognitionRun run) {
		return runs.saveAndFlush(run);
	}

	@Override
	public Optional<WeeklyRecognitionRun> findById(UUID id) {
		return runs.findById(id);
	}

	@Override
	public Optional<WeeklyRecognitionRun> findByRequestKey(String requestKey) {
		return runs.findByRequestKey(requestKey);
	}

	@Override
	public Optional<WeeklyRecognitionRun> findNonRevoked(String policyVersion) {
		return runs.findFirstByPolicyVersionAndStatusNot(policyVersion, RecognitionRunStatus.REVOKED);
	}

	@Override
	public Optional<WeeklyRecognitionRun> findLastRevoked(String policyVersion) {
		return runs.findFirstByPolicyVersionAndStatusOrderByRevokedAtDesc(policyVersion,
				RecognitionRunStatus.REVOKED);
	}

	@Override
	public List<WeeklyRecognitionRun> findRunning() {
		return runs.findByStatus(RecognitionRunStatus.RUNNING);
	}

	/** Habilitada cuando existe una ejecucion {@code COMPLETED} para la politica vigente. */
	@Override
	public boolean isEnabled() {
		return findNonRevoked(WeeklyRecognitionRun.POLICY_VERSION)
				.map(run -> run.getStatus() == RecognitionRunStatus.COMPLETED).orElse(false);
	}
}
