package com.tidsec.sarc_bakend.modules.consumption.domain.model.session;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Evidencia observada de una candidata, incluida una sesion excluida o dada de baja. */
public record PhysicalSessionMatch(UUID id, long version, String scope, String externalSessionId, String connector, Instant startedAt,
		Instant endedAt, BigDecimal energyKwh, SessionState state, boolean deleted) { }
