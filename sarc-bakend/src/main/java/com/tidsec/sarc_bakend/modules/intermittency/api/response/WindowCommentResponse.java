package com.tidsec.sarc_bakend.modules.intermittency.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

/** Comentario autorizado de una fila: {@code pair} es nulo si es el comun a todas sus ventanas (FR-023). */
public record WindowCommentResponse(@Schema(nullable = true) Integer pair, String text) {
}
