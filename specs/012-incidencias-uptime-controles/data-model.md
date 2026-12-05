# Data Model: Incidencias con ticket opcional, Uptime semanal oficial y controles responsivos

**Feature**: `012-incidencias-uptime-controles` | **Date**: 2026-11-30 | **Plan**: [plan.md](plan.md) | **Research**: [research.md](research.md)

Dos migraciones nuevas y **aditivas**: `V024__incidencias_sin_ticket.sql` y `V025__uptime_informe_semanal_oficial.sql` (renumeradas el 2026-12-04: la V023 de `main` es la de Enerlink, Feature 014). Ninguna modifica ni reescribe datos existentes, y no se edita ninguna migración aplicada (Principio III). Los nombres son de diseño; la etapa de tareas puede ajustarlos sin cambiar reglas.

Convenciones heredadas de V021 y V013: identificadores `UUID` generados en la aplicación, `TIMESTAMPTZ` en UTC con presentación en `America/Guayaquil`, auditoría `created_*`/`updated_*`, `version BIGINT` para bloqueo optimista, `CHECK` con nombres `ck_<tabla>_<regla>` y restricciones que repiten las reglas del dominio, con una prueba que compara ambas.

---

## 1. Incidencias (V024)

> **Sustituido el 2026-12-05.** La incidencia sin ticket es un `inc_ticket` con `ticket_number` nulo y `number_assigned_at` (V026), con el mismo flujo que un ticket. V027 retira las tablas `inc_ticketless_*` y `inc_ticket.source_ticketless_id` descritas abajo; esta sección queda como registro histórico.

### 1.1 `inc_ticketless_incident` — Incidencia sin ticket

| Columna | Tipo | Nulo | Regla |
|---------|------|------|-------|
| `id` | UUID | no | PK |
| `client_request_id` | UUID | no | `UNIQUE`; reintento idempotente del registro [FR-106] |
| `status` | VARCHAR(10) | no | `RECORDED`, `ANNULLED`, `CONVERTED` |
| `outcome` | VARCHAR(20) | no | `RESOLVED`, `NO_ACTION_REQUIRED` [FR-104, Q1] |
| `element_class` | VARCHAR(20) | no | `EQUIPMENT`, `CHATBOT_SERVICE`, `SITE_ELEMENT` [FR-103a] |
| `equipment_id` … `maps_url_at_report` | | | Las mismas columnas de elemento de `inc_ticket` (`equipment_id`, `equipment_label_at_report`, `network_at_report`, `infrastructure_type_at_report`, `chatbot_scope`, `site_element_kind`, `element_name`, `reference_equipment_id`, `manual_site_name`, `manual_location`, `manual_maps_url`, `site_label_at_report`, `location_at_report`, `maps_url_at_report`). Las fotos `*_at_report` se toman al registrar, como `*_at_t0` en 010 [FR-103] |
| `incident_type` | VARCHAR(40) | no | Mismo catálogo y `CHECK` tipo-clase de `inc_ticket` [FR-103a] |
| `report_origin`, `report_origin_detail` | VARCHAR(20), VARCHAR(200) | no / sí | Mismos valores y regla «Otro exige detalle» |
| `description` | VARCHAR(500) | no | |
| `reported_at` | TIMESTAMPTZ | no | Hora del aviso; no futura [FR-103, FR-105] |
| `action_taken` | VARCHAR(500) | sí | Obligatoria si `RESOLVED` |
| `resolution_confirmation` | VARCHAR(300) | sí | Cómo se confirmó la solución; obligatoria si `RESOLVED` |
| `resolved_at` | TIMESTAMPTZ | sí | Obligatoria si `RESOLVED`; `≥ reported_at`; no futura |
| `no_action_reason` | VARCHAR(500) | sí | Obligatorio si `NO_ACTION_REQUIRED` |
| `duplicate_key` | VARCHAR(200) | no | `DuplicateKey.of(element)` de 010; sirve al aviso de ticket abierto [FR-107] |
| `open_ticket_override_reason` | VARCHAR(300) | sí | Si el analista registra sin ticket habiendo un ticket abierto del mismo elemento |
| `converted_ticket_id` | UUID | sí | FK `inc_ticket(id)`; `UNIQUE`; obligatorio si `CONVERTED` |
| `converted_at`, `converted_by` | TIMESTAMPTZ, UUID | sí | Obligatorios si `CONVERTED` [FR-112] |
| `annulled_at`, `annulled_by`, `annul_reason` | TIMESTAMPTZ, UUID, VARCHAR(500) | sí | Obligatorios si `ANNULLED` [FR-114] |
| `created_at`, `updated_at`, `created_by`, `updated_by`, `version` | | | Auditoría y bloqueo optimista |

Restricciones:

- `ck_inc_ticketless_outcome`: `RESOLVED` ⇒ `action_taken`, `resolution_confirmation` y `resolved_at` no nulos y `no_action_reason` nulo; `NO_ACTION_REQUIRED` ⇒ `no_action_reason` no nulo y los tres anteriores nulos. Textos con `length(btrim(x)) > 0`.
- `ck_inc_ticketless_resolved_after`: `resolved_at IS NULL OR resolved_at >= reported_at`.
- `ck_inc_ticketless_status`: `CONVERTED` ⇔ `converted_ticket_id` y `converted_at` no nulos; `ANNULLED` ⇔ `annulled_at` y `annul_reason` no nulos; nunca ambos.
- Copia de `ck_inc_ticket_class`, `_network`, `_infrastructure`, `_chatbot_scope`, `_site_kind`, `_origin`, `_origin_detail`, `_type` y `_type_class`, y de las reglas de columnas por clase.

Índices: `(reported_at DESC)` para el Registro, `(status, reported_at)` para el conteo, `(duplicate_key) WHERE status = 'RECORDED'`, `(equipment_id)`.

### 1.2 `inc_ticketless_connector`

Igual que `inc_ticket_connector`: `(incident_id, connector_id)` PK compuesta. Conectores o puestos afectados del equipo [FR-103].

### 1.3 `inc_ticketless_event` — historia de solo anexión

| Columna | Tipo | Regla |
|---------|------|-------|
| `id` | UUID | PK |
| `incident_id` | UUID | FK, no nulo |
| `type` | VARCHAR(20) | `REGISTERED`, `DATA_CORRECTED`, `EVIDENCE_ADDED`, `ANNULLED`, `CONVERTED` |
| `recorded_at`, `recorded_by` | TIMESTAMPTZ, UUID | Momento real y autor |
| `justification` | VARCHAR(500) | Obligatoria para `DATA_CORRECTED` y `ANNULLED` |
| `details` | JSONB | Valores anteriores y nuevos; para `CONVERTED`, `ticketId` y `ticketCode` |

Sin `UPDATE` ni `DELETE` desde la aplicación [FR-119].

### 1.4 `inc_ticketless_evidence`

Mismas columnas que `inc_evidence` sin `event_id` ni `communication_id`: `incident_id`, `storage_ref`, `format`, `size_bytes`, `sha256`, `original_name`, `uploaded_by`, `uploaded_at`, con los mismos `CHECK`. Carpeta de almacenamiento `incidents/evidence/ticketless/{incidentId}/{evidenceId}`.

### 1.5 Cambios en tablas de 010

- `inc_ticket.source_ticketless_id UUID NULL REFERENCES inc_ticketless_incident (id)`, con `CONSTRAINT uq_inc_ticket_source_ticketless UNIQUE (source_ticketless_id)`. Garantiza en la base que una incidencia genera como máximo un ticket [FR-113].
- `ck_inc_event_type`: se elimina y se vuelve a crear con la lista de V021 más `PRIOR_HANDLING` («Gestión previa sin ticket»). Cambio aditivo en una migración nueva [FR-111, FR-112].
- `inc_evidence`: sin cambios de columnas. Las evidencias copiadas en la apertura son filas nuevas con `purpose = 'INITIAL'` y el mismo `storage_ref` y `sha256`.

### 1.6 Agregado `TicketlessIncident` (dominio, sin Spring)

```text
RECORDED ──correct(justificación)──▶ RECORDED      (outcome puede cambiar; reglas de FR-104 se revalidan)
RECORDED ──addEvidence──▶ RECORDED
RECORDED ──annul(motivo)──▶ ANNULLED               (final)
RECORDED ──openTicket(ticketId)──▶ CONVERTED       (final)
```

- `ANNULLED` y `CONVERTED` no admiten corrección, evidencia ni otra apertura (409 `TICKETLESS_NOT_EDITABLE`).
- El elemento afectado no se corrige: se anula y se registra otra incidencia (R7).
- Reutiliza `AffectedElement`, `ElementClass`, `IncidentType.allowedFor`, `ReportOrigin`, `DuplicateKey` y `ElementLabelComposer` de 010.

### 1.7 Ticket abierto desde una incidencia

| Dato del ticket | Valor |
|-----------------|-------|
| Número y código | Siguiente de la numeración, tomado en la transacción de apertura [FR-111, FR-113] |
| Elemento, conectores, tipo, origen, descripción | Copia de la incidencia |
| Fotos `*_at_t0` | Datos del inventario a la hora del aviso, iguales a `*_at_report` |
| T0 del primer episodio | `reported_at`, retroactivo, con el motivo automático de R4; modificable después según 010 FR-018 |
| Prioridad, responsable | Reglas de 010 (prioridad propuesta por la versión de referencia vigente; responsable = quien abre) |
| `created_at` | Hora de apertura del ticket |
| `source_ticketless_id` | Id de la incidencia |
| Evento `PRIOR_HANDLING` | `occurred_at` = `resolved_at` o `reported_at`; `recorded_at` y `recorded_by` del registro original; `details` = resultado, acción, confirmación o motivo, número de evidencias |

Los hitos T1–T4 quedan vacíos hasta que se registren por el flujo de 010.

### 1.8 Registro unificado (proyección de lectura, sin tabla)

| Campo | Ticket | Sin ticket |
|-------|--------|------------|
| `kind` | `TICKET` | `TICKETLESS` |
| `id` | `inc_ticket.id` | `inc_ticketless_incident.id` |
| `code` | `ticket_code` | `null` |
| `state` | `OPEN`, `CLOSED` | `TICKETLESS_RESOLVED`, `TICKETLESS_NO_ACTION`, `ANNULLED` |
| `elementLabel`, `network`, `elementClass`, `incidentType` | columnas de 010 | columnas equivalentes |
| `reportedAt` | T0 del primer episodio | `reported_at` |
| `lastActivityAt` | `last_activity_at` | `updated_at` |
| `priority`, `responsibleName` | valores | `null` |

Excluye `CONVERTED` siempre (aparece solo el ticket) y `ANNULLED` para usuarios sin permiso de edición [FR-108, FR-109, FR-113].

### 1.9 Conteo de incidencias sin ticket (proyección del reporte de gestión)

`TicketlessCounts { total, resolved, noActionRequired, byType: Map<IncidentType, Integer> }` en `ManagementData`, calculado con el `cutOff` y los filtros del reporte según R6. `total = resolved + noActionRequired` y `Σ byType = total` son invariantes comprobadas en pruebas [FR-116, SC-104].

---

## 2. Uptime (V025)

### 2.1 Cambios en `upt_measurement_revision` y `upt_import_row`

| Columna | Tipo | Regla |
|---------|------|-------|
| `states_reported` | BOOLEAN NOT NULL DEFAULT TRUE | `FALSE` solo con `uptime_basis = 'REPORTED_PERCENT'`, lectura semanal (precisión `REFERENCE_WEEK`, o `KNOWN_RANGE` con `period_type = 'ROLLING_7D'` y `reference_week`) y los cuatro estados nulos. Todas las filas existentes quedan `TRUE`, igual que hoy [FR-145] |

`ck_upt_revision_states_reported`: `states_reported OR (available_minutes IS NULL AND occupied_minutes IS NULL AND fault_minutes IS NULL AND offline_minutes IS NULL AND reported_percent IS NOT NULL)`.

### 2.2 `upt_weekly_review_decision` — decisión sobre un caso semanal

| Columna | Tipo | Regla |
|---------|------|-------|
| `id` | UUID | PK |
| `connector_id` | UUID | no nulo |
| `reference_week` | DATE | lunes; `CHECK (extract(isodow from reference_week) = 1)` |
| `case_reason` | VARCHAR(24) | `DUPLICATE`, `NO_REFERENCE_WEEK`, `INCOHERENT_WEEK` [FR-123] |
| `action` | VARCHAR(20) | `CHOOSE`, `ASSIGN_WEEK`, `KEEP_PROVISIONAL` |
| `chosen_measurement_id` | UUID | obligatorio si `CHOOSE` |
| `chosen_route` | VARCHAR(12) | `CAPTURE`, `REPORT_FILE`; obligatorio si la decisión viene de un lote [FR-124] |
| `candidate_snapshot` | JSONB | arreglo `[{measurementId, validatedRevisionId, revision, percent}]` ordenado por id; `validatedRevisionId` es la revisión validada vigente de cada candidata |
| `justification` | VARCHAR(500) | obligatoria |
| `decision_batch_id` | UUID | mismo valor en todas las filas de un lote; la justificación se copia en cada fila |
| `superseded_at` | TIMESTAMPTZ | se llena cuando una decisión posterior del mismo par la reemplaza |
| `decided_at`, `decided_by` | TIMESTAMPTZ, UUID | |

Índice único parcial `(connector_id, reference_week) WHERE superseded_at IS NULL`: una decisión vigente por par.

Regla de vigencia (en `WeeklyOfficialPolicy`): la decisión aplica solo si el conjunto actual de candidatas, con su revisión validada vigente, es igual a `candidate_snapshot`. Si no, el par vuelve a `IN_REVIEW` y la decisión se muestra como «Decisión anterior, candidatas cambiaron». Una corrección registrada y aún no validada no cambia la revisión validada vigente (005 FR-021), así que no invalida la decisión; la invalida cuando se valida [FR-124, caso límite «Corrección de una lectura oficial»]. La comparación no usa el `version` de bloqueo optimista de `upt_measurement`, que sube con cualquier escritura.

### 2.3 `upt_weekly_recognition_run` — ejecución del reconocimiento histórico

| Columna | Tipo | Regla |
|---------|------|-------|
| `id` | UUID | PK |
| `policy_version` | VARCHAR(20) | `012-WEEKLY-1` |
| `request_key` | VARCHAR(80) | `UNIQUE`; viene de `Idempotency-Key` |
| `status` | VARCHAR(12) | `QUEUED`, `RUNNING`, `COMPLETED`, `FAILED`, `INTERRUPTED`, `REVOKED` |
| `attempt` | INTEGER | sube con cada reintento |
| `scope_from`, `scope_to` | DATE | rango de semanas evaluado |
| `summary` | JSONB | resumen de FR-126: por semana y motivo, histograma del margen (R9, quickstart §B3) |
| `before_checksum`, `after_checksum` | CHAR(64) | huella de las mediciones antes y después (deben ser iguales) |
| `failure_reason` | VARCHAR(20) | `CHECKSUM_CHANGED` o `ERROR`; obligatorio con `FAILED`, nulo en los demás estados |
| `started_at`, `finished_at`, `requested_by`, `revoked_at`, `revoked_by`, `revoke_reason` | | |

Índice único parcial `(policy_version) WHERE status <> 'REVOKED'`: una sola ejecución no revocada por versión de política. `INTERRUPTED` y `FAILED` siguen ocupando el lugar hasta continuarse con `retry` o revocarse; para empezar de cero se revoca la ejecución y se crea otra con una clave nueva.

Transiciones: `QUEUED → RUNNING → COMPLETED`; `RUNNING → INTERRUPTED` (al arrancar la aplicación); `RUNNING → FAILED` con `failure_reason = CHECKSUM_CHANGED` (huella final distinta) o `ERROR` (cualquier otra falla); `INTERRUPTED → RUNNING` y `FAILED (ERROR) → RUNNING` (`retry`, sube `attempt`); `QUEUED | RUNNING | INTERRUPTED | FAILED | COMPLETED → REVOKED` (`revoke`, con motivo). `REVOKED` es final.

Una ejecución `FAILED (CHECKSUM_CHANGED)` no admite `retry` (409 `UPTIME_RECOGNITION_RETRY_NOT_ALLOWED`): su huella inicial ya no representa las mediciones, porque alguien las cambió durante la ejecución (validación, corrección, exclusión o importación hechas por un usuario). Se revoca y se vuelve a aplicar con una clave nueva, que toma una huella inicial nueva. Para evitarlo, el Administrador ejecuta el reconocimiento fuera del horario de captura (quickstart §F). Las operaciones de los analistas no se bloquean durante la ejecución. `QUEUED | RUNNING | INTERRUPTED | FAILED | COMPLETED → REVOKED` (`revoke`, con motivo). `REVOKED` es final.

### 2.4 `upt_weekly_recognition_entry` — libro por lectura

| Columna | Tipo | Regla |
|---------|------|-------|
| `id` | UUID | PK |
| `run_id` | UUID | FK nulo; nulo para las entradas de la operación diaria |
| `measurement_id`, `measurement_version`, `revision` | UUID, BIGINT, INTEGER | lectura evaluada |
| `connector_id`, `reference_week` | UUID, DATE | par resultante (nulo si no hay semana) |
| `policy_version` | VARCHAR(20) | |
| `outcome` | VARCHAR(16) | `OFFICIAL`, `IN_REVIEW`, `NOT_ELIGIBLE` |
| `reason` | VARCHAR(32) | `DUPLICATE`, `NO_REFERENCE_WEEK`, `INCOHERENT_WEEK`, `NOT_VALIDATED`, `HAS_OBSERVATIONS`, `EXCLUDED`, `OUT_OF_SCOPE`, `NOT_WEEKLY`, `WEEK_NOT_CLOSED`, `WINDOW_MARGIN` |
| `margin_days` | NUMERIC(6,2) | días entre el fin de la semana y `period_end` (captura) |
| `trigger` | VARCHAR(20) | `HISTORICAL_RUN`, `VALIDATION`, `CORRECTION`, `EXCLUSION`, `RESTORATION`, `IMPORT_CONFIRMED`, `REVIEW_DECISION` |
| `recorded_at`, `recorded_by` | | |

Unicidad:

- `UNIQUE (run_id, measurement_id, measurement_version) WHERE run_id IS NOT NULL`: un `retry` de la misma ejecución no duplica filas, y una ejecución nueva tras revocar o fallar escribe las suyas sin chocar con las de la anterior [FR-121, FR-126].
- Las filas de validación, corrección, exclusión, restauración y confirmación de importación se escriben solo con el reconocimiento habilitado (ejecución `COMPLETED`). Las de `REVIEW_DECISION` se escriben siempre, porque los casos se pueden decidir antes de aplicar el reconocimiento.
- Las filas de la operación diaria (`run_id` nulo) no llevan restricción única: se escriben en la misma transacción que la operación que las causa (validación, corrección, exclusión, restauración, confirmación de importación o decisión), cuya propia idempotencia evita repeticiones. Así una misma versión de lectura puede tener, por ejemplo, dos decisiones sucesivas.
- Las filas de una ejecución revocada se conservan como historia. La consulta del libro toma las de la ejecución `COMPLETED` vigente y las diarias.

### 2.5 Política `WeeklyOfficialPolicy` (dominio, sin Spring)

Entrada: hechos de medición del rango (`MeasurementFact` ampliado con `referenceWeek`, `periodPrecision`, `statesReported`, `observations`, `excluded`, `version` y `validatedRevisionId`) y decisiones vigentes. Salida por par conector-semana:

```text
WeeklyPair {
  connectorId, referenceWeek,
  status: OFFICIAL | IN_REVIEW | NO_MEASUREMENT,
  reviewReason: DUPLICATE | NO_REFERENCE_WEEK | INCOHERENT_WEEK | null,
  measurementId (si OFFICIAL),
  route: CAPTURE | REPORT_FILE,
  percent: BigDecimal (escala 4) | null,
  provenance: REPORTED | DERIVED_FROM_STATES,
  states: {available, occupied, fault, offline} | "No informado"
}
```

Reglas:

1. Elegibilidad por lectura: FR-120.1–4 y .6 (R8). `period_end` de captura dentro de `[domingo 24:00, domingo 24:00 + 7 días]`; si no, `INCOHERENT_WEEK`.
2. Una lectura elegible ⇒ `OFFICIAL`. Más de una ⇒ `IN_REVIEW/DUPLICATE`, salvo decisión vigente `CHOOSE`.
3. Captura semanal validada sin `reference_week` ⇒ `IN_REVIEW/NO_REFERENCE_WEEK` (se lista por medición, no por par).
4. Sin lecturas ⇒ `NO_MEASUREMENT` («Sin medición», nunca 0) [FR-141].
5. `KEEP_PROVISIONAL` vigente ⇒ la lectura queda fuera de lo oficial y no crea `IN_REVIEW`.
6. Una lectura `PENDING`, con observaciones, excluida o `SUPERSEDED` nunca llega a `OFFICIAL` (SC-106).

### 2.6 Cifras derivadas (`WeeklyOfficialCalculator`)

| Cifra | Fórmula | Redondeo |
|-------|---------|----------|
| Porcentaje del par | `reported_percent` si existe; si no, `UptimeFormula` con los cuatro estados | se guarda la escala 4; se presenta a 2 `HALF_UP` |
| Semana (alcance filtrado) | media aritmética de los pares `OFFICIAL` de esa semana | 2 `HALF_UP` al final |
| Rango de varias semanas | media aritmética de **todos** los pares `OFFICIAL` del rango | 2 `HALF_UP` al final; 100, 90, 50 ⇒ 80,00 [FR-131] |
| Cobertura | pares `OFFICIAL` / pares esperados (conectores en alcance × semanas) | entero `%` |
| En revisión | número de pares `IN_REVIEW` del alcance | — |

La semana calendario exacta sigue con `UptimeCalculator` y `officialUnits` de 005 sin cambios [FR-132].

### 2.7 Punto de tendencia

```text
TrendPoint { weekStart: LocalDate, method: ENERLINK_WEEKLY_REPORT | EXACT_CALENDAR_WEEK,
             value: BigDecimal | null, status: MEASURED | NO_MEASUREMENT | IN_REVIEW,
             coverage: int, pairs: int }
```

`value = 0.00` con `MEASURED` es una caída; `value = null` es «Sin medición» o «En revisión» [FR-133, FR-141].

### 2.8 Observaciones nuevas de `MeasurementRules`

| Código | Validable | Campo | Mensaje (es-EC) |
|--------|-----------|-------|-----------------|
| `ZERO_PERCENT_WITH_UPTIME_STATES` | no | `availableMinutes` / `occupiedMinutes` | «Con 0 % informado, Disponible debería ser 0 h; se digitó {valor}.» (o Ocupado) |
| `FULL_OFFLINE_WITH_PERCENT` | no | `reportedPercent` | «Con toda la semana fuera de línea, el porcentaje debería ser 0 %; se digitó {valor}.» |

Se suman a los códigos vigentes. Cada observación lleva `field` y `expected` para mostrarse junto al campo (R15) [FR-146].

### 2.9 Lista de semanas (proyección, sin tabla)

```text
WeekOption { weekStart: LocalDate (lunes), weekEnd: LocalDate (domingo), label: "23 nov – 29 nov 2026",
             hasReadings: boolean, officialStatus: OFFICIAL | IN_REVIEW | PARTIAL | NONE }
```

`DASHBOARD`: semanas con lecturas según filtros. `CAPTURE`: 12 últimas semanas cerradas, con o sin lecturas [FR-151].

---

## 3. Trazabilidad entidad → requisito

| Entidad | Requisitos | Historias | Éxito |
|---------|------------|-----------|-------|
| `inc_ticketless_incident` y relacionadas | FR-101–FR-107, FR-114, FR-119 | US1 | SC-101, SC-102 |
| Registro unificado | FR-108–FR-110 | US2 | SC-103 |
| `source_ticketless_id`, `PRIOR_HANDLING` | FR-111–FR-113 | US2 | SC-103 |
| `TicketlessCounts` | FR-116–FR-118 | US6 | SC-104 |
| `WeeklyOfficialPolicy`, `upt_weekly_recognition_*` | FR-120–FR-122, FR-125, FR-126 | US3, US4 | SC-105, SC-106, SC-107 |
| `upt_weekly_review_decision` | FR-123, FR-124 | US4 | SC-106 |
| `WeeklyOfficialCalculator`, `TrendPoint` | FR-129–FR-135 | US3 | SC-108, SC-110 |
| Captura de 24 horas (sin cambios de datos) | FR-136 | US3 | SC-111 |
| `states_reported`, observaciones nuevas | FR-140–FR-146 | US5 | SC-109 |
| `WeekOption` | FR-150–FR-153 | US7 | SC-112 |
