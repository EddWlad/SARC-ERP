package com.tidsec.sarc_bakend.modules.uptime.api.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code POST /weekly-official/recognition/{runId}/revoke}: el motivo es obligatorio. */
public record RevokeRecognitionRequest(@NotBlank @Size(max = 500) String reason) {
}
