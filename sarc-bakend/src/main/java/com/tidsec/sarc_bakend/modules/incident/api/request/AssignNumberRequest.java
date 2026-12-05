package com.tidsec.sarc_bakend.modules.incident.api.request;

import jakarta.validation.constraints.NotNull;

/** Cuerpo de {@code POST /tickets/{id}/assign-number}: la version que leyo el cliente (feature 012). */
public record AssignNumberRequest(@NotNull Long version) {
}
