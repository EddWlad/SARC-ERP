package com.tidsec.sarc_bakend.modules.consumption.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionSource;
import com.tidsec.sarc_bakend.shared.audit.ContentFingerprint;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.error.ServiceUnavailableException;
import com.tidsec.sarc_bakend.shared.importing.batch.ImportOrigin;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

class EnerlinkBatchOriginalTest {

	@Test
	void readsOnlyTheOriginalMatchingTheBatchFingerprint() {
		byte[] original = "ID\t8362".getBytes(StandardCharsets.UTF_8);
		FileStorage storage = mock(FileStorage.class);
		ImportBatch batch = ImportBatch.open(UUID.randomUUID(), SessionSource.ENERLINK, "", ImportOrigin.FILE,
				"original.tsv", ContentFingerprint.sha256(original), "private/ref");
		EnerlinkBatchOriginal reader = new EnerlinkBatchOriginal(storage);

		when(storage.readDocument("private/ref")).thenReturn(original, new byte[] { 1 }, null)
				.thenThrow(new ServiceUnavailableException("STORAGE_NOT_CONFIGURED", "unavailable"));
		assertThat(reader.read(batch)).isEqualTo(original);
		for (int attempt = 0; attempt < 3; attempt++) {
			assertThatThrownBy(() -> reader.read(batch)).isInstanceOf(ConflictException.class)
					.hasMessageContaining("verificar el original");
		}
	}
}
