package com.tidsec.sarc_bakend.modules.uptime.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.modules.uptime.application.port.WeeklyRecognitionGate;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionFailureReason;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionRunStatus;
import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.WeeklyRecognitionRun;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionRunRepository;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

/** Persistencia, transiciones y habilitacion de las ejecuciones del reconocimiento (data-model §2.3). */
@SpringBootTest(properties = "sarc.security.bcrypt-strength=4")
@Import(TestcontainersConfiguration.class)
class WeeklyRecognitionRunRepositoryTest {

	private static final String CHECKSUM = "a".repeat(64);
	private static final String OTHER_CHECKSUM = "b".repeat(64);
	private static final Instant NOW = Instant.parse("2026-11-30T15:00:00Z");

	@MockitoBean
	FileStorage fileStorage;

	@Autowired
	WeeklyRecognitionRunRepository runs;

	@Autowired
	WeeklyRecognitionGate gate;

	@Autowired
	JdbcTemplate jdbc;

	@BeforeEach
	@AfterEach
	void clean() {
		jdbc.update("DELETE FROM upt_weekly_recognition_entry");
		jdbc.update("DELETE FROM upt_weekly_recognition_run");
	}

	@Test
	void theGateIsClosedUntilARunCompletes() {
		assertThat(gate.isEnabled()).isFalse();
		WeeklyRecognitionRun run = runs.save(WeeklyRecognitionRun.queue("clave-1", UUID.randomUUID(), null, null));
		assertThat(gate.isEnabled()).isFalse();

		run.start(CHECKSUM, NOW);
		run = runs.save(run);
		assertThat(gate.isEnabled()).isFalse();

		run.complete(CHECKSUM, Map.of("weeks", 3), NOW.plusSeconds(60));
		run = runs.save(run);
		assertThat(gate.isEnabled()).isTrue();

		run.revoke(UUID.randomUUID(), "Se revierte para volver a aplicar", NOW.plusSeconds(120));
		runs.save(run);
		assertThat(gate.isEnabled()).isFalse();
		assertThat(runs.findNonRevoked(WeeklyRecognitionRun.POLICY_VERSION)).isEmpty();
		assertThat(runs.findLastRevoked(WeeklyRecognitionRun.POLICY_VERSION)).isPresent();
	}

	@Test
	void aChangedChecksumFailsTheRunAndItCannotBeRetried() {
		WeeklyRecognitionRun run = WeeklyRecognitionRun.queue("clave-2", UUID.randomUUID(), null, null);
		run.start(CHECKSUM, NOW);
		run.complete(OTHER_CHECKSUM, Map.of(), NOW);

		assertThat(run.getStatus()).isEqualTo(RecognitionRunStatus.FAILED);
		assertThat(run.getFailureReason()).isEqualTo(RecognitionFailureReason.CHECKSUM_CHANGED);
		assertThatThrownBy(() -> run.retry(NOW)).isInstanceOf(ConflictException.class)
				.hasMessageContaining("Reviertala");
		runs.save(run);
		assertThat(gate.isEnabled()).isFalse();
	}

	@Test
	void interruptedAndErroredRunsCanBeRetriedAndRaiseTheAttempt() {
		WeeklyRecognitionRun interrupted = WeeklyRecognitionRun.queue("clave-3", UUID.randomUUID(), null, null);
		interrupted.start(CHECKSUM, NOW);
		interrupted.interrupt(NOW);
		assertThat(interrupted.getStatus()).isEqualTo(RecognitionRunStatus.INTERRUPTED);
		interrupted.retry(NOW);
		assertThat(interrupted.getStatus()).isEqualTo(RecognitionRunStatus.RUNNING);
		assertThat(interrupted.getAttempt()).isEqualTo(2);

		interrupted.fail(RecognitionFailureReason.ERROR, CHECKSUM, NOW);
		interrupted.retry(NOW);
		assertThat(interrupted.getAttempt()).isEqualTo(3);
		assertThat(interrupted.getFailureReason()).isNull();
	}

	@Test
	void revokingNeedsAReasonAndRevokedIsFinal() {
		WeeklyRecognitionRun run = WeeklyRecognitionRun.queue("clave-4", UUID.randomUUID(), null, null);
		assertThatThrownBy(() -> run.revoke(UUID.randomUUID(), " ", NOW)).hasMessageContaining("motivo");
		run.revoke(UUID.randomUUID(), "Prueba", NOW);
		assertThat(run.getStatus()).isEqualTo(RecognitionRunStatus.REVOKED);
		assertThatThrownBy(() -> run.revoke(UUID.randomUUID(), "Otra vez", NOW)).isInstanceOf(ConflictException.class);
		assertThatThrownBy(() -> run.start(CHECKSUM, NOW)).isInstanceOf(ConflictException.class);
	}

	@Test
	void findsTheRunByItsRequestKeyAndOnlyOneNonRevokedRunFitsPerPolicy() {
		runs.save(WeeklyRecognitionRun.queue("clave-5", UUID.randomUUID(), null, null));
		assertThat(runs.findByRequestKey("clave-5")).isPresent();
		assertThatThrownBy(() -> runs.save(WeeklyRecognitionRun.queue("clave-6", UUID.randomUUID(), null, null)))
				.isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
	}
}
