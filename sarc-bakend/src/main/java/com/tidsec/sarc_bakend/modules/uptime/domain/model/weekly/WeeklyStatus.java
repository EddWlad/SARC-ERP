package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

/** Estado de un par conector-semana en el informe semanal oficial (FR-120, data-model §2.5). */
public enum WeeklyStatus {
	/** Una lectura elegible e inequivoca. */
	OFFICIAL,
	/** Hay lectura o lecturas, pero un analista debe decidir antes de que entren a la cifra oficial. */
	IN_REVIEW,
	/** Ninguna lectura: «Sin medicion», nunca 0 % (FR-141). */
	NO_MEASUREMENT
}
