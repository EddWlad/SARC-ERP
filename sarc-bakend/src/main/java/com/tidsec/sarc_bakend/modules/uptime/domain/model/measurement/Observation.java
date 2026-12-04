package com.tidsec.sarc_bakend.modules.uptime.domain.model.measurement;

/** Hallazgo que deja la medicion observada. Las no validables exigen corregir el dato antes. */
public enum Observation {

	SUM_BELOW_DURATION(true),
	PERCENT_MISMATCH(true),
	SUM_ABOVE_DURATION(false),
	SUM_ZERO(false),
	PERCENT_OUT_OF_RANGE(false),
	DURATION_INVALID(false),
	WINDOW_DURATION_MISMATCH(false),
	/** 0 % informado con Disponible u Ocupado mayor que 0 (Feature 012, FR-146). */
	ZERO_PERCENT_WITH_UPTIME_STATES(false),
	/** Fuera de linea igual a la duracion con un porcentaje mayor que 0 (Feature 012, FR-146). */
	FULL_OFFLINE_WITH_PERCENT(false);

	private final boolean validatable;

	Observation(boolean validatable) {
		this.validatable = validatable;
	}

	public boolean validatable() {
		return validatable;
	}
}
