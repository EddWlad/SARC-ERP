package com.tidsec.sarc_bakend.shared.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.tidsec.sarc_bakend.TestcontainersConfiguration;
import com.tidsec.sarc_bakend.shared.persistence.AdvisoryLocks.Key;
import com.tidsec.sarc_bakend.shared.persistence.AdvisoryLocks.Kind;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AdvisoryLocksTest {
	@PersistenceContext EntityManager entityManager;
	@Autowired TransactionTemplate transaction;
	@Autowired JdbcTemplate jdbc;
	@Autowired PlatformTransactionManager transactionManager;

	@Test
	void retriesOnlyFailedChunkAndRollsBackEachFailedAttempt() {
		jdbc.execute("CREATE TABLE IF NOT EXISTS qa014_lock_marker (id uuid PRIMARY KEY)");
		UUID committed = UUID.randomUUID(), retried = UUID.randomUUID();
		try {
			AdvisoryLocks.runChunk(transactionManager, 2, () -> {
				jdbc.update("INSERT INTO qa014_lock_marker(id) VALUES (?)", committed);
				return null;
			});
			AtomicInteger attempts = new AtomicInteger();
			int result = AdvisoryLocks.runChunk(transactionManager, 2, () -> {
				jdbc.update("INSERT INTO qa014_lock_marker(id) VALUES (?)", retried);
				if (attempts.incrementAndGet() == 1) throw new CannotAcquireLockException("conflicto simulado");
				return 7;
			});
			assertThat(result).isEqualTo(7);
			assertThat(attempts).hasValue(2);
			assertThat(jdbc.queryForObject("SELECT count(*) FROM qa014_lock_marker WHERE id IN (?,?)",
					Integer.class, committed, retried)).isEqualTo(2);
		} finally {
			jdbc.update("DELETE FROM qa014_lock_marker WHERE id IN (?,?)", committed, retried);
		}
	}

	@Test
	void concurrentLargeReverseOrdersUseOneConsistentAcquisitionOrder() throws Exception {
		String prefix = UUID.randomUUID().toString();
		List<Key> keys = java.util.stream.IntStream.range(0, 250)
				.mapToObj(i -> new Key(Kind.SESSION, prefix + ":" + i)).toList();
		try (var pool = Executors.newFixedThreadPool(2)) {
			for (int attempt = 0; attempt < 5; attempt++) {
				var gate = new CountDownLatch(1);
				var first = pool.submit(() -> { await(gate); transaction.executeWithoutResult(s -> AdvisoryLocks.lockOrdered(entityManager, keys)); });
				var second = pool.submit(() -> { await(gate); transaction.executeWithoutResult(s -> AdvisoryLocks.lockOrdered(entityManager, keys.reversed())); });
				gate.countDown();
				first.get(15, TimeUnit.SECONDS); second.get(15, TimeUnit.SECONDS);
			}
		}
	}

	@Test
	void oppositeInputOrdersSerializeAndWaitingTransactionReadsCommittedResult() throws Exception {
		jdbc.execute("CREATE TABLE IF NOT EXISTS qa014_lock_marker (id uuid PRIMARY KEY)");
		UUID marker = UUID.randomUUID();
		var keys = List.of(new Key(Kind.SESSION, "physical:" + marker),
				new Key(Kind.PORTAL_PAIR, "pair:" + marker), new Key(Kind.BATCH_LINEAGE, "batch:" + marker),
				new Key(Kind.SESSION, "external:" + marker), new Key(Kind.SESSION, "physical:" + marker));
		var firstHasLocks = new CountDownLatch(1);
		var allowCommit = new CountDownLatch(1);
		var secondStarted = new CountDownLatch(1);
		try (var pool = Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> transaction.executeWithoutResult(status -> {
				AdvisoryLocks.lockOrdered(entityManager, keys);
				jdbc.update("INSERT INTO qa014_lock_marker(id) VALUES (?)", marker);
				firstHasLocks.countDown();
				await(allowCommit);
			}));
			assertThat(firstHasLocks.await(10, TimeUnit.SECONDS)).isTrue();
			var second = pool.submit(() -> transaction.execute(status -> {
				secondStarted.countDown();
				AdvisoryLocks.lockOrdered(entityManager, keys.reversed());
				return jdbc.queryForObject("SELECT count(*) FROM qa014_lock_marker WHERE id = ?", Integer.class, marker);
			}));
			assertThat(secondStarted.await(10, TimeUnit.SECONDS)).isTrue();
			assertThat(second.isDone()).isFalse();
			allowCommit.countDown();
			first.get(10, TimeUnit.SECONDS);
			assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(1);
		} finally {
			allowCommit.countDown();
			jdbc.update("DELETE FROM qa014_lock_marker WHERE id = ?", marker);
		}
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Tiempo agotado");
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(ex);
		}
	}
}
