package com.tidsec.sarc_bakend.modules.uptime.domain.model.weekly;

/** Los cuatro estados entregados por Enerlink en minutos; null cuando la fuente solo informo el porcentaje. */
public record StateMinutes(Long available, Long occupied, Long fault, Long offline) {

	public boolean reported() {
		return available != null || occupied != null || fault != null || offline != null;
	}
}
