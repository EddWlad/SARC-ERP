package com.tidsec.sarc_bakend.modules.uptime.domain.repository;

import com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly.RecognitionEntry;

/** Puerto del libro del reconocimiento: solo agrega filas, nunca las cambia ni las borra (data-model §2.4). */
public interface WeeklyRecognitionLedgerRepository {

	void append(RecognitionEntry entry);

	/**
	 * Agrega la fila de una ejecucion si aun no esta (unica por ejecucion, lectura y version): un {@code retry} no la
	 * repite. Devuelve si la escribio.
	 */
	boolean appendIfAbsent(RecognitionEntry entry);

	/** Revision vigente de cada lectura: la validada o, si nunca se valido, la ultima. */
	java.util.Map<java.util.UUID, Integer> currentRevisions(java.util.Collection<java.util.UUID> measurementIds);

	/** Filas escritas por una ejecucion. */
	long countByRun(java.util.UUID runId);

	/** Huella de {@code upt_measurement} y {@code upt_measurement_revision}: ids, versiones, valores, fechas, estado. */
	String measurementsChecksum();
}
