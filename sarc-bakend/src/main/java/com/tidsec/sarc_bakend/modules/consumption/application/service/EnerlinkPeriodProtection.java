package com.tidsec.sarc_bakend.modules.consumption.application.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.consumption.application.port.ParsedSession;
import com.tidsec.sarc_bakend.modules.consumption.application.port.SessionReportParser;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.batch.ImportBatch;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionSource;
import com.tidsec.sarc_bakend.modules.consumption.domain.repository.ImportBatchRepository;
import com.tidsec.sarc_bakend.shared.error.BusinessRuleException;
import com.tidsec.sarc_bakend.shared.error.ConflictException;
import com.tidsec.sarc_bakend.shared.error.NotFoundException;
import com.tidsec.sarc_bakend.shared.importing.reading.TabularReader;

import jakarta.persistence.EntityManager;

/** Evalua el original integro, no solo las filas validas o todavia sin aplicar. */
@Service
class EnerlinkPeriodProtection {
	static final LocalDate FROM = LocalDate.of(2026, 7, 1);
	static final LocalDate TO_EXCLUSIVE = LocalDate.of(2026, 12, 2);
	private static final int POLICY_VERSION = 1;
	private final ImportBatchRepository batches;
	private final EnerlinkBatchOriginal original;
	private final SessionReportParser parser;
	private final TabularReader reader;
	private final EntityManager em;
	private final Clock clock;

	EnerlinkPeriodProtection(ImportBatchRepository batches, EnerlinkBatchOriginal original,
			List<SessionReportParser> parsers, TabularReader reader, EntityManager em, Clock clock) {
		this.batches = batches; this.original = original; this.reader = reader; this.em = em; this.clock = clock;
		this.parser = parsers.stream().filter(p -> p.source() == SessionSource.ENERLINK).findFirst().orElseThrow();
	}

	record ProtectedRow(int rowNumber, LocalDate date) { }
	record Result(boolean complete, List<ProtectedRow> protectedRows) {
		void requireAllowed() {
			if (!complete) throw new ConflictException("ENERLINK_ORIGINAL_UNVERIFIED", "No se pudo evaluar el original integro del lote");
			if (!protectedRows.isEmpty()) throw new ConflictException("ENERLINK_PERIOD_PROTECTED",
					"El lote contiene fechas protegidas entre el 1 de julio y el 1 de diciembre de 2026; no se aplicaron filas adicionales");
		}
	}

	/** Transaccion propia para que la evaluacion sobreviva al rechazo HTTP. */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public Result evaluate(UUID id) {
		ImportBatch batch = batches.findById(id).orElseThrow(() -> new NotFoundException("IMPORT_NOT_FOUND", "El lote no existe"));
		if (batch.getSource() != SessionSource.ENERLINK) return new Result(true, List.of());
		List<ProtectedRow> protectedRows = List.of();
		boolean complete = true;
		try {
			List<ParsedSession> parsed = parser.parse(reader.read(original.read(batch)));
			if (parsed.isEmpty()) complete = false;
			else protectedRows = parsed.stream().filter(row -> inPeriod(row.declaredStartDate()))
					.map(row -> new ProtectedRow(row.rowNumber(), row.declaredStartDate())).toList();
		} catch (BusinessRuleException | ConflictException ex) {
			complete = false;
		}
		upsert(batch, complete, protectedRows);
		return new Result(complete, protectedRows);
	}

	static boolean inPeriod(LocalDate date) {
		return date != null && !date.isBefore(FROM) && date.isBefore(TO_EXCLUSIVE);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void recordPreview(ImportBatch batch, List<ParsedSession> parsed) {
		if (batch.getSource() != SessionSource.ENERLINK) return;
		List<ProtectedRow> rows = parsed.stream().filter(row -> inPeriod(row.declaredStartDate()))
				.map(row -> new ProtectedRow(row.rowNumber(), row.declaredStartDate())).toList();
		upsert(batch, true, rows);
	}

	private void upsert(ImportBatch batch, boolean complete, List<ProtectedRow> rows) {
		em.createNativeQuery("""
				insert into energy_import_protection(batch_id, preview_version, original_checksum, policy_version,
				 evaluation_state, protected_rows, evaluated_at) values (?1,?2,?3,?4,?5,?6,?7)
				on conflict (batch_id) do update set preview_version=excluded.preview_version,
				 original_checksum=excluded.original_checksum, policy_version=excluded.policy_version,
				 evaluation_state=excluded.evaluation_state, protected_rows=excluded.protected_rows,
				 evaluated_at=excluded.evaluated_at
				""").setParameter(1, batch.getId()).setParameter(2, batch.getVersion())
				.setParameter(3, batch.getChecksum()).setParameter(4, POLICY_VERSION)
				.setParameter(5, complete ? "COMPLETE" : "INCOMPLETE").setParameter(6, rows.size())
				.setParameter(7, clock.instant()).executeUpdate();
		em.createNativeQuery("delete from energy_import_protected_row where batch_id = ?1")
				.setParameter(1, batch.getId()).executeUpdate();
		for (ProtectedRow row : rows) {
			em.createNativeQuery("insert into energy_import_protected_row(batch_id,row_number,declared_start_date) values (?1,?2,?3)")
					.setParameter(1, batch.getId()).setParameter(2, row.rowNumber()).setParameter(3, row.date()).executeUpdate();
		}
	}
}
