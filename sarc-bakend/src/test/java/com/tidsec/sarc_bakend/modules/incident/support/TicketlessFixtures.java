package com.tidsec.sarc_bakend.modules.incident.support;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.tidsec.sarc_bakend.support.Feature010Fixtures;

/**
 * Datos de la feature 012 para incidencias sin ticket (escenarios A1 a A3 de {@code quickstart.md}). Reutiliza el
 * inventario sintetico de {@link Feature010Fixtures}: {@link #STATION_ONE} es la electrolinera KIA de dos
 * conectores (el «puesto 2» es el conector de posicion 2) y {@link #WALLBOX} el punto de carga de un conector.
 * Todos los textos son sinteticos; el reloj de los escenarios es {@link #FIXED_NOW}.
 */
public final class TicketlessFixtures {

	/** Reloj fijo de los escenarios, un lunes a media manana en America/Guayaquil. */
	public static final OffsetDateTime FIXED_NOW = OffsetDateTime.of(2026, 11, 30, 10, 0, 0, 0, ZoneOffset.ofHours(-5));
	public static final OffsetDateTime REPORTED_AT = FIXED_NOW.minusMinutes(48);
	public static final OffsetDateTime RESOLVED_AT = FIXED_NOW.minusMinutes(35);

	public static final UUID STATION_ONE = Feature010Fixtures.KIA_STATION;
	public static final UUID WALLBOX = Feature010Fixtures.JAC_POINT;
	public static final UUID STATION_ONE_SLOT_2 = Feature010Fixtures.connectorId(STATION_ONE, 2);
	public static final UUID WALLBOX_SLOT_1 = Feature010Fixtures.connectorId(WALLBOX, 1);

	public static final String ACTION_RELEASE = "Liberacion remota siguiendo las indicaciones del proveedor por chat";
	public static final String CONFIRM_RELEASE = "El usuario confirmo por chat que retiro el conector";
	public static final String ACTION_STOP_LOAD = "Detencion remota de la carga desde la plataforma Wallbox";
	public static final String CONFIRM_STOP_LOAD = "La plataforma mostro la carga detenida y el conector liberado";
	public static final String NO_ACTION_REASON = "El usuario consulto una duda y el equipo estaba operando con normalidad";

	private TicketlessFixtures() {
	}

	/** ISO-8601 con segundos siempre: {@code OffsetDateTime.toString()} los omite cuando son cero y Jackson no los acepta. */
	public static String iso(OffsetDateTime time) {
		return java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(time);
	}

	/** A1: conector 2 de la ESTACION 1 liberado con indicaciones del proveedor por chat. */
	public static String stationConnectorReleased(UUID request) {
		return body(request, equipment(STATION_ONE, List.of(STATION_ONE_SLOT_2)), "CONNECTOR_STUCK",
				"Conector no se liberaba al terminar la carga", "CHATBOT", resolved(ACTION_RELEASE, CONFIRM_RELEASE));
	}

	/** A2: carga detenida de forma remota desde Wallbox, con liberacion confirmada. */
	public static String wallboxLoadStopped(UUID request) {
		return body(request, equipment(WALLBOX, List.of(WALLBOX_SLOT_1)), "CONNECTOR_STUCK",
				"Carga que no terminaba", "PLATFORM", resolved(ACTION_STOP_LOAD, CONFIRM_STOP_LOAD));
	}

	/** A3: servicio de chatbot, otra clase de elemento y otro tipo, resuelto sin ticket. */
	public static String chatbotResolved(UUID request) {
		return body(request, "\"elementClass\":\"CHATBOT_SERVICE\"", "CHATBOT_SERVICE_FAILURE",
				"Chatbot sin respuesta unos minutos", "PLATFORM", resolved("Reinicio del servicio", "Respuesta normal"));
	}

	/** A4: «Sin accion requerida», con motivo y sin accion ni confirmacion. */
	public static String noActionRequired(UUID request) {
		return body(request, equipment(STATION_ONE, List.of(STATION_ONE_SLOT_2)), "CONNECTOR_STUCK",
				"Consulta del usuario", "PLATFORM",
				"\"outcome\":\"NO_ACTION_REQUIRED\",\"noActionReason\":\"" + NO_ACTION_REASON + "\"");
	}

	public static String equipment(UUID equipment, List<UUID> connectors) {
		return "\"elementClass\":\"EQUIPMENT\",\"equipmentId\":\"%s\",\"connectorIds\":%s".formatted(equipment,
				"[" + String.join(",", connectors.stream().map(id -> "\"" + id + "\"").toList()) + "]");
	}

	public static String resolved(String action, String confirmation) {
		return "\"outcome\":\"RESOLVED\",\"actionTaken\":\"%s\",\"resolutionConfirmation\":\"%s\",\"resolvedAt\":\"%s\""
				.formatted(action, confirmation, iso(RESOLVED_AT));
	}

	/** Cuerpo completo de {@code POST /ticketless}; {@code outcomeFields} y {@code element} son fragmentos sin llaves. */
	public static String body(UUID request, String element, String type, String description, String origin,
			String outcomeFields) {
		return "{\"clientRequestId\":\"%s\",%s,\"incidentType\":\"%s\",\"description\":\"%s\",\"reportOrigin\":\"%s\",\"reportedAt\":\"%s\",%s}"
				.formatted(request, element, type, description, origin, iso(REPORTED_AT), outcomeFields);
	}
}
