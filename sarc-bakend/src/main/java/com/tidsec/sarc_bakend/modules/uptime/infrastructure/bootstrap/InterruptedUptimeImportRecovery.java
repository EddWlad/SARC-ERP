package com.tidsec.sarc_bakend.modules.uptime.infrastructure.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.importing.UptimeImportBatch;
import com.tidsec.sarc_bakend.modules.uptime.domain.repository.UptimeImportRepository;

/** Al arrancar no hay trabajos vivos: un lote en curso se interrumpio y queda listo para reintentar. */
@Component
class InterruptedUptimeImportRecovery {

	private static final Logger log = LoggerFactory.getLogger(InterruptedUptimeImportRecovery.class);

	private final UptimeImportRepository imports;
    private final com.tidsec.sarc_bakend.modules.uptime.domain.repository.TemporalTransitionWorkRepository temporal;
    private final java.time.Clock clock;
    private final com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionRunRepository recognition;

	InterruptedUptimeImportRecovery(UptimeImportRepository imports,com.tidsec.sarc_bakend.modules.uptime.domain.repository.TemporalTransitionWorkRepository temporal,java.time.Clock clock,
			com.tidsec.sarc_bakend.modules.uptime.domain.repository.WeeklyRecognitionRunRepository recognition) {
		this.imports = imports;this.temporal=temporal;this.clock=clock;this.recognition=recognition;
	}

	@EventListener(ApplicationReadyEvent.class)
	@Transactional
	void markInterrupted() {
        for (var work:temporal.findInProgress()) {work.interrupt(clock.instant());temporal.save(work);}
        // Una ejecucion del reconocimiento en curso se interrumpio: queda lista para continuarla con «retry».
        for (var run:recognition.findRunning()) {
            run.interrupt(clock.instant());recognition.save(run);
            log.warn("Reconocimiento semanal {} interrumpido por reinicio", run.getId());
        }
		for (UptimeImportBatch batch : imports.findBatchesInProgress()) {
			batch.failBecauseInterrupted();
			imports.saveBatch(batch);
			log.warn("Lote de uptime {} interrumpido por reinicio", batch.getId());
		}
	}
}
