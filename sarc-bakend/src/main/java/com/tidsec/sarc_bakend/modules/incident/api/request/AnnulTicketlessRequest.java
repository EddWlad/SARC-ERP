package com.tidsec.sarc_bakend.modules.incident.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code POST /ticketless/{id}/annul}: el motivo es obligatorio. */
public record AnnulTicketlessRequest(
		@NotNull Long version,
		@Schema(nullable = true) @Size(max = 500) String reason) {
}
