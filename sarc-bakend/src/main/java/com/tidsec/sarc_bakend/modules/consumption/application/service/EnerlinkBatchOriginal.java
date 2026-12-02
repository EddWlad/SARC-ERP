package com.tidsec.sarc_bakend.modules.consumption.application.service;

import org.springframework.stereotype.Component;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.shared.audit.ContentFingerprint;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.error.ServiceUnavailableException;
import com.tidsec.sarc_bakend.shared.storage.FileStorage;

/** Recupera el original privado y comprueba que corresponde al lote. */
@Component
class EnerlinkBatchOriginal {

	private final FileStorage storage;

	EnerlinkBatchOriginal(FileStorage storage) {
		this.storage = storage;
	}

	byte[] read(ImportBatch batch) {
		byte[] content;
		try {
			content = storage.readDocument(batch.getOriginalRef());
		}
		catch (ServiceUnavailableException ex) {
			throw unverified();
		}
		if (content == null || !ContentFingerprint.sha256(content).equals(batch.getChecksum())) {
			throw unverified();
		}
		return content;
	}

	private ConflictException unverified() {
		return new ConflictException("ENERLINK_ORIGINAL_UNVERIFIED",
				"No se pudo verificar el original del lote. Recupere el archivo original para continuar.");
	}
}
