package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

/** Estado de un punto de tendencia: 0 % es MEASURED; null es sin medicion o en revision (FR-133, FR-141). */
public enum TrendPointStatus {
	MEASURED, NO_MEASUREMENT, IN_REVIEW
}
