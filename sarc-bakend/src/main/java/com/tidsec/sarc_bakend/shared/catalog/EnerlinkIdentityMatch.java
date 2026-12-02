package com.tidsec.sarc_bakend.shared.catalog;

import java.util.UUID;

/** Resultado para un par en un portal; solo UNIQUE devuelve equipo y asociacion verificable. */
public record EnerlinkIdentityMatch(Status status, EquipmentReference equipment, UUID identityId) {
	public enum Status { UNIQUE, AMBIGUOUS, NOT_VERIFIED, NOT_REGISTERED, INCOMPLETE }
}
