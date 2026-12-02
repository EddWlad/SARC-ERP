package com.tidsec.sarc_bakend.shared.catalog;

import java.text.Normalizer;
import java.util.Locale;

/** Como identifica una plataforma externa a un equipo: ambito (cuenta, sitio) e identificador. */
public record ExternalKey(String scope, String externalId) {

	public ExternalKey {
		scope = scope == null ? "" : scope.strip();
		externalId = externalId == null ? "" : externalId.strip();
	}

	/** Trae ambito e identificador: el par completo que exige una identidad de Enerlink. */
	public boolean isComplete() {
		return !scope.isEmpty() && !externalId.isEmpty();
	}

	/**
	 * Forma de comparar claves escritas a mano en las plataformas ("ESTACION 4", "Estación 4"): sin
	 * distinguir mayusculas, tildes ni espacios repetidos.
	 */
	public String comparable() {
		return normalizeComponent(scope) + "\u0000" + normalizeComponent(externalId);
	}

	/** La misma regla se aplica por separado a ACTIVO y CARGADOR. */
	public static String normalizeComponent(String text) {
		if (text == null) return "";
		String withoutAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		return withoutAccents.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
	}
}
