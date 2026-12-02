package com.tidsec.sarc_bakend.shared.error;

import java.util.Map;

/** Entrada sintacticamente valida pero fuera del contrato de la peticion. */
public final class InvalidRequestException extends SarcException {
	public InvalidRequestException(String code, String message) { super(code, message, Map.of()); }
}
