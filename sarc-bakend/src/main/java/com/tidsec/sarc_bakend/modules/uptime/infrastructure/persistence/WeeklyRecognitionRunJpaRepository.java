package com.tidsec.sarc_bakend.modules.uptime.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionRunStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRecognitionRun;

interface WeeklyRecognitionRunJpaRepository extends JpaRepository<WeeklyRecognitionRun, UUID> {

	Optional<WeeklyRecognitionRun> findByRequestKey(String requestKey);

	Optional<WeeklyRecognitionRun> findFirstByPolicyVersionAndStatusNot(String policyVersion,
			RecognitionRunStatus status);

	Optional<WeeklyRecognitionRun> findFirstByPolicyVersionAndStatusOrderByRevokedAtDesc(String policyVersion,
			RecognitionRunStatus status);

	List<WeeklyRecognitionRun> findByStatus(RecognitionRunStatus status);
}
