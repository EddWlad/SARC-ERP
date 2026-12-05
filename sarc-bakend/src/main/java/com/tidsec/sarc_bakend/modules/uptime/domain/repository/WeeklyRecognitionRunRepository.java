package com.tidsec.sarc_bakend.modules.uptime.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRecognitionRun;

/** Puerto de persistencia de las ejecuciones del reconocimiento historico. */
public interface WeeklyRecognitionRunRepository {

	WeeklyRecognitionRun save(WeeklyRecognitionRun run);

	Optional<WeeklyRecognitionRun> findById(UUID id);

	Optional<WeeklyRecognitionRun> findByRequestKey(String requestKey);

	/** La unica ejecucion no revocada de la version de politica, si existe. */
	Optional<WeeklyRecognitionRun> findNonRevoked(String policyVersion);

	/** La ultima ejecucion revocada de la version de politica, si existe. */
	Optional<WeeklyRecognitionRun> findLastRevoked(String policyVersion);

	List<WeeklyRecognitionRun> findRunning();
}
