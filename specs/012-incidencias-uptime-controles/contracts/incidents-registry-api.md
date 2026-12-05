# Contrato: incidencias sin ticket y Registro unificado

**Base**: `/api/v1/incidents` (mismo controlador base de 010) | **Errores**: `application/problem+json` con `code` estable | **Spec**: FR-101 a FR-119

Permisos (se comprueban en el servicio con `@PreAuthorize`, también por acceso directo) [FR-119]:

| Operación | Administrador | Analista | Gerente, Supervisor, Asistente |
|-----------|:-:|:-:|:-:|
| Registrar, corregir, anular, agregar evidencia, abrir ticket | sí | sí | no (403) |
| Consultar Registro y detalle (sin anuladas) | sí | sí | sí |
| Ver anuladas | sí | sí | no (no aparecen) |

Toda operación de escritura audita con `AuditTrail`: `TICKETLESS_REGISTERED`, `TICKETLESS_CORRECTED`, `TICKETLESS_EVIDENCE_ADDED`, `TICKETLESS_ANNULLED`, `TICKETLESS_CONVERTED`.

---

## 1. Registrar incidencia sin ticket

`POST /ticketless`

```json
{
  "clientRequestId": "uuid",
  "elementClass": "EQUIPMENT",
  "equipmentId": "uuid",
  "connectorIds": ["uuid"],
  "chatbotScope": null,
  "siteElement": null,
  "incidentType": "CONNECTOR_STUCK",
  "description": "Conector no se liberaba al terminar la carga",
  "reportOrigin": "CHATBOT",
  "reportOriginDetail": null,
  "reportedAt": "2026-11-30T09:12:00-05:00",
  "outcome": "RESOLVED",
  "actionTaken": "Liberación remota siguiendo indicaciones de Enerlink por chat",
  "resolutionConfirmation": "El usuario confirmó por chat que retiró el conector",
  "resolvedAt": "2026-11-30T09:25:00-05:00",
  "noActionReason": null,
  "openTicketOverrideReason": null
}
```

- `elementClass`, `equipmentId`, `connectorIds`, `chatbotScope` y `siteElement` usan exactamente las formas de `CreateTicketRequest` (010).
- `reportOrigin` nulo se propone como `PLATFORM`, igual que en 010.
- `outcome = RESOLVED` exige `actionTaken`, `resolutionConfirmation` y `resolvedAt`; `NO_ACTION_REQUIRED` exige `noActionReason` y rechaza los otros tres.
- Evidencias: después del alta, con `POST /ticketless/{id}/evidence` (multipart, mismo límite y formatos de 010).

Respuestas:

| Código | Caso |
|--------|------|
| 201 | `TicketlessDetailResponse` (sección 4) |
| 200 | Reintento con el mismo `clientRequestId`: devuelve el registro existente |
| 422 `TICKETLESS_OUTCOME_FIELDS` | Faltan o sobran campos del resultado, con `fields[]` |
| 422 `TICKETLESS_FUTURE_TIME` | `reportedAt` o `resolvedAt` futuros [FR-105] |
| 422 `TICKETLESS_RESOLVED_BEFORE_REPORT` | `resolvedAt < reportedAt` |
| 422 (códigos vigentes de 010) | Elemento inválido o tipo no admitido para la clase, con los mismos códigos de `POST /tickets` |
| 409 `TICKET_OPEN_DUPLICATE` | Hay ticket abierto del mismo elemento y falta `openTicketOverrideReason`; incluye `openTickets[]` con `id` y `code`, como en 010 [FR-107] |

Funciona aunque la numeración no esté configurada [FR-106].

## 2. Corregir, anular y evidencias

`POST /ticketless/{id}/corrections`

```json
{ "version": 3, "justification": "Hora del aviso mal digitada",
  "changes": { "reportedAt": "2026-11-30T09:02:00-05:00" } }
```

Campos corregibles: `description`, `reportOrigin`, `reportOriginDetail`, `incidentType`, `reportedAt`, `outcome`, `actionTaken`, `resolutionConfirmation`, `resolvedAt`, `noActionReason`. El elemento no se corrige [FR-114]. Las reglas de la sección 1 se revalidan sobre el resultado.

`POST /ticketless/{id}/annul` → `{ "version": 3, "reason": "Registro duplicado de otro analista" }`

`POST /ticketless/{id}/evidence` (multipart `file`, `description` opcional)

| Código | Caso |
|--------|------|
| 200 | Detalle actualizado |
| 409 `TICKETLESS_VERSION_CONFLICT` | Otro usuario cambió el registro; se devuelve la versión vigente |
| 409 `TICKETLESS_NOT_EDITABLE` | Registro anulado o convertido |
| 422 `TICKETLESS_JUSTIFICATION_REQUIRED` | Falta justificación o motivo |

## 3. Abrir ticket desde una incidencia sin ticket

`POST /ticketless/{id}/open-ticket`

```json
{
  "clientRequestId": "uuid",
  "version": 3,
  "priority": null,
  "priorityReason": null,
  "t0": null,
  "t0Reason": null,
  "duplicateOverrideReason": null
}
```

- `t0` nulo usa `reportedAt` como T0 propuesto, con el motivo automático «Hora del aviso de la incidencia registrada sin ticket el {fecha}». Un `t0` distinto sigue 010 FR-018 y exige `t0Reason` [FR-111].
- `priority` nula usa la prioridad propuesta por el tipo; distinta exige `priorityReason` (010).
- Si el elemento ya tiene un ticket abierto se aplica el aviso de 010 FR-016 (`duplicateOverrideReason`).
- El elemento no se vuelve a validar contra el inventario: se usan las fotos `*_at_report` del registro. Si el equipo, conector o elemento del sitio quedó inactivo después de registrar sin ticket, la apertura se admite, porque el caso ya existía (caso límite «Equipo inactivo después de registrar sin ticket»).

Efecto en una transacción (research R4): número, ticket con `sourceTicketlessId`, evidencias enlazadas, evento `PRIOR_HANDLING`, incidencia `CONVERTED`.

| Código | Caso |
|--------|------|
| 201 | `TicketDetailResponse` de 010, con `sourceTicketless { id, registeredAt, registeredBy }` |
| 200 | Reintento con el mismo `clientRequestId`: el mismo ticket, sin consumir otro número |
| 409 `TICKETLESS_ALREADY_CONVERTED` | Ya tiene ticket (otra solicitud ganó); incluye `ticketId` y `ticketCode` [FR-113] |
| 409 `TICKETLESS_NOT_EDITABLE` | Incidencia anulada [FR-113] |
| 409 `TICKETLESS_VERSION_CONFLICT` | Versión desactualizada |
| 409 `TICKET_NUMBERING_NOT_CONFIGURED` / `TICKET_NUMBERING_ENVIRONMENT_MISMATCH` | Códigos vigentes de 010; no se consume número |
| 409 `TICKET_OPEN_DUPLICATE` | Ticket abierto del mismo elemento sin `duplicateOverrideReason` |

Garantías comprobables: un número por apertura exitosa; ningún número en un fallo; como máximo un ticket por incidencia (restricción `UNIQUE` en `inc_ticket.source_ticketless_id`).

## 4. Detalle

`GET /ticketless/{id}` → `TicketlessDetailResponse`

```json
{
  "id": "uuid", "status": "RECORDED", "outcome": "RESOLVED",
  "stateLabel": "Sin ticket · Resuelta",
  "element": { "class": "EQUIPMENT", "label": "ESTACIÓN 1 · Puesto 2", "network": "KIA", "connectors": [] },
  "incidentType": "CONNECTOR_STUCK", "reportOrigin": "CHATBOT", "reportOriginDetail": null,
  "description": "…", "reportedAt": "…", "actionTaken": "…", "resolutionConfirmation": "…",
  "resolvedAt": "…", "noActionReason": null,
  "convertedTicket": null,
  "annulment": null,
  "evidence": [ { "id": "uuid", "format": "PNG", "originalName": "chat.png", "uploadedAt": "…", "uploadedBy": "…" } ],
  "history": [ { "type": "REGISTERED", "recordedAt": "…", "recordedBy": "…", "justification": null, "details": {} } ],
  "version": 3,
  "permissions": { "canEdit": true, "canOpenTicket": true }
}
```

Si la incidencia está `CONVERTED`, `convertedTicket = { id, code, openedAt, openedBy }` y la interfaz redirige al ticket. Gerente, Supervisor y Asistente reciben 404 para una anulada.

## 5. Registro unificado

`GET /registry`

| Parámetro | Valores | Nota |
|-----------|---------|------|
| `record` | `ALL` (inicial), `TICKET`, `TICKETLESS` | FR-108 |
| `state` | `OPEN`, `CLOSED`, `TICKETLESS_RESOLVED`, `TICKETLESS_NO_ACTION`, `ANNULLED` (este solo para editores) | Varios separados por coma |
| `elementClass`, `incidentType`, `network`, `equipmentId`, `search` | iguales a `GET /tickets` | Se aplican a ambos casos |
| `priority`, `responsibleId`, `condition` | iguales a `GET /tickets` | Campos solo de tickets: dejan fuera las filas sin ticket |
| `from`, `to` | fechas | Sobre `reportedAt`, inicio inclusivo y fin exclusivo |
| `sort` | `REPORTED_AT` (inicial, desc), `CODE`, `STATE`, `TYPE`, `NETWORK`, `PRIORITY`, `RESPONSIBLE`, `LAST_ACTIVITY` | `CODE` y `PRIORITY` dejan las sin ticket al final (`NULLS LAST`) [FR-110] |
| `direction` | `ASC`, `DESC` | |
| `page`, `size` | `size` ≤ 100 | Igual que 010 |

`search` busca en código de ticket, etiqueta del elemento, descripción y, en sin ticket, acción y motivo.

Respuesta:

```json
{
  "items": [
    { "kind": "TICKETLESS", "id": "uuid", "code": null, "numberLabel": "Sin ticket",
      "state": "TICKETLESS_RESOLVED", "stateLabel": "Sin ticket · Resuelta",
      "elementLabel": "ESTACIÓN 1 · Puesto 2", "network": "KIA", "elementClass": "EQUIPMENT",
      "incidentType": "CONNECTOR_STUCK", "reportedAt": "…", "lastActivityAt": "…",
      "priority": null, "responsibleName": null }
  ],
  "page": 0, "size": 25, "totalElements": 42, "totalPages": 2,
  "notice": null
}
```

`notice = "Las incidencias sin ticket no tienen prioridad ni responsable"` cuando un filtro de solo tickets está activo y `record` incluye sin ticket.

`notice` vale además `TICKET_BEFORE_START` cuando `search` es un código de ticket anterior al número inicial configurado (aviso de 010, FR-061). Cada fila trae también `incidentTypeLabel`.

`GET /tickets` (010) se conserva sin cambios para quien lo usa (Control de tickets y reportes) [FR-115].

## 6. Rendimiento y concurrencia

- `GET /registry` con 5.000 tickets y 5.000 incidencias sin ticket: p95 < 1 s con los índices de [data-model.md §1.1](../data-model.md).
- Dos `open-ticket` simultáneos con distinto `clientRequestId`: uno 201 y otro 409 `TICKETLESS_ALREADY_CONVERTED`; la numeración avanza una sola vez.
- `open-ticket` repetido con el mismo `clientRequestId` tras un corte de red: 200 con el mismo ticket.
