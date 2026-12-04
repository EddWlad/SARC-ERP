# Contrato: Informe semanal oficial, revisión semanal y reconocimiento del histórico

**Base**: `/api/v1/uptime` | **Errores**: `application/problem+json` con `code` estable | **Spec**: FR-120 a FR-137, FR-140 a FR-146, FR-150 a FR-152

Permisos [FR-137]:

| Operación | Administrador | Analista | Gerente, Supervisor, Asistente |
|-----------|:-:|:-:|:-:|
| Capturar, corregir, validar (vigente) | sí | sí | no |
| Ver cifras oficiales, cobertura y número de pares en revisión | sí | sí | sí |
| Ver casos semanales y justificaciones; decidir | sí | sí | no (403) |
| Simular, aplicar, reintentar o revocar el reconocimiento histórico | sí | no | no |

---

## 1. Lista de semanas

`GET /weeks?purpose=DASHBOARD|CAPTURE&network=&type=&brand=&equipmentId=&connectorId=`

| `purpose` | Contenido | Orden |
|-----------|-----------|-------|
| `DASHBOARD` | Semanas lunes-domingo con al menos una lectura semanal (oficial, en revisión o provisional de 7 días) o una semana exacta calculable, según los filtros | más reciente primero |
| `CAPTURE` | Las 12 últimas semanas cerradas, con o sin lecturas, para el conector elegido si viene `connectorId` | más reciente primero |

```json
{
  "weeks": [
    { "weekStart": "2026-11-23", "weekEnd": "2026-11-29", "label": "23 nov – 29 nov 2026",
      "hasReadings": true, "officialStatus": "OFFICIAL" }
  ],
  "defaultWeek": "2026-11-23"
}
```

`officialStatus`: `OFFICIAL` (todos los pares con lectura son oficiales), `PARTIAL`, `IN_REVIEW`, `NONE`. Lista vacía con `defaultWeek = null` [US7-5].

`defaultWeek` es siempre la primera semana de la lista devuelta: con `DASHBOARD`, la más reciente con datos para los filtros, que el selector de «Últimos 7 días» toma al elegir ese chip [FR-151]; con `CAPTURE`, la última semana cerrada. No es la apertura del tablero: «Más reciente» elige la semana más reciente con cifra oficial de cualquiera de los dos métodos y la calcula `GET /summary` [FR-134]. Para semanas más antiguas, Captura envía cualquier lunes de una semana cerrada; el servidor valida con `UPTIME_WEEK_NOT_CLOSED` o `UPTIME_WEEK_NOT_ALIGNED`.

## 2. Captura del «Informe semanal oficial»

`POST /measurements` amplía `RegisterMeasurementRequest` sin romper a los clientes actuales:

| Campo | Cambio |
|-------|--------|
| `captureMode` | Nuevo, opcional: `RANGE` (por defecto, comportamiento vigente) o `WEEKLY_REPORT` |
| `periodStart`, `periodEnd` | Obligatorios con `RANGE`. Con `WEEKLY_REPORT` son opcionales: si vienen (con segundos) la lectura es `KNOWN_RANGE` + `ROLLING_7D` + `referenceWeek`; si no, `REFERENCE_WEEK` con «Horario real no informado» [FR-127, FR-128] |
| `referenceWeek` | Obligatorio con `WEEKLY_REPORT`: lunes de una semana cerrada |
| `availableMinutes` … `offlineMinutes` | Pasan a anulables solo con `statesReported = false` |
| `statesReported` | Nuevo, por defecto `true`. `false` exige `reportedPercent` y los cuatro estados nulos [FR-145] |

Ejemplos de US5:

```json
{ "captureMode": "WEEKLY_REPORT", "connectorId": "uuid", "source": "ENERLINK", "periodType": "ROLLING_7D",
  "referenceWeek": "2026-11-09", "statesReported": true,
  "availableMinutes": 0, "occupiedMinutes": 0, "faultMinutes": 0, "offlineMinutes": 10080,
  "reportedPercent": 0, "origin": "MANUAL" }
```

```json
{ "captureMode": "WEEKLY_REPORT", "connectorId": "uuid", "source": "ENERLINK", "periodType": "ROLLING_7D",
  "referenceWeek": "2026-11-16", "statesReported": false, "reportedPercent": 0, "origin": "MANUAL" }
```

`statesReported = false` solo se acepta con `WEEKLY_REPORT` sin horario real (`REFERENCE_WEEK`). Una corrección sin `statesReported` conserva lo de la revisión vigente.

Respuesta 201 vigente (`MeasurementResponse`): `observations[]` sigue siendo la lista de códigos, sin cambios para los clientes actuales. Se agregan `statesReported` y `observationDetails[]`, con un elemento por observación que lleva `field` (nulo en las de suma), `entered`, `expected` y `message`. `MeasurementDetailResponse` los entrega solo a roles operativos; `UptimeImportRowResponse` agrega `statesReported`:

```json
{ "code": "ZERO_PERCENT_WITH_UPTIME_STATES", "validatable": false,
  "field": "availableMinutes", "entered": "720", "expected": "0",
  "message": "Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h" }
```

| Código | Caso |
|--------|------|
| 400 `UPTIME_WEEK_NOT_ALIGNED` / `UPTIME_WEEK_NOT_CLOSED` (vigentes) | Semana de referencia inválida |
| 400 `UPTIME_STATES_NOT_REPORTED_INVALID` | `statesReported = false` sin porcentaje o con algún estado |
| 409 `UPTIME_TEMPORAL_IDENTITY_CONFLICT` / `UPTIME_MEASUREMENT_DIFFERS` | Códigos vigentes: misma identidad (conector, fuente, período o semana) |

La captura `RANGE` con `ROLLING_24H` no cambia [FR-136].

## 3. Vista del tablero

`GET /summary` (vigente) agrega el bloque `weeklyOfficial` y conserva todos los campos actuales:

```json
{
  "weeklyOfficial": {
    "enabled": true,
    "method": "ENERLINK_WEEKLY_REPORT",
    "methodLabel": "Porcentaje informado por Enerlink",
    "label": "Informe semanal oficial",
    "range": { "fromWeek": "2026-11-02", "toWeek": "2026-11-23" },
    "kpi": { "value": 80.00, "pairs": 3, "expectedPairs": 4, "coverage": 75, "inReview": 1 },
    "weeks": [
      { "weekStart": "2026-11-02", "value": 98.00, "status": "MEASURED", "pairs": 1 },
      { "weekStart": "2026-11-09", "value": 0.00, "status": "MEASURED", "pairs": 1 },
      { "weekStart": "2026-11-16", "value": null, "status": "NO_MEASUREMENT", "pairs": 0 },
      { "weekStart": "2026-11-23", "value": null, "status": "IN_REVIEW", "pairs": 0 }
    ],
    "connectors": [
      { "connectorId": "uuid", "label": "…", "weekStart": "2026-11-09", "value": 0.00,
        "provenance": "REPORTED", "provenanceLabel": "Porcentaje informado por Enerlink",
        "route": "CAPTURE", "realWindow": { "start": "…", "end": "…" } | null,
        "states": { "available": 0, "occupied": 0, "fault": 0, "offline": 10080 } | "NOT_REPORTED" }
    ]
  },
  "exactWeek": { "…": "bloque vigente de 005, rotulado «Uptime calculado con minutos de la semana calendario exacta»" }
}
```

- `enabled = false` mientras no exista una ejecución `COMPLETED` del reconocimiento para la política vigente; la vista queda como en 006 (research R9).
- `weekStart` ↔ semana del selector cuando `periodKind = ROLLING_7D`; rango completo con `periodKind = OFFICIAL` [R12].
- `provenance`: `REPORTED` o `DERIVED_FROM_STATES` («Calculado con los cuatro estados entregados por Enerlink») [FR-131].
- Gerente, Supervisor y Asistente reciben `inReview` como número, sin la lista de casos.
- Rendimiento: p95 < 1,5 s para 52 semanas y 300 conectores (cifra de referencia de 005).

## 4. Revisión de casos semanales

Disponible antes y después de aplicar el reconocimiento: los casos se consultan y deciden aunque `weeklyOfficial.enabled = false`, y cada decisión escribe su fila `REVIEW_DECISION` en el libro. La vista oficial del tablero y los reportes sigue sujeta a `enabled` (research R9). Solo Administrador y Analista.

`GET /weekly-cases?reason=DUPLICATE|NO_REFERENCE_WEEK|INCOHERENT_WEEK&samePercent=true|false&network=&fromWeek=&toWeek=&page=&size=`

```json
{
  "items": [
    { "caseId": "connectorId:2026-11-16", "connectorId": "uuid", "connectorLabel": "…",
      "referenceWeek": "2026-11-16", "reason": "DUPLICATE", "samePercent": true,
      "candidates": [
        { "measurementId": "uuid", "validatedRevisionId": "uuid-r4", "route": "REPORT_FILE", "percent": 97.50,
          "realWindow": null, "validatedAt": "…", "validatedBy": "…", "importBatch": "…" },
        { "measurementId": "uuid", "validatedRevisionId": "uuid-r2", "route": "CAPTURE", "percent": 97.50,
          "realWindow": { "start": "2026-11-23T08:00:00-05:00", "end": "…" }, "validatedAt": "…" }
      ],
      "previousDecision": null }
  ],
  "totals": { "DUPLICATE": 12, "NO_REFERENCE_WEEK": 3, "INCOHERENT_WEEK": 1 }
}
```

`POST /weekly-cases/decisions` (individual)

```json
{ "connectorId": "uuid", "referenceWeek": "2026-11-16", "action": "CHOOSE",
  "chosenMeasurementId": "uuid", "candidateRevisions": { "uuid": "uuid-r4", "uuid2": "uuid-r2" },
  "justification": "El Excel es el informe enviado por Enerlink" }
```

- `action = ASSIGN_WEEK` (con `measurementId` y `referenceWeek` nueva) reutiliza `POST /measurements/{id}/temporal-classification` con la versión de política nueva y deja `upt_measurement_temporal_change` [FR-124].
- `action = KEEP_PROVISIONAL` con `measurementId`.
- `action = CHOOSE` sobre un caso `INCOHERENT_WEEK` acepta como oficial una lectura cuyo horario real queda fuera del margen de FR-120.6 (decisión del responsable, 2026-12-01); solo vale para esa lectura mientras siga en la misma revisión validada. Si la lectura no está fuera del margen responde 422 `UPTIME_WEEKLY_CHOICE_INVALID`.

`POST /weekly-cases/decisions/batch` (porcentajes iguales)

```json
{ "route": "REPORT_FILE", "justification": "Lote de noviembre: el Excel es la fuente enviada",
  "cases": [ { "connectorId": "uuid", "referenceWeek": "2026-11-16", "candidateRevisions": { "…": "uuid-r4" } } ] }
```

Respuesta:

```json
{ "batchId": "uuid", "applied": 10,
  "keptInReview": [ { "connectorId": "uuid", "referenceWeek": "2026-11-16", "reason": "ROUTE_NOT_UNIQUE" } ],
  "rejected": [ { "connectorId": "uuid", "referenceWeek": "2026-11-09", "reason": "PERCENT_DIFFERS" } ] }
```

| Código | Caso |
|--------|------|
| 409 `UPTIME_WEEKLY_CASE_CHANGED` | Las candidatas o su revisión validada vigente cambiaron desde la consulta (una corrección pendiente no cuenta); se devuelve el caso vigente |
| 409 `UPTIME_WEEKLY_BATCH_PERCENT_DIFFERS` | Decisión individual requerida (solo en llamada individual con `route`) |
| 400 `UPTIME_WEEKLY_JUSTIFICATION_REQUIRED` | Falta justificación |

El lote nunca elige entre dos candidatas de la misma vía: esos pares vuelven en `keptInReview` [Q3, FR-124]. Cada decisión aplicada guarda la justificación del lote y `decisionBatchId`.

## 5. Reconocimiento del histórico

**Permisos**: todos los endpoints de esta sección son solo de Administrador, incluidas las lecturas (`preview`, `current` y `{runId}`), porque exponen el resumen, las huellas y el estado operativo. Analista, Gerente, Supervisor y Asistente reciben 403; sin sesión, 401; sin CSRF en los `POST`, 403. Cada operación queda auditada; las lecturas no se auditan [FR-126, FR-137].

`GET /weekly-official/recognition/current` → la ejecución que gobierna el panel: la no revocada de la política vigente si existe; si no, la última revocada; si nunca hubo ninguna, 204. Misma forma que `GET …/{runId}`. El panel la llama al abrir la pantalla para conocer el estado y el `runId`.

`GET /weekly-official/recognition/preview?fromWeek=&toWeek=` (solo lectura)

```json
{
  "policyVersion": "012-WEEKLY-1",
  "evaluatedMeasurements": 1840,
  "byWeek": [ { "weekStart": "2026-06-01", "official": 41, "inReview": { "DUPLICATE": 2 }, "notApplicable": { "NOT_VALIDATED": 1 } } ],
  "byReason": { "OFFICIAL": 1700, "DUPLICATE": 80, "NO_REFERENCE_WEEK": 12, "INCOHERENT_WEEK": 6,
                "NOT_VALIDATED": 20, "HAS_OBSERVATIONS": 9, "EXCLUDED": 5, "NOT_WEEKLY": 8 },
  "marginHistogram": { "0-1": 1200, "1-3": 300, "3-7": 150, "7-10": 4, ">10": 2 },
  "marginSensitivity": { "3": 1500, "7": 1650, "10": 1654 },
  "measurementsChecksum": "sha256"
}
```

- `marginHistogram`: días entre el fin de la semana de referencia y `period_end` de las capturas con horario.
- `marginSensitivity`: lecturas que serían oficiales con un margen de 3, 7 y 10 días (quickstart §B3).
- `measurementsChecksum`: huella de `upt_measurement` y `upt_measurement_revision` (ids, versiones, valores, fechas, revisión, estado, validación).

`POST /weekly-official/recognition` con cabecera `Idempotency-Key` → 202 `{ runId, status }`
`GET /weekly-official/recognition/{runId}` → estado, `failureReason`, avance, `summary`, `beforeChecksum`, `afterChecksum`
`POST /weekly-official/recognition/{runId}/retry` → continúa una ejecución `INTERRUPTED` o `FAILED` con `failureReason = ERROR`, con la misma `runId`; una `FAILED` con `failureReason = CHECKSUM_CHANGED` no se continúa: se revoca y se vuelve a aplicar; las filas del libro ya escritas no se repiten (`UNIQUE (run_id, measurement_id, measurement_version)`)
`POST /weekly-official/recognition/{runId}/revoke` con `{ "reason": "…" }` → `REVOKED` desde cualquier estado no final; la vista vuelve a 006. Volver a aplicar exige otra `Idempotency-Key` y crea otra ejecución, cuyas filas del libro no chocan con las de la revocada

| Código | Caso |
|--------|------|
| 409 `UPTIME_RECOGNITION_ALREADY_ACTIVE` | Ya hay una ejecución no revocada (`QUEUED`, `RUNNING`, `INTERRUPTED`, `FAILED` o `COMPLETED`) para la versión de política; se continúa con `retry` o se revoca antes de crear otra |
| 409 `UPTIME_RECOGNITION_CHECKSUM_CHANGED` | `afterChecksum` ≠ `beforeChecksum`: la ejecución queda `FAILED` con `failureReason = CHECKSUM_CHANGED` y no habilita la vista. Ocurre si un usuario cambió mediciones durante la ejecución |
| 409 `UPTIME_RECOGNITION_RETRY_NOT_ALLOWED` | `retry` de una ejecución `FAILED` por huella distinta: revocarla y volver a aplicar con otra clave |
| 400 `UPTIME_RECOGNITION_KEY_INVALID` / 409 `UPTIME_RECOGNITION_KEY_REUSED` | Falta la cabecera o se reutiliza con otro alcance (mismo patrón que `UPTIME_TRANSITION_KEY_*`) |

Una ejecución `COMPLETED` exige `afterChecksum = beforeChecksum` (prueba de FR-122 y SC-105).

## 6. Rótulos compartidos

| Situación | Tablero y gráfico | PDF | Excel |
|-----------|-------------------|-----|-------|
| Informe semanal oficial | «Informe semanal oficial» + «Porcentaje informado por Enerlink» | igual | columna «Método» |
| Semana exacta | «Uptime calculado con minutos de la semana calendario exacta» | igual | igual |
| 7 días no reconocida, 24 h, 30 días | «PROVISIONAL» | igual | igual |
| 0 % medido | «0,00 %» | «0,00 %» | número 0 con formato `0.00 %` |
| Sin medición | «Sin medición» | «Sin medición» | texto «Sin medición» |
| En revisión | «En revisión» | «En revisión» | texto «En revisión» |
| Estados no informados | «No informado» | «No informado» | texto «No informado» |

Fuente única: `UptimeLabels` (backend) y `uptime-labels.ts` (frontend), con una prueba que compara ambos [FR-135].
