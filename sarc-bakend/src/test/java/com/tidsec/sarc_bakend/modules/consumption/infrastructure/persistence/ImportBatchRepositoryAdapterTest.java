package com.tidsec.sarc_bakend.modules.consumption.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatchSuccession.Reason;
import com.tidsec.sarc_bakend.shared.catalog.EnerlinkPortal;

class ImportBatchRepositoryAdapterTest {
	private final ImportBatchSuccessionJpaRepository successions = mock(ImportBatchSuccessionJpaRepository.class);
	private final ImportBatchRepositoryAdapter repository = new ImportBatchRepositoryAdapter(
			mock(ImportBatchJpaRepository.class), successions);

	@Test
	void followsSuccessorsAndPredecessorsAndIdentifiesAcceptedRequest() {
		UUID root = UUID.randomUUID(), second = UUID.randomUUID(), third = UUID.randomUUID();
		var first = edge(second, root, root);
		var last = edge(third, root, second);
		when(successions.findByPredecessorId(root)).thenReturn(Optional.of(first));
		when(successions.findByPredecessorId(second)).thenReturn(Optional.of(last));
		when(successions.findByPredecessorId(third)).thenReturn(Optional.empty());
		when(successions.findById(third)).thenReturn(Optional.of(last));
		when(successions.findById(second)).thenReturn(Optional.of(first));
		when(successions.findById(root)).thenReturn(Optional.empty());
		when(successions.findByPredecessorIdAndPredecessorVersionAndPortal(root, 2, EnerlinkPortal.AUTOEASTERN))
				.thenReturn(Optional.of(first));

		assertThat(repository.findCurrentBatchId(root)).isEqualTo(third);
		assertThat(repository.findPredecessors(third)).containsExactly(last, first);
		assertThat(repository.findAcceptedSuccession(root, 2, EnerlinkPortal.AUTOEASTERN)).contains(first);
		assertThat(repository.findAcceptedSuccession(root, 3, EnerlinkPortal.AUTOEASTERN)).isEmpty();
	}

	@Test
	void rejectsCorruptCyclesInsteadOfLoopingForever() {
		UUID a = UUID.randomUUID(), b = UUID.randomUUID();
		when(successions.findByPredecessorId(a)).thenReturn(Optional.of(edge(b, a, a)));
		when(successions.findByPredecessorId(b)).thenReturn(Optional.of(edge(a, a, b)));
		assertThatThrownBy(() -> repository.findCurrentBatchId(a)).isInstanceOf(IllegalStateException.class);
	}

	private static ImportBatchSuccession edge(UUID successor, UUID root, UUID predecessor) {
		return new ImportBatchSuccession(successor, root, predecessor, Reason.PORTAL_CHANGED, 2,
				EnerlinkPortal.AUTOEASTERN, UUID.randomUUID(), Instant.now());
	}
}
