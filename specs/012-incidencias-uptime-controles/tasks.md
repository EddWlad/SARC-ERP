---
description: "Lista de tareas de Feature 012: incidencias con ticket opcional, Uptime semanal oficial y controles responsivos"
---

# Tasks: Incidencias con ticket opcional, Uptime semanal oficial y controles responsivos

**Input**: documentos de diseño en `specs/012-incidencias-uptime-controles/`:

- [spec.md](spec.md) (US1 a US8, FR-101 a FR-167, SC-101 a SC-114), [plan.md](plan.md) (bloques W1 a W14), [research.md](research.md) (R1 a R17) y [data-model.md](data-model.md);
- [contracts/incidents-registry-api.md](contracts/incidents-registry-api.md), [contracts/uptime-weekly-official-api.md](contracts/uptime-weekly-official-api.md), [contracts/reports.md](contracts/reports.md) y [contracts/ui-controls.md](contracts/ui-controls.md);
- [quickstart.md](quickstart.md) (escenarios A1 a A17, B1 a B8, C, D y E).

**Tests**: se incluyen. La constitución, la spec (escenarios verificables), el plan («Comprobaciones») y el quickstart los exigen. En cada historia las pruebas se escriben primero y deben fallar antes de implementar (skill `agent-skills:test-driven-development`).

**Organization**: una fase por historia, en el orden de prioridad de la spec: P1 (US1, US2, US3, US4, US5), P2 (US6, US7) y P3 (US8).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede hacer en paralelo (archivos distintos y sin dependencias pendientes).
- **[Story]**: la historia a la que pertenece (US1 a US8).

## Path Conventions

| Alias | Ruta |
|-------|------|
| `{BE}` | `sarc-bakend/src/main/java/com/tidsec/sarc_bakend` |
| `{INC}` | `{BE}/modules/incident` |
| `{UPT}` | `{BE}/modules/uptime` |
| `{MIG}` | `sarc-bakend/src/main/resources/db/migration` |
| `{BT}` | `sarc-bakend/src/test/java/com/tidsec/sarc_bakend` |
| `{INCT}` | `{BT}/modules/incident` |
| `{UPTT}` | `{BT}/modules/uptime` |
| `{FE}` | `sarc-frontend/src/app` |
| `{FINC}` | `{FE}/features/incidents` |
| `{FUPT}` | `{FE}/features/uptime` |
| `{SPEC}` | `specs/012-incidencias-uptime-controles` |
| `{ADR}` | `sarc-bakend/docs/adr` |

**Reglas que valen para todas las tareas**:

- **Repositorio público**: ningún dato real ni secreto en código, fixtures, registros, capturas o mensajes. Los casos «ESTACIÓN 1 puesto 2» y «Wallbox» se reproducen con equipos sintéticos (`EST-SINT-01`, `WBX-SINT-01`), identificadores `00000000-0000-4000-8000-…` y el reloj fijo `2026-11-30T10:00-05:00`. No se leen `sarc-bakend/.env`, `documents/Usuario y contraseña de SARC_Servidor.txt` ni `documents/infraestructura-local/`.
- **Migraciones**: solo V023 y V024, nuevas y aditivas. V001 a V022 no se tocan (Principio III). Se prueban con Testcontainers y, para el ensayo, en un PostgreSQL 18 desechable con una copia restaurada; **nunca contra la base de `compose`**.
- **Mediciones intactas**: ninguna tarea del reconocimiento escribe en `upt_measurement`, `upt_measurement_revision`, `upt_measurement_exclusion` ni `upt_import_row` existentes (FR-122). Los informes archivados no se regeneran (005 FR-040).
- **Numeración**: ningún número inicial de producción entra al repositorio; las pruebas configuran la numeración en el ambiente de desarrollo del fixture.
- **Cloudinary**: la cuenta es compartida con otra aplicación; las pruebas de evidencia usan el `FileStorage` falso de las pruebas o una carpeta propia de ensayo.
- **010 sin regresión**: las pruebas existentes de `{INCT}` y `{UPTT}` se ejecutan sin cambiar sus valores esperados. Si una debe cambiar, se detiene y se consulta.
- **UI**: solo *tokens* de `design-system/` y estilos de `shared/ui`, con los patrones de Consumo e Inventario (`DESIGN.md`). Antes de maquetar una pantalla, `impeccable` (shape); al cerrarla, `impeccable` (critique y audit) con capturas en claro y oscuro.
- **Revisiones**: cada historia cierra con `code-review` sobre su diff y `verify-and-stop` con evidencia en `{SPEC}/evidencias/`. Permisos: `springboot-security`; persistencia: `spring-data-jpa` y `postgresql-code-review`; dominio: `clean-architecture`; refactor de 010: `safe-refactor`; frontend: `angular-developer`; migraciones y reconocimiento: `migration`.
- **Puertos**: al terminar una prueba local se cierran 8080, 4200 y 5432 si se abrieron.
- **Sin autorización implícita**: este archivo no autoriza commits, PR, publicación ni operaciones en producción.

---

## Phase 1: Setup (infraestructura compartida)

**Purpose**: rama, línea base, datos sintéticos y ADR.

- [X] T001 Crear la rama `012-incidencias-uptime-controles` desde `main` actualizado, sin incluir los archivos sin seguimiento `documents/plantillas/Intermitencias 25-11-2026_27-11-2026.xlsx` ni `sarc-frontend/.impeccable/live/`
- [X] T002 Registrar la línea base en un archivo nuevo `{SPEC}/evidencias/linea-base.md`: resultado y número de pruebas de `./mvnw.cmd test` en `sarc-bakend/` y de `npm test -- --watch=false`, `npm run lint`, `npm run format:check` y `npm run build` en `sarc-frontend/`, más el tamaño del bundle inicial, para comparar en T117
- [X] T003 [P] Crear `{INCT}/support/TicketlessFixtures.java` con: `EST-SINT-01` (red KIA, dos conectores, el «puesto 2» es el conector de posición 2), `WBX-SINT-01` (un conector), el servicio de chatbot, una barrera vehicular con sitio manual, la numeración de desarrollo configurada en 100, usuarios de los seis conjuntos de roles de `IncidentSecurityTest` y los textos de acción, confirmación y motivo de los escenarios A1 a A3 de `{SPEC}/quickstart.md`
- [X] T004 [P] Crear `{UPTT}/support/WeeklyOfficialFixture.java` con los conectores C1 a C9 de `{SPEC}/quickstart.md` §B1 (Excel validado 97,50 %, captura con `reference_week` y fin `2026-11-23T08:00:00-05:00`, duplicados iguales y distintos, dos capturas + Excel 93,00 %, captura sin semana, captura con fin 9 días después, Excel pendiente, solo 24 h) y el conector C10 de §C (cinco semanas desde `2026-10-26`), reutilizando `{UPTT}/domain/policy/UptimeFacts.java` y `{UPTT}/api/UptimeApiSupport.java`
- [X] T005 [P] *(Cubierta de otro modo: los datos de prueba viven en cada spec y en `{FINC}/testing/summary-fixture.ts` y `{FUPT}/testing/uptime-api-stub.ts`; la forma `TicketlessDetailResponse` se retiró el 2026-12-05.)* Crear los fixtures del frontend `{FINC}/testing/registry-fixtures.ts` (página del Registro con 5 tickets y 3 sin ticket, detalle `TicketlessDetailResponse` resuelto, sin acción, anulado y convertido) y `{FUPT}/testing/weekly-fixtures.ts` (`weeklyOfficial` con 98, 0, 0, `NO_MEASUREMENT`, 95; un solo punto; `IN_REVIEW`; lista de semanas con y sin lecturas), con las formas de `{SPEC}/contracts/`
- [X] T006 [P] Redactar `{ADR}/0016-incidencia-sin-ticket.md` (formato de `0015-ventanas-por-dia.md`): agregado propio, elección explícita, apertura única con `source_ticketless_id UNIQUE` y numeración solo al abrir (research R1 a R5)
- [X] T007 [P] Redactar `{ADR}/0017-informe-semanal-oficial.md`: política pura sin reescribir mediciones, libro auditado, simulación, ejecución idempotente, huella y uso concurrente (revocar y volver a aplicar ante `CHECKSUM_CHANGED`, sin bloquear a los analistas), habilitación y reversión (research R8 a R11)

---

## Phase 2: Foundational (prerrequisitos bloqueantes)

**Purpose**: esquema, modelos compartidos, rótulos, lista de semanas y selector común.

**⚠️ CRITICAL**: ninguna historia empieza antes de terminar esta fase.

### Esquema

- [X] T008 Escribir `{INCT}/infrastructure/persistence/TicketlessMigrationTest.java` (patrón de `IncidentMigrationTest`), que falle antes de V023: existen `inc_ticketless_incident`, `inc_ticketless_connector`, `inc_ticketless_event` e `inc_ticketless_evidence`; `RESOLVED` sin `action_taken`, `resolution_confirmation` o `resolved_at` se rechaza; `NO_ACTION_REQUIRED` con alguno de ellos o sin `no_action_reason` se rechaza; `resolved_at < reported_at` se rechaza; `CONVERTED` sin `converted_ticket_id` se rechaza; `client_request_id` y `converted_ticket_id` son únicos; dos tickets con el mismo `source_ticketless_id` se rechazan; `inc_event.type = 'PRIOR_HANDLING'` se acepta; el `CHECK` tipo-clase coincide con `IncidentType.allowedFor`; los conteos y columnas de las 13 tablas `inc_*` de V021 no cambian
- [X] T009 Crear `{MIG}/V023__incidencias_sin_ticket.sql` según `{SPEC}/data-model.md` §1: `inc_ticketless_incident` con `client_request_id UUID NOT NULL UNIQUE`, `status VARCHAR(10)` en (`RECORDED`, `ANNULLED`, `CONVERTED`), `outcome VARCHAR(20)` en (`RESOLVED`, `NO_ACTION_REQUIRED`), columnas de elemento con sufijo `_at_report` iguales en tipo a las `_at_t0` de `inc_ticket`, `description VARCHAR(500) NOT NULL`, `reported_at TIMESTAMPTZ NOT NULL`, `action_taken VARCHAR(500)`, `resolution_confirmation VARCHAR(300)`, `resolved_at TIMESTAMPTZ`, `no_action_reason VARCHAR(500)`, `duplicate_key VARCHAR(200) NOT NULL`, `open_ticket_override_reason VARCHAR(300)`, `converted_ticket_id UUID UNIQUE REFERENCES inc_ticket (id)`, `converted_at`, `converted_by`, `annulled_at`, `annulled_by`, `annul_reason VARCHAR(500)`, auditoría y `version BIGINT NOT NULL`; restricciones `ck_inc_ticketless_outcome`, `ck_inc_ticketless_resolved_after`, `ck_inc_ticketless_status` y copias de `ck_inc_ticket_class`, `_network`, `_infrastructure`, `_chatbot_scope`, `_site_kind`, `_origin`, `_origin_detail`, `_type`, `_type_class`; índices `(reported_at DESC)`, `(status, reported_at)`, `(duplicate_key) WHERE status = 'RECORDED'`, `(equipment_id)`; `inc_ticketless_connector (incident_id, connector_id)`; `inc_ticketless_event` con `type VARCHAR(20)` en (`REGISTERED`, `DATA_CORRECTED`, `EVIDENCE_ADDED`, `ANNULLED`, `CONVERTED`), `justification VARCHAR(500)`, `details JSONB`; `inc_ticketless_evidence` con las columnas y `CHECK` de `inc_evidence` sin `event_id` ni `communication_id`; `ALTER TABLE inc_ticket ADD COLUMN source_ticketless_id UUID REFERENCES inc_ticketless_incident (id)` con `CONSTRAINT uq_inc_ticket_source_ticketless UNIQUE (source_ticketless_id)`; `DROP` y `ADD` de `ck_inc_event_type` con la lista de V021 más `'PRIOR_HANDLING'`. Hace pasar T008
- [X] T010 [P] Escribir `{UPTT}/infrastructure/persistence/WeeklyOfficialMigrationTest.java`, que falle antes de V024: `states_reported` existe con `DEFAULT TRUE` en `upt_measurement_revision` y `upt_import_row` y todas las filas previas quedan `TRUE`; `states_reported = FALSE` con algún estado no nulo, sin `reported_percent` o con `uptime_basis <> 'REPORTED_PERCENT'` se rechaza; `upt_weekly_review_decision.reference_week` que no es lunes se rechaza; dos decisiones vigentes (`superseded_at IS NULL`) del mismo par se rechazan; `FAILED` sin `failure_reason`, o `failure_reason` en otro estado, se rechaza; dos ejecuciones no revocadas de la misma `policy_version` se rechazan (también si la primera está `INTERRUPTED` o `FAILED`) y una nueva tras `REVOKED` se acepta; el libro rechaza dos filas con el mismo `(run_id, measurement_id, measurement_version)` cuando `run_id` no es nulo, acepta la misma lectura en dos ejecuciones distintas y acepta varias filas diarias (`run_id` nulo) de la misma versión de lectura; los valores de `upt_measurement*` no cambian
- [X] T011 Crear `{MIG}/V024__uptime_informe_semanal_oficial.sql` según `{SPEC}/data-model.md` §2: `states_reported BOOLEAN NOT NULL DEFAULT TRUE` y `ck_upt_revision_states_reported` («`states_reported OR (available_minutes IS NULL AND occupied_minutes IS NULL AND fault_minutes IS NULL AND offline_minutes IS NULL AND reported_percent IS NOT NULL)`», solo con `uptime_basis = 'REPORTED_PERCENT'`) en `upt_measurement_revision` y la columna en `upt_import_row`; `upt_weekly_review_decision` (`case_reason VARCHAR(24)` en `DUPLICATE`, `NO_REFERENCE_WEEK`, `INCOHERENT_WEEK`; `action VARCHAR(20)` en `CHOOSE`, `ASSIGN_WEEK`, `KEEP_PROVISIONAL`; `chosen_route VARCHAR(12)` en `CAPTURE`, `REPORT_FILE`; `candidate_snapshot JSONB NOT NULL` con `[{measurementId, validatedRevisionId, revision, percent}]`; `justification VARCHAR(500) NOT NULL`; `decision_batch_id`; `superseded_at`; `CHECK (extract(isodow from reference_week) = 1)`; índice único parcial `(connector_id, reference_week) WHERE superseded_at IS NULL`); `upt_weekly_recognition_run` (`policy_version VARCHAR(20)`, `request_key VARCHAR(80) UNIQUE`, `status VARCHAR(12)` en `QUEUED`, `RUNNING`, `COMPLETED`, `FAILED`, `INTERRUPTED`, `REVOKED`, `attempt`, `scope_from`, `scope_to`, `summary JSONB`, `before_checksum CHAR(64)`, `after_checksum CHAR(64)`, `failure_reason VARCHAR(20)` en (`CHECKSUM_CHANGED`, `ERROR`) con `CHECK ((status = 'FAILED') = (failure_reason IS NOT NULL))`, fechas y autores; índice único parcial `(policy_version) WHERE status <> 'REVOKED'`); `upt_weekly_recognition_entry` (`outcome VARCHAR(16)` en `OFFICIAL`, `IN_REVIEW`, `NOT_ELIGIBLE`; `reason VARCHAR(32)` con los diez valores de data-model §2.4; `margin_days NUMERIC(6,2)`; `trigger VARCHAR(20)` con los siete valores; índice único parcial `(run_id, measurement_id, measurement_version) WHERE run_id IS NOT NULL`; índices por `(connector_id, reference_week)` y `run_id`). Hace pasar T010
- [X] T012 *(Hecho el 2026-12-05 con V024 a V027 sobre la copia nocturna del día y vuelta atrás a la versión publicada: `{SPEC}/evidencias/ensayo-migraciones.md`.)* Ensayar V023 y V024 en un PostgreSQL 18 desechable (sin red ni puertos publicados, rol sin superusuario) con la copia cifrada más reciente restaurada según el ensayo de V021 (quickstart de 010, T009), usando la clave y la copia desde su ubicación local sin imprimirlas; comparar conteos y columnas de todas las tablas antes y después, anotar tiempos en `{SPEC}/evidencias/ensayo-migraciones.md` sin rutas locales ni datos reales, y destruir el entorno

### Modelos y puertos compartidos

- [X] T013 [P] Agregar `PRIOR_HANDLING` a `{INC}/domain/model/ticket/EventType.java` y su rótulo «Gestión previa sin ticket» en `{INC}/domain/IncidentLabels.java` (o donde viva el rótulo de eventos), con prueba en `{INCT}/domain/IncidentLabelsTest.java`; en el frontend, rótulo en `{FINC}/domain/incident-labels.ts` y prueba en `incident-labels.spec.ts`; `timeline-panel` muestra un tipo de evento desconocido con un rótulo genérico en lugar de fallar
- [X] T014 [P] Crear los registros de dominio de `{UPT}/domain/model/weekly/` sin dependencias de Spring: `WeeklyPair`, `WeeklyStatus` (`OFFICIAL`, `IN_REVIEW`, `NO_MEASUREMENT`), `WeeklyReviewReason`, `WeeklyRoute` (`CAPTURE`, `REPORT_FILE`), `PercentProvenance` (`REPORTED`, `DERIVED_FROM_STATES`), `TrendPoint`, `TrendMethod` (`ENERLINK_WEEKLY_REPORT`, `EXACT_CALENDAR_WEEK`), `WeekOption`, `WeeklyReviewDecision` con `candidateSnapshot`, `RecognitionRunStatus`, `RecognitionFailureReason` (`CHECKSUM_CHANGED`, `ERROR`) y `RecognitionEntry`, según `{SPEC}/data-model.md` §2.2 a §2.9
- [X] T015 Ampliar `{UPT}/domain/model/measurement/MeasurementFact.java` con `referenceWeek`, `periodPrecision`, `statesReported`, `observations`, `excluded`, `version` y `validatedRevisionId` (revisión validada vigente, que usa la instantánea de candidatas), y su lectura en el adaptador de persistencia de `{UPT}/infrastructure/persistence/` que construye los hechos; `{UPTT}/domain/policy/UptimeFacts.java` gana los mismos campos con valores por defecto, sin cambiar las pruebas existentes
- [X] T016 Crear la entidad, repositorio y adaptador JPA de `upt_weekly_recognition_run` en `{UPT}/infrastructure/persistence/` y el puerto `{UPT}/application/port/WeeklyRecognitionGate.java` con `boolean isEnabled()` («existe una ejecución `COMPLETED` para la política vigente `012-WEEKLY-1`»), con prueba de repositorio en `{UPTT}/infrastructure/persistence/WeeklyRecognitionRunRepositoryTest.java`
- [X] T017 [P] Agregar los rótulos de `{SPEC}/contracts/uptime-weekly-official-api.md` §6 a `{UPT}/infrastructure/report/UptimeLabels.java` y a `{FUPT}/domain/uptime-labels.ts` («Informe semanal oficial», «Porcentaje informado por Enerlink», «Uptime calculado con minutos de la semana calendario exacta», «Calculado con los cuatro estados entregados por Enerlink», «Sin medición», «En revisión», «No informado», «Horario real no informado», «Excel semanal», «Captura»), con una prueba en `{UPTT}/infrastructure/report/UptimeLabelsParityTest.java` que lea `uptime-labels.ts` y compare los textos

### Lista de semanas y selector común (FR-151, usado por US3 y US7)

- [X] T018 Escribir `{UPTT}/api/UptimeWeeksApiTest.java`: `purpose=DASHBOARD` devuelve solo semanas lunes-domingo con lecturas para los filtros (red, tipo, marca, equipo, conector), de la más reciente a la más antigua, con `label` «23 nov – 29 nov 2026», `hasReadings`, `officialStatus` y `defaultWeek` igual a la primera semana de la lista (la más reciente con datos, aunque solo tenga lecturas provisionales o en revisión; no es la apertura de FR-134); sin datos, lista vacía y `defaultWeek = null`; `purpose=CAPTURE` devuelve las 12 últimas semanas cerradas al reloj fijo, con o sin lecturas, y `defaultWeek` = la última cerrada; los seis conjuntos de roles pueden leer
- [X] T019 Implementar `{UPT}/application/service/UptimeWeeksQuery.java` (formato `es-EC`, zona `America/Guayaquil`, semana cerrada = su domingo terminó antes de ahora) y crear `{UPT}/api/controller/UptimeWeeklyController.java` con `GET /api/v1/uptime/weeks` y su respuesta en `{UPT}/api/response/`. Hace pasar T018
- [X] T020 [P] Escribir `{FE}/shared/ui/week-select/week-select.spec.ts`: opción visible con rango legible; segunda línea «Sin lecturas» o «En revisión» en texto; lista vacía deshabilita con «No hay semanas con datos para estos filtros»; `allowOther` muestra «Otra semana…» y el calendario solo habilita lunes de semanas cerradas; teclado (abrir, flechas, `Esc` devuelve el foco); etiqueta asociada
- [X] T021 Crear `{FE}/shared/ui/week-select/week-select.ts` (`sarc-week-select`) según `{SPEC}/contracts/ui-controls.md` §1: `mat-form-field appearance="outline" floatLabel="always" subscriptSizing="dynamic"`, `mat-select`, entradas `weeks`, `value` (`model`), `label`, `allowOther`, `hint`, `loading`; ancho 220–280 px y fila completa con `injectIsHandset()`. Hace pasar T020
- [X] T022 Actualizar el contrato con `./mvnw.cmd test "-Dtest=OpenApiContractTest" "-Dopenapi.update=true"` y los tipos con `npm run api:types`; agregar `weeks()` a `{FUPT}/data-access/uptime-api.ts`

**Checkpoint**: esquema y piezas comunes listos; las historias pueden empezar.

---

## Phase 3: User Story 1 - Registrar una incidencia sin ticket (Priority: P1) 🎯 MVP

**Goal**: «Registrar incidencia» con elección explícita; «Sin ticket» guarda una incidencia cerrada («Resuelta» o «Sin acción requerida») de cualquier tipo y clase, sin consumir número; consulta, corrección, anulación y evidencias (FR-101 a FR-107, FR-114, FR-119).

**Independent Test**: escenarios A1 a A8, A13 y A17 de `{SPEC}/quickstart.md`: registrar sin ticket los dos ejemplos, una de otro tipo y clase y una «Sin acción requerida», más una con ticket; solo esta consume número y la secuencia no tiene huecos (SC-101, SC-102).

### Tests for User Story 1 ⚠️

- [X] T023 [P] [US1] Escribir `{INCT}/domain/model/TicketlessIncidentTest.java`: `RESOLVED` exige acción, confirmación y hora de solución; `NO_ACTION_REQUIRED` exige motivo y rechaza los otros tres; hora del aviso o de solución futura y solución antes del aviso se rechazan; sin exigir justificación de retroactividad; tipo no admitido por la clase se rechaza; transiciones de `{SPEC}/data-model.md` §1.6 (`ANNULLED` y `CONVERTED` finales; corrección y evidencia solo en `RECORDED`); la corrección revalida el resultado y no admite cambiar el elemento
- [X] T024 [P] [US1] Escribir `{INCT}/api/TicketlessIncidentApiTest.java` (con `IncidentApiSupport` y `TicketlessFixtures`): A1, A2, A3 y A4 devuelven 201 y el siguiente número de la numeración no cambia; reintento con el mismo `clientRequestId` devuelve 200 con el mismo registro; 400 `TICKETLESS_OUTCOME_FIELDS` con `fields[]`, `TICKETLESS_FUTURE_TIME` y `TICKETLESS_RESOLVED_BEFORE_REPORT`; ticket abierto del mismo elemento sin `openTicketOverrideReason` da 409 `TICKET_OPEN_DUPLICATE` con `ticketId` y `ticketCode`, y con motivo se guarda y se audita; con la numeración sin configurar el registro funciona; `reportOrigin` nulo se guarda como `PLATFORM`; corrección con justificación deja valor anterior y nuevo en la historia; versión vieja da 409 `TICKETLESS_VERSION_CONFLICT`; anulación con motivo; corregir o anular una anulada da 409 `TICKETLESS_NOT_EDITABLE`; evidencia JPEG, PNG, WEBP y PDF hasta 10 MB con los errores vigentes de formato y tamaño; auditoría `TICKETLESS_REGISTERED`, `TICKETLESS_CORRECTED`, `TICKETLESS_EVIDENCE_ADDED`, `TICKETLESS_ANNULLED`; el detalle no expone UID/PUK ni URL OCPP
- [X] T025 [P] [US1] Ampliar `{INCT}/api/IncidentSecurityTest.java` con `POST /ticketless`, `/ticketless/{id}/corrections`, `/annul`, `/evidence` y `GET /ticketless/{id}`: escritura solo Administrador y Analista; Gerente, Supervisor y Asistente 403 al escribir y 404 al leer una anulada; sin sesión 401; sin CSRF 403
- [X] T026 [P] [US1] Escribir pruebas del frontend: `{FINC}/presentation/ticket-create-dialog/ticket-create-dialog.spec.ts` (título «Registrar incidencia»; ninguna opción marcada; «Guardar» deshabilitado hasta elegir; al intentar enviar sin elegir, `mat-error` «Elija si abre un ticket o la registra sin ticket»; «Sin ticket» muestra hora del aviso y resultado sin valor inicial; «Resuelta» pide acción, confirmación y hora de solución propuesta con la hora actual; «Sin acción requerida» pide solo motivo; «Abrir ticket» conserva los campos de 010; un error 400 no reinicia el formulario) y `{FINC}/application/ticket-create-facade.spec.ts` (envía a `/tickets` o `/ticketless` según la elección, con `clientRequestId` estable en reintentos)

### Implementation for User Story 1

- [X] T027 [P] [US1] Crear en `{INC}/domain/model/ticketless/` `TicketlessIncident` (agregado con las reglas de T023, reutilizando `AffectedElement`, `ElementClass`, `IncidentType.allowedFor`, `ReportOrigin` y `DuplicateKey`), `TicketlessOutcome`, `TicketlessStatus`, `TicketlessEvent`, `TicketlessEventType` y `TicketlessEvidence`, y los errores en `{INC}/domain/IncidentErrors.java`. Hace pasar T023
- [X] T028 [US1] Después de T027 (el adaptador mapea el agregado), crear el puerto `{INC}/domain/repository/TicketlessIncidentRepository.java` y las entidades, repositorios Spring Data y adaptador de `inc_ticketless_*` en `{INC}/infrastructure/persistence/`, con bloqueo optimista por `version` y una prueba `{INCT}/infrastructure/persistence/TicketlessPersistenceTest.java` (guardar, leer con conectores, historia de solo anexión)
- [X] T029 [US1] Crear los comandos `RegisterTicketlessCommand` y `CorrectTicketlessCommand` en `{INC}/application/command/` y `{INC}/application/service/TicketlessIncidentService.java` con `@PreAuthorize` de editores de 010 y `@Transactional`: idempotencia por `clientRequestId`, validación del elemento con las mismas reglas de `TicketCreationService`, fotos `*_at_report` del inventario, aviso de ticket abierto con `findOpenByDuplicateKey`, registro sin tocar la numeración, corrección, anulación y auditoría con `AuditTrail`
- [X] T030 [US1] Ampliar `{INC}/application/service/EvidenceService.java` para guardar evidencias de incidencias sin ticket con el mismo validador y la carpeta `incidents/evidence/ticketless/{incidentId}/{evidenceId}`
- [X] T031 [US1] Crear `{INC}/api/controller/TicketlessIncidentController.java` con `POST /api/v1/incidents/ticketless`, `GET /ticketless/{id}`, `POST /ticketless/{id}/corrections`, `/annul` y `/evidence` (multipart), y los registros de `{INC}/api/request/` y `{INC}/api/response/` de `{SPEC}/contracts/incidents-registry-api.md` §1, §2 y §4 (`TicketlessDetailResponse` con `stateLabel`, `permissions.canEdit` y `canOpenTicket`). Hace pasar T024 y T025
- [X] T032 [US1] Actualizar el contrato OpenAPI (`-Dopenapi.update=true`) y los tipos (`npm run api:types`); agregar los métodos a `{FINC}/data-access/incidents-api.ts`
- [X] T033 [US1] Modificar `{FINC}/application/ticket-create-facade.ts` y `{FINC}/presentation/ticket-create-dialog/ticket-create-dialog.ts` según `{SPEC}/contracts/ui-controls.md` §6 (`mat-radio-group` sin valor inicial, campos condicionales, `WIDE_DIALOG`, `guardUnsavedChanges`, aviso de ticket abierto con motivo para «Sin ticket»); al guardar «Sin ticket», navegar al detalle. Hace pasar T026
- [X] T034 [US1] Renombrar en `{FINC}/presentation/incidents-page/` la pestaña «Tickets» a «Registro» y en `{FINC}/presentation/tickets-page/tickets-page.ts` el botón «Nuevo ticket» a «Registrar incidencia» (icono `plus`), y agregar en `{FINC}/incidents.routes.ts` la ruta `registro` con redirección desde `tickets` y la ruta `registro/sin-ticket/:id`
- [X] T035 [US1] Crear `{FINC}/application/ticketless-detail-facade.ts` y `{FINC}/presentation/ticketless-detail-page/ticketless-detail-page.ts` (datos, resultado, evidencias con `evidence-panel`, historia; acciones «Corregir» y «Anular» con `correction-dialog` y `annul-dialog` reutilizados, y «Agregar evidencia»), con estados, permisos y rótulos «Sin ticket · Resuelta», «Sin ticket · Sin acción requerida» y «Anulada» en `{FINC}/domain/incident-labels.ts` e `incident-permissions.ts`, y sus pruebas `.spec.ts`
- [X] T036 [US1] Cierre de US1: `code-review` del diff, `impeccable` (critique y audit) del diálogo y del detalle a 360 y 1440 px en claro y oscuro, y evidencia en `{SPEC}/evidencias/us1.md` (A1 a A8, A13, A17; el cronómetro de SC-101 se hace en T120)

**Checkpoint**: se registran incidencias sin ticket sin consumir números.

---

## Phase 4: User Story 2 - Consultar el «Registro» y abrir un ticket después (Priority: P1)

**Goal**: lista única con filtro «Todas / Con ticket / Sin ticket», búsqueda, orden y paginación; apertura del ticket una sola vez, con la cronología previa y sin duplicar la fila (FR-108 a FR-113, FR-115).

**Independent Test**: escenarios A9 a A12, A14 y A15: con 5 tickets y 3 sin ticket, usar los tres filtros; abrir un ticket desde una sin ticket y comprobar que la lista sigue con 8 filas y la convertida muestra su número (SC-103).

### Tests for User Story 2 ⚠️

- [X] T037 [P] [US2] Escribir `{INCT}/api/IncidentRegistryApiTest.java`: `record=ALL|TICKET|TICKETLESS` con totales exactos; estados `OPEN`, `CLOSED`, `TICKETLESS_RESOLVED`, `TICKETLESS_NO_ACTION` y `ANNULLED` (este solo para editores); filtros de red, clase, tipo, equipo, búsqueda (código, etiqueta, descripción, acción y motivo) y `from`/`to` sobre la hora del aviso con fin exclusivo; filtros de prioridad, responsable y condición dejan fuera las sin ticket y devuelven `notice`; orden inicial `REPORTED_AT` descendente; `CODE` y `PRIORITY` dejan las sin ticket al final; paginación con `size ≤ 100`; una convertida no aparece y su ticket sí; `GET /tickets` de 010 no cambia
- [X] T038 [P] [US2] Escribir `{INCT}/api/TicketlessConversionApiTest.java`: A9 crea el ticket con el siguiente número, el mismo elemento, conectores, tipo, origen y descripción, T0 igual a la hora del aviso con el motivo automático «Hora del aviso de la incidencia registrada sin ticket el {fecha}», `sourceTicketless`, evidencias enlazadas (mismo `storage_ref` y `sha256`, `purpose = 'INITIAL'`) y el evento `PRIOR_HANDLING` con `occurred_at` = hora de solución (o del aviso), `recorded_at` y `recorded_by` del registro original y los datos del resultado en `details`; T1–T4 vacíos; incidencia `CONVERTED` con auditoría `TICKETLESS_CONVERTED`; `t0` distinto exige `t0Reason`; prioridad distinta exige `priorityReason`; reintento con el mismo `clientRequestId` devuelve 200 y la numeración avanzó una vez; desde una anulada 409 `TICKETLESS_NOT_EDITABLE`; versión vieja 409; numeración sin configurar o de otro ambiente da los 409 vigentes sin consumir número; ticket abierto del mismo elemento sin `duplicateOverrideReason` da 409 `TICKET_OPEN_DUPLICATE`; con el equipo (o el conector) desactivado después del registro sin ticket, la apertura devuelve 201 con los datos `*_at_report` (caso límite «Equipo inactivo después de registrar sin ticket»)
- [X] T039 [P] [US2] Escribir `{INCT}/api/TicketlessConversionConcurrencyTest.java` (patrón de `IncidentNumberingConcurrencyTest`): dos aperturas simultáneas con `clientRequestId` distintos tras una barrera; exactamente una 201 y otra 409 `TICKETLESS_ALREADY_CONVERTED` con `ticketId`; un solo ticket con ese `source_ticketless_id`; la numeración avanzó una vez
- [X] T040 [P] [US2] Ampliar `{INCT}/api/IncidentSecurityTest.java` con `GET /registry` (todos los roles; anuladas solo editores) y `POST /ticketless/{id}/open-ticket` (solo editores)
- [X] T041 [P] [US2] Escribir pruebas del frontend: `{FINC}/application/registry-facade.spec.ts` (filtro inicial «Todas», cambio de filtros, orden, paginación, aviso de solo tickets), `{FINC}/presentation/tickets-page/tickets-page.spec.ts` (columna número con `TICKET-NNN` o «Sin ticket», estado en texto, enlace al detalle correcto según `kind`), `{FINC}/presentation/open-ticket-dialog/open-ticket-dialog.spec.ts` (T0 propuesto, motivo si cambia, 409 `TICKETLESS_ALREADY_CONVERTED` muestra «Esta incidencia ya tiene el ticket TICKET-NNN» con enlace) y la prueba de `timeline-panel` con «Gestión previa sin ticket»

### Implementation for User Story 2

- [X] T042 [US2] Con `safe-refactor`, extraer de `{INC}/application/service/TicketCreationService.java` un núcleo `{INC}/application/service/TicketOpening.java` (comprobación de ambiente y `nextNumber()`, T0, versión de referencia, prioridad propuesta, `Ticket.open`, evento `TICKET_CREATED` y auditoría) que reciba el elemento ya validado; `TicketCreationService` lo usa sin cambiar su comportamiento. Ejecutar todas las pruebas de `{INCT}` antes y después, sin cambiar valores esperados
- [X] T043 [US2] Crear `{INC}/application/command/OpenTicketFromTicketlessCommand.java` y `{INC}/application/service/TicketlessConversionService.java` (`@PreAuthorize` de editores, `@Transactional`) según research R4: idempotencia por `clientRequestId` del ticket, bloqueo `SELECT … FOR UPDATE` de la incidencia, comprobación de `status = RECORDED` y `version`, elemento tomado de las fotos `*_at_report` sin volver a exigir que el equipo, conector o elemento del sitio siga activo, `TicketOpening`, `source_ticketless_id`, copia de evidencias, evento `PRIOR_HANDLING`, `CONVERTED` y auditoría; traducir la violación de `uq_inc_ticket_source_ticketless` a 409 `TICKETLESS_ALREADY_CONVERTED`. Hace pasar T038 y T039
- [X] T044 [US2] Agregar `source_ticketless_id` a la entidad y al dominio del ticket en `{INC}/domain/model/ticket/Ticket.java` y `{INC}/infrastructure/persistence/`, y `sourceTicketless { id, registeredAt, registeredBy }` a la respuesta de detalle del ticket en `{INC}/api/response/`
- [X] T045 [P] [US2] Crear el puerto `{INC}/domain/repository/IncidentRegistryRepository.java`, el adaptador `{INC}/infrastructure/persistence/IncidentRegistryRepositoryAdapter.java` (JDBC con `UNION ALL` de `inc_ticket` e `inc_ticketless_incident WHERE status <> 'CONVERTED'`, columnas de `{SPEC}/data-model.md` §1.8, `count(*)` sobre la misma unión, `LIMIT/OFFSET`, `NULLS LAST`, parámetros con `= ANY` como `TicketListRepositoryAdapter`) y `{INC}/application/service/IncidentRegistryQuery.java` (anuladas solo para editores, `notice`)
- [X] T046 [US2] Agregar `POST /ticketless/{id}/open-ticket` a `TicketlessIncidentController` y crear `{INC}/api/controller/IncidentRegistryController.java` con `GET /api/v1/incidents/registry` según `{SPEC}/contracts/incidents-registry-api.md` §3 y §5. Hace pasar T037 y T040
- [X] T047 [US2] Actualizar el contrato OpenAPI y los tipos; agregar `registry()` y `openTicket()` a `{FINC}/data-access/incidents-api.ts`
- [X] T048 [US2] Crear `{FINC}/application/registry-facade.ts` y convertir `{FINC}/presentation/tickets-page/tickets-page.ts` en la lista del Registro según `{SPEC}/contracts/ui-controls.md` §5 (`mat-button-toggle-group` «Todas / Con ticket / Sin ticket», filtros con `--sarc-filter-columns`, ayuda «Solo tickets» en prioridad y responsable, columna número, insignias de `_badges.scss`)
- [X] T049 [US2] Crear `{FINC}/presentation/open-ticket-dialog/open-ticket-dialog.ts` (§7 de ui-controls) y la acción «Abrir ticket» en `ticketless-detail-page`; tras abrir, navegar al detalle del ticket; una convertida abierta por URL redirige a su ticket. Mostrar «Gestión previa sin ticket» en `{FINC}/presentation/timeline-panel/timeline-panel.ts` con autor, hora original y datos. Hace pasar T041
- [X] T050 [US2] *(Cerrada el 2026-12-05 con la corrección: «Control de tickets» incluye a propósito los casos sin ticket; ver `{SPEC}/evidencias/us2.md`.)* Comprobar que `{FINC}/presentation/control-page/` y `GET /reports/control` no cambian (pruebas de 010 verdes, A15) y cerrar US2: `code-review`, `impeccable` del Registro y del diálogo, evidencia en `{SPEC}/evidencias/us2.md` (A9 a A12, A14, A15)

**Checkpoint**: Registro unificado y apertura única de tickets.

---

## Phase 5: User Story 3 - Registrar el informe semanal oficial desde «Captura» (Priority: P1)

**Goal**: las lecturas semanales validadas e inequívocas se presentan como «Informe semanal oficial» con su método y procedencia, en tablero, tendencia, PDF y Excel; Captura ofrece el tipo «Informe semanal oficial»; la captura de 24 horas no cambia (FR-120, FR-121, FR-125, FR-127 a FR-136).

**Independent Test**: registrar y validar el informe de una semana para dos conectores; comprobar rótulo, gráfica (un punto), PDF y Excel, y que una captura de 24 horas sigue funcionando (B5 a B8; SC-108, SC-110, SC-111).

### Tests for User Story 3 ⚠️

- [X] T051 [P] [US3] Escribir `{UPTT}/domain/policy/WeeklyOfficialPolicyTest.java`: elegibilidad FR-120.1 a .4 y .6 (conector en alcance y vinculado; Excel `REFERENCE_WEEK` o captura `KNOWN_RANGE` + `ROLLING_7D` + `reference_week`; semana lunes-domingo cerrada; revisión vigente `VALIDATED`, sin observaciones y no excluida; fin real entre el fin de la semana y 7 días después); una elegible ⇒ `OFFICIAL`; dos ⇒ `IN_REVIEW/DUPLICATE`; captura sin semana ⇒ `NO_REFERENCE_WEEK`; fin fuera del margen ⇒ `INCOHERENT_WEEK`; sin lecturas ⇒ `NO_MEASUREMENT`; `PENDING`, observada, excluida o `SUPERSEDED` nunca `OFFICIAL`; decisión `CHOOSE` vigente resuelve el duplicado solo si la instantánea coincide con las candidatas y su `validatedRevisionId`; una corrección registrada sin validar no invalida la decisión y la lectura elegida sigue `OFFICIAL` con su versión validada anterior; validada la corrección, el par pasa a `IN_REVIEW`; `KEEP_PROVISIONAL` deja la lectura fuera sin crear revisión; 24 h y 30 días nunca entran
- [X] T052 [P] [US3] Escribir `{UPTT}/domain/policy/WeeklyOfficialCalculatorTest.java`: porcentaje del par = `reported_percent` (procedencia `REPORTED`) o `UptimeFormula` de los cuatro estados (`DERIVED_FROM_STATES`); semana = media de pares `OFFICIAL`; rango con 100, 90 y 50 ⇒ 80,00 (no 72,50); redondeo final a 2 `HALF_UP`; un 0 % participa; `NO_MEASUREMENT` e `IN_REVIEW` no; cobertura = pares oficiales / esperados; `inReview` cuenta pares; la semana exacta de `UptimeCalculator` no cambia
- [X] T053 [P] [US3] Escribir `{UPTT}/api/WeeklyReportCaptureApiTest.java`: `captureMode=WEEKLY_REPORT` con Desde/Hasta con segundos guarda `KNOWN_RANGE` + `ROLLING_7D` + semana; sin horario guarda `REFERENCE_WEEK` con «Horario real no informado» y sin horas generadas; semana no lunes o no cerrada da 400 `UPTIME_WEEK_NOT_ALIGNED` o `UPTIME_WEEK_NOT_CLOSED`; misma identidad da los 409 vigentes; una semana sin lecturas previas se puede registrar; `captureMode` omitido conserva el comportamiento actual; B7 (24 h del `2026-11-29T08:15:00` al `2026-11-30T08:15:00`) conserva el intervalo con segundos y el rótulo PROVISIONAL; con una ejecución `COMPLETED` sembrada antes (el libro diario solo escribe cuando `WeeklyRecognitionGate.isEnabled()`), validar una lectura semanal agrega una fila `VALIDATION` al libro con `run_id` nulo, y sin ejecución no agrega ninguna
- [X] T054 [P] [US3] Escribir `{UPTT}/api/WeeklyOfficialSummaryApiTest.java`: sin ejecución `COMPLETED`, `weeklyOfficial.enabled = false` y la vista es la de 006; con ella, bloque de `{SPEC}/contracts/uptime-weekly-official-api.md` §3 (método, rótulo, `kpi`, `weeks` con `MEASURED`, `NO_MEASUREMENT` e `IN_REVIEW`, `connectors` con procedencia, vía, horario real y estados); «Últimos 7 días» con semana muestra una semana y las ventanas no reconocidas aparte como PROVISIONAL; «Semanas oficiales» sin rango va desde el primer informe oficial hasta la última semana cerrada; apertura en la semana más reciente con cifra oficial (FR-134); un solo informe ⇒ un punto; Gerente, Supervisor y Asistente ven `inReview` como número; la semana exacta sigue igual
- [X] T055 [P] [US3] Escribir `{UPTT}/api/WeeklyOfficialReportTest.java`: PDF con «Informe semanal oficial · Porcentaje informado por Enerlink» en lugar de «PROVISIONAL · …» e «Informe sin horario real · …» para lo reconocido; Excel con la hoja «Informe semanal oficial» y las columnas de `{SPEC}/contracts/reports.md` §2.2 (0 % como número con formato `0.00 %`; «Sin medición», «En revisión» y «No informado» como texto); fila por semana y del rango con la media de pares; tabla de tendencia por método; reconocimiento no habilitado ⇒ igual que 006; un informe archivado antes conserva su huella
- [X] T056 [P] [US3] Escribir `{UPTT}/api/Feature012UptimeCoherenceTest.java`: con `WeeklyOfficialFixture` y el mismo corte, cifras, rótulos, método, semanas, horas de Enerlink, cobertura y estados de `GET /summary` iguales al texto del PDF y a las celdas del Excel (FR-135)
- [X] T057 [P] [US3] Escribir pruebas del frontend: `{FUPT}/presentation/capture-page/capture-page.spec.ts` (tipo «Informe semanal oficial»; `sarc-week-select` con `allowOther`; horario real opcional con segundos; «Guardar y siguiente» no arrastra valores; 24 h sin cambios), `{FUPT}/application/capture-facade.spec.ts` y `{FUPT}/application/dashboard-facade.spec.ts` (bloque oficial, apertura), y pruebas de `dashboard-page` y `dashboard-results` (sin PROVISIONAL en lo oficial; dos gráficas `sarc-chart-view` con `null` rotulado «Sin medición» o «En revisión» en tooltip y tabla accesible; un punto visible con valor, semana y método; columnas «Procedencia» y «Vía»)

### Implementation for User Story 3

- [X] T058 [P] [US3] Crear `{UPT}/domain/policy/WeeklyOfficialPolicy.java` según `{SPEC}/data-model.md` §2.5 (margen de 7 días como constante de política `012-WEEKLY-1`). Hace pasar T051
- [X] T059 [P] [US3] Crear `{UPT}/domain/policy/WeeklyOfficialCalculator.java` (§2.6 y §2.7) y ampliar `UptimeCalculator.reportMean` para admitir capturas con `reference_week`, sin cambiar sus resultados actuales. Hace pasar T052
- [X] T060 [US3] Crear la entidad, repositorio y adaptador de `upt_weekly_recognition_entry` en `{UPT}/infrastructure/persistence/` y `{UPT}/application/service/WeeklyRecognitionLedger.java`, que agrega la fila de una lectura semanal en la misma transacción (`trigger` `VALIDATION`, `CORRECTION`, `EXCLUSION`, `RESTORATION`, `IMPORT_CONFIRMED`) solo cuando `WeeklyRecognitionGate.isEnabled()` (las filas `REVIEW_DECISION` de T074 no dependen de esa condición); llamarlo desde `MeasurementService`, `MeasurementValidationService` y `UptimeImportService` en `{UPT}/application/service/`
- [X] T061 [US3] Ampliar `{UPT}/api/request/RegisterMeasurementRequest.java` con `captureMode` (`RANGE` por defecto, `WEEKLY_REPORT`), `periodStart`/`periodEnd` opcionales solo con `WEEKLY_REPORT` y `referenceWeek` obligatoria con él, y `{UPT}/application/service/MeasurementService.java` para crear `KNOWN_RANGE` + semana o `REFERENCE_WEEK` sin horas. Hace pasar T053
- [X] T062 [US3] Crear `{UPT}/application/service/WeeklyOfficialService.java` (hechos del rango, decisiones vigentes, política y calculadora; alcance de 005) e integrarlo en `{UPT}/application/service/UptimeQueryService.java` y `{UPT}/application/result/UptimeView.java` (`weeklyOfficial` con `enabled` desde `WeeklyRecognitionGate`, apertura FR-134, «Últimos 7 días» con semana y «Semanas oficiales» con rango), y la respuesta de `GET /summary` en `{UPT}/api/response/`. Hace pasar T054
- [X] T063 [US3] Modificar `{UPT}/infrastructure/report/UptimePdfRenderer.java`, `UptimeExcelRenderer.java` y `{UPT}/application/service/UptimeReportService.java` para usar el mismo `UptimeView` y `cutOff` con las secciones, hoja y tabla de tendencia de `{SPEC}/contracts/reports.md` §2. Hace pasar T055 y T056
- [X] T064 [US3] Actualizar el contrato OpenAPI y los tipos; ampliar `{FUPT}/data-access/uptime-api.ts`
- [X] T065 [US3] Modificar `{FUPT}/application/capture-facade.ts`, `{FUPT}/presentation/capture-page/capture-page.ts` y `{FUPT}/presentation/measurement-form/measurement-form.ts`: tipo «Informe semanal oficial», `sarc-week-select` con `purpose=CAPTURE` y `allowOther` en lugar del `input type="date"` «Semana de referencia del informe» (también para «Últimos 7 días»), horario real opcional `datetime-local` con `step="1"` (ui-controls §4)
- [X] T066 [US3] Modificar `{FUPT}/application/dashboard-facade.ts`, `{FUPT}/presentation/dashboard-page/` y `{FUPT}/presentation/dashboard-results/` según ui-controls §3: bloque «Informe semanal oficial» con KPI, cobertura, «En revisión: N» y método; dos gráficas por método; columnas «Procedencia» y «Vía»; «Sin semanas oficiales no se dibuja tendencia» solo cuando no hay ningún punto de ningún método. Hace pasar T057
- [X] T067 [US3] Cierre de US3: `code-review`, `impeccable` del tablero y la captura a 360 y 1440 px en claro y oscuro (un solo punto visible, SC-110), y evidencia en `{SPEC}/evidencias/us3.md` (B5 a B8)

**Checkpoint**: lo oficial se ve como «Informe semanal oficial» en todas las salidas.

---

## Phase 6: User Story 4 - Reconocer como oficiales los informes semanales ya registrados (Priority: P1)

**Goal**: simulación, aplicación idempotente y reanudable, resumen, huellas, reversión y revisión de casos semanales con decisiones individuales y en lote (FR-121 a FR-126, FR-137).

**Independent Test**: en una copia de prueba con lecturas identificables, ambiguas y duplicadas, ejecutar el reconocimiento; comprobar el resultado por categoría, valores y fechas sin cambios, la cola de revisión y los informes emitidos intactos (B2 a B4; SC-105, SC-106, SC-107).

### Tests for User Story 4 ⚠️

- [X] T068 [P] [US4] Escribir `{UPTT}/api/WeeklyReviewApiTest.java` con `WeeklyOfficialFixture`: `GET /weekly-cases` lista C3, C4, C5, C6 y C7 con su motivo, `samePercent`, candidatas y totales por motivo; decisión individual `CHOOSE` en C4 con justificación deja C4 oficial y la otra como «No representa el informe oficial»; lote con C3 y C5 por `REPORT_FILE` aplica a ambos con el mismo `decisionBatchId` y la justificación en cada fila; lote con C5 por `CAPTURE` lo devuelve en `keptInReview` con `ROUTE_NOT_UNIQUE`; lote con C4 lo devuelve en `rejected` con `PERCENT_DIFFERS`; «mismo porcentaje» compara a dos decimales; candidatas cambiadas desde la consulta dan 409 `UPTIME_WEEKLY_CASE_CHANGED` (las peticiones envían `candidateRevisions`); registrar una corrección de la lectura elegida de C3 sin validarla deja C3 oficial con la versión validada anterior, y validarla lo devuelve a `IN_REVIEW`; `ASSIGN_WEEK` en C6 usa `temporal-classification` y deja `upt_measurement_temporal_change`; `KEEP_PROVISIONAL` en C7; sin justificación 400 `UPTIME_WEEKLY_JUSTIFICATION_REQUIRED`; ningún par en revisión, pendiente, observado o excluido entra en `kpi.pairs` ni en el Excel (SC-106); sin ejecución `COMPLETED`, `GET /weekly-cases` lista los casos y una decisión se guarda con su fila `REVIEW_DECISION` en el libro, mientras la vista sigue como en 006 hasta aplicar el reconocimiento
- [X] T069 [P] [US4] Escribir `{UPTT}/api/WeeklyRecognitionApiTest.java`: `GET …/recognition/preview` no escribe nada y devuelve `byWeek`, `byReason`, `marginHistogram` (`0-1`, `1-3`, `3-7`, `7-10`, `>10` días), `marginSensitivity` (3, 7 y 10 días) y `measurementsChecksum`; `POST …/recognition` sin clave da 400 `UPTIME_RECOGNITION_KEY_INVALID`, con clave crea la ejecución y la deja `COMPLETED` con `afterChecksum = beforeChecksum`; la misma clave devuelve la misma ejecución; otra clave con una ejecución `QUEUED`, `RUNNING`, `INTERRUPTED`, `FAILED` o `COMPLETED` da 409 `UPTIME_RECOGNITION_ALREADY_ACTIVE`; el libro tiene una fila por lectura evaluada; `revoke` con motivo deja `REVOKED` y `weeklyOfficial.enabled = false`; `GET …/recognition/current` devuelve 204 sin ejecuciones, la ejecución no revocada cuando existe y, si todas están revocadas, la última revocada; volver a aplicar con otra clave tras `revoke` crea otra ejecución `COMPLETED` con las mismas cifras, sin conflicto en el libro y conservando las filas de la revocada; conteos y valores de `upt_measurement*` y huellas de informes archivados iguales antes y después (SC-105, SC-107)
- [X] T070 [P] [US4] Escribir `{UPTT}/application/service/WeeklyRecognitionInterruptionTest.java`: una ejecución interrumpida a mitad de lotes queda `INTERRUPTED` al arrancar (recuperación), `retry` la continúa con la misma `runId` sin duplicar filas del libro gracias al índice único `(run_id, measurement_id, measurement_version)`, y una huella distinta (una lectura validada por otro usuario a mitad de la ejecución) la deja `FAILED` con `failureReason = CHECKSUM_CHANGED` y 409 `UPTIME_RECOGNITION_CHECKSUM_CHANGED` sin habilitar la vista; su `retry` da 409 `UPTIME_RECOGNITION_RETRY_NOT_ALLOWED`; revocarla y volver a aplicar con otra clave termina `COMPLETED`; una `FAILED` con `failureReason = ERROR` sí admite `retry`
- [X] T071 [P] [US4] Ampliar `{UPTT}/api/UptimeSecurityTest.java`: casos y decisiones solo Administrador y Analista; preview, `GET …/recognition/current`, `GET …/recognition/{runId}`, aplicar, reintentar y revocar solo Administrador (Analista también 403 en estos); Gerente, Supervisor y Asistente 403 en todos ellos; sin sesión 401; `POST` sin CSRF 403
- [X] T072 [P] [US4] Escribir pruebas del frontend: `{FUPT}/application/review-facade.spec.ts` y `{FUPT}/presentation/review-page/review-page.spec.ts` (sección «Casos semanales» con chips por motivo y conteo, filtro «Mismo porcentaje», selección múltiple solo en duplicados de igual porcentaje, diálogo de lote con vía y justificación, resumen «Aplicados N · Siguen en revisión M»; la sección se muestra y permite decidir también con `enabled = false`; panel «Reconocimiento del histórico» según ui-controls §8.1: no se renderiza para Analista ni lectores; el estado inicial sale de `GET …/recognition/current` (204 = «Sin aplicar»); «Aplicar» deshabilitado hasta ver el resumen; mientras se calcula el resumen, «Ver resumen» y «Aplicar» deshabilitados, «Calculando resumen…» en `aria-live` y el resumen anterior visible con su fecha; un error de la simulación muestra `.form-alert` y no habilita «Aplicar»; avance en `aria-live` con consulta cada 5 s durante `RUNNING`; acciones por estado según la tabla de §8.1, con solo «Revertir» y el texto de horario cuando `failureReason = CHECKSUM_CHANGED`; diálogo de aplicar con foco inicial en «Cancelar» e `Idempotency-Key` estable en reintentos; revertir exige motivo; los 409 se muestran en `.form-alert` y recargan el estado)

### Implementation for User Story 4

- [X] T073 [P] [US4] Crear la entidad, repositorio y adaptador de `upt_weekly_review_decision` en `{UPT}/infrastructure/persistence/` (lectura de decisiones vigentes por rango, `superseded_at` al reemplazar)
- [X] T074 [US4] Crear `{UPT}/application/service/WeeklyReviewService.java` (`@PreAuthorize` de editores): casos desde `WeeklyOfficialPolicy`, decisión individual con instantánea de candidatas, lote por vía que solo aplica donde la vía deja una candidata, `ASSIGN_WEEK` por el flujo de `temporal-classification` con una versión de política nueva, `KEEP_PROVISIONAL`, auditoría y fila `REVIEW_DECISION` en el libro. Los casos se consultan y deciden también antes de aplicar el reconocimiento (para dejar resueltos los duplicados antes de habilitar la vista); la fila `REVIEW_DECISION` se escribe siempre, sin depender de `WeeklyRecognitionGate`. Hace pasar T068
- [X] T075 [US4] Crear `{UPT}/application/service/WeeklyRecognitionService.java` (patrón de `UptimeTemporalTransitionService`): `preview` de solo lectura con resumen, histograma y sensibilidad del margen; huella SHA-256 de ids, versiones, valores, fechas, revisión, estado y validación de `upt_measurement*`; `run` con `Idempotency-Key` en lotes de 500 mediciones, cada lote en su transacción, filas `HISTORICAL_RUN`; comparación de huellas al terminar (`FAILED` con `failure_reason` `CHECKSUM_CHANGED` o `ERROR`); `retry` solo para `INTERRUPTED` y `FAILED (ERROR)`, con 409 `UPTIME_RECOGNITION_RETRY_NOT_ALLOWED` en otro caso; `retry` y `revoke` auditados; sin bloquear las escrituras de los analistas durante la ejecución. Hace pasar T069
- [X] T076 [US4] Ampliar `{UPT}/infrastructure/bootstrap/InterruptedUptimeImportRecovery.java` (o crear `InterruptedWeeklyRecognitionRecovery.java` junto a él) para marcar `INTERRUPTED` las ejecuciones `RUNNING` al arrancar. Hace pasar T070
- [X] T077 [US4] Agregar a `{UPT}/api/controller/UptimeWeeklyController.java` `GET /weekly-cases`, `POST /weekly-cases/decisions`, `POST /weekly-cases/decisions/batch`, `GET /weekly-official/recognition/preview`, `POST /weekly-official/recognition`, `GET /weekly-official/recognition/current`, `GET /weekly-official/recognition/{runId}`, `POST …/{runId}/retry` y `POST …/{runId}/revoke`, con las peticiones y respuestas de `{SPEC}/contracts/uptime-weekly-official-api.md` §4 y §5. Hace pasar T071
- [X] T078 [US4] Actualizar el contrato OpenAPI y los tipos; ampliar `{FUPT}/data-access/uptime-api.ts`
- [X] T079 [US4] Modificar `{FUPT}/application/review-facade.ts` y `{FUPT}/presentation/review-page/review-page.ts` con la sección «Casos semanales» y el diálogo de lote (ui-controls §8), y el panel «Reconocimiento del histórico» con su diálogo de aplicar y el de revertir (reutilizando `{FUPT}/presentation/justification-dialog/`) según ui-controls §8.1. Hace pasar T072
- [X] T080 [US4] Ejecutar la simulación de `{SPEC}/quickstart.md` §B2 y §B3 sobre una copia restaurada en un PostgreSQL 18 desechable (nunca la base de `compose`): preview, aplicación con interrupción y `retry`, comprobación de huellas y conteos, `revoke`, nueva aplicación con otra clave (mismas cifras, libro sin conflictos y con las filas de la revocada conservadas) y el caso de huella distinta del paso 8 de §B2; guardar el resumen agregado (sin datos identificables) en `{SPEC}/evidencias/reconocimiento/preview-<fecha>.json` y el análisis del margen de 7 días en `{SPEC}/evidencias/reconocimiento/margen.md`; si 7 días deja fuera 1 % o más de las capturas con horario, detenerse y llevar la cifra al responsable antes de publicar; destruir el entorno
- [X] T081 [US4] Cierre de US4: `code-review`, `migration` (verificar procedimiento repetible y reversión), `impeccable` de «Casos semanales», evidencia en `{SPEC}/evidencias/us4.md` (B2 a B4)

**Checkpoint**: el histórico se reconoce con evidencia y sin tocar mediciones.

---

## Phase 7: User Story 5 - Registrar 0 % y caídas de varias semanas (Priority: P1)

**Goal**: 0 % válido, semanas completas y consecutivas, semana parcial, 0 % solo como porcentaje, errores por campo que conservan lo digitado y «0,00 %» distinto de «Sin medición» (FR-140 a FR-146).

**Independent Test**: conector C10 con 98 %, 0 % (10.080 min), 0 % (10.080 min), nada y 95 %; comprobar Captura, tablero, gráfica, PDF y Excel (§C del quickstart; SC-109).

### Tests for User Story 5 ⚠️

- [X] T082 [P] [US5] Ampliar `{UPTT}/domain/policy/MeasurementRulesTest.java`: 0 % con 10.080 min fuera de línea y resto 0 es validable sin observaciones; dos semanas consecutivas iguales no chocan; semana parcial con 7.200 min se calcula con sus tiempos; `statesReported = false` con 0 % no agrega `DURATION_INVALID` y es validable; `ZERO_PERCENT_WITH_UPTIME_STATES` (no validable, campo `availableMinutes` u `occupiedMinutes`, esperado 0) con el mensaje «Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h»; `FULL_OFFLINE_WITH_PERCENT` (no validable, campo `reportedPercent`, esperado 0); un estado especial «Sin datos» con porcentaje 0 se rechaza como hoy (005 FR-015: «Sin datos» no lleva porcentaje) y el 0 % solo se acepta como medición; las observaciones vigentes no cambian
- [X] T083 [P] [US5] Escribir `{UPTT}/api/ZeroPercentTraceTest.java`: C10 recorre captura, validación, `WeeklyOfficialCalculator`, `TrendPoint` y PDF/Excel; semanas 2 y 3 como 0,00 % (número 0 en Excel), semana 4 como «Sin medición» (texto, nunca 0 ni vacía); `POST /measurements` devuelve las observaciones con `field`, `entered`, `expected` y `message`; el 0 % solo porcentaje muestra estados «No informado»; una fila del Excel semanal con porcentaje y sin estados se importa con `states_reported = false` (006 FR-008)
- [X] T084 [P] [US5] Escribir pruebas del frontend: `{FUPT}/presentation/measurement-form/measurement-form.spec.ts` (casilla «Enerlink solo informó el porcentaje» oculta los estados; acción «Semana completa fuera de línea» rellena 0, 0, 0, 10.080 y 0 % solo con tipo semanal y semana cerrada, deja los valores editables y envía la lectura con el mismo origen de ingreso manual que lo digitado, sin marca de cálculo automático (FR-142); observaciones como `mat-error` bajo el campo con «se digitó X; debería ser Y», resumen en `.form-alert role="alert"`, foco al primer error; el formulario no se reinicia) y `{FUPT}/presentation/correction-form/correction-form.spec.ts` (errores por campo)

### Implementation for User Story 5

- [X] T085 [US5] Modificar `{UPT}/domain/policy/MeasurementRules.java` (estados no informados y las dos observaciones, evaluadas solo al registrar o corregir) y el modelo de observación para llevar `field`, `entered` y `expected`. Hace pasar T082
- [X] T086 [US5] Persistir `states_reported` en la revisión y en la fila de importación en `{UPT}/infrastructure/persistence/`, aceptarlo en `RegisterMeasurementRequest`, `CorrectMeasurementRequest` y `MeasurementService` (400 `UPTIME_STATES_NOT_REPORTED_INVALID`), y marcarlo en `{UPT}/application/service/UptimeImportProcessor.java` para filas con porcentaje y sin estados
- [X] T087 [US5] Mostrar «No informado», «0,00 %» y «Sin medición» en `UptimePdfRenderer`, `UptimeExcelRenderer` y en la respuesta de medición. Hace pasar T083
- [X] T088 [US5] Actualizar el contrato OpenAPI y los tipos; modificar `{FUPT}/presentation/measurement-form/measurement-form.ts` y `{FUPT}/presentation/correction-form/correction-form.ts` según ui-controls §4. Hace pasar T084
- [X] T089 [US5] Cierre de US5: `code-review`, `impeccable` del formulario con errores a 360 px en claro y oscuro, evidencia en `{SPEC}/evidencias/us5.md` (§C)

**Checkpoint**: caídas registradas y distinguidas de la ausencia de medición.

---

## Phase 8: User Story 6 - Ver las incidencias sin ticket en el Tablero y el reporte de gestión (Priority: P2)

**Goal**: bloque propio de conteo por resultado y tipo, fuera de los indicadores de tickets, igual en tablero, PDF y Excel (FR-116 a FR-118).

**Independent Test**: con 4 tickets y 3 sin ticket en el período, comparar tablero, PDF y Excel antes y después de registrar los sin ticket (A16; SC-104).

**Depende de**: US1 (registros sin ticket) y, para el caso convertido, US2.

### Tests for User Story 6 ⚠️

- [X] T090 [P] [US6] Escribir `{INCT}/application/service/TicketlessCountsTest.java` (Testcontainers): incidencias con hora del aviso en `[from, to)`; no cuenta las anuladas o convertidas antes del corte y sí las anuladas o convertidas después; filtros de red, clase y tipo; con filtro de prioridad 0 y la nota «Las incidencias sin ticket no tienen prioridad»; invariantes `total = resolved + noActionRequired` y `Σ byType = total`
- [X] T091 [P] [US6] Ampliar `{INCT}/api/ManagementReportApiTest.java`: `GET /summary` con `ticketless`; PDF con «Incidencias sin ticket: 3», «Resueltas: 2», «Sin acción requerida: 1», reparto por tipo y la nota «Las incidencias sin ticket no forman parte de los indicadores de tiempo de tickets.»; Excel con las filas en «Resumen» y la hoja «Sin ticket» con las columnas de `{SPEC}/contracts/reports.md` §1.2 y tantas filas como `total`; tickets únicos, episodios, promedios T0–T4, denominadores y prioridades iguales a los de un período sin sin ticket; la huella incluye el bloque; un informe archivado antes conserva la suya
- [X] T092 [P] [US6] Escribir la prueba de `{FINC}/presentation/dashboard-page/dashboard-page.ts` (`dashboard-page.spec.ts`) y `{FINC}/application/dashboard-facade.spec.ts`: bloque «Incidencias sin ticket» separado de los indicadores de tiempo, con resultado, tipo y nota

### Implementation for User Story 6

- [X] T093 [US6] Agregar `TicketlessCounts` a `ManagementData` y calcularlo en `{INC}/application/service/IncidentManagementQuery.java` con el mismo `cutOff` y la transacción `REPEATABLE READ`; agregar `ticketless` a `{INC}/api/response/IncidentSummaryResponse.java`. Hace pasar T090
- [X] T094 [US6] Modificar `{INC}/infrastructure/report/ManagementReportPdfRenderer.java` y `ManagementReportExcelRenderer.java` (bloque, nota, filas de «Resumen», hoja «Sin ticket» con `ElementLabelComposer`) y la huella del informe. Hace pasar T091
- [X] T095 [US6] Actualizar el contrato OpenAPI y los tipos; modificar `{FINC}/application/dashboard-facade.ts` y `{FINC}/presentation/dashboard-page/dashboard-page.ts`. Hace pasar T092
- [X] T096 [US6] Cierre de US6: `code-review`, evidencia en `{SPEC}/evidencias/us6.md` (A16)

**Checkpoint**: conteo coherente en las tres salidas.

---

## Phase 9: User Story 7 - Elegir semanas con un selector compacto en el tablero de Uptime (Priority: P2)

**Goal**: el selector compacto reemplaza el campo de fecha de «Últimos 7 días»; los chips aplican y anuncian su período; el calendario de rango solo con «Personalizado» (FR-150 a FR-153).

**Independent Test**: con datos en cuatro semanas, abrir el tablero, cambiar de semana con teclado y con puntero, pasar a «Personalizado» y volver, en escritorio y a 360 px (§D 1 a 6; SC-112).

**Depende de**: T018 a T022 (lista de semanas y selector) y, para ver la cifra oficial, US3.

### Tests for User Story 7 ⚠️

- [X] T097 [P] [US7] Escribir `{FUPT}/presentation/uptime-filter-bar/uptime-filter-bar.spec.ts`: «Últimos 7 días» muestra `sarc-week-select` con `defaultWeek` (la más reciente con datos para los filtros, FR-151) y ya no el `input type="date"`; la apertura con «Más reciente» sigue tomando la semana de FR-134 que devuelve `GET /summary`, aunque difiera de `defaultWeek`; el chip activo tiene `aria-selected="true"` y el texto del período aplicado debajo; `mat-date-range-input` solo con «Personalizado» y límite de 366 días; «Semanas oficiales» muestra «Desde la semana» y «Hasta la semana»; cambiar de semana son dos acciones con teclado
- [X] T098 [P] [US7] Ampliar `{FUPT}/application/dashboard-facade.spec.ts`: al cambiar los filtros se recarga la lista de semanas; si la elegida desaparece se selecciona la más reciente y se anuncia en la región `aria-live`; lista vacía deshabilita el selector

### Implementation for User Story 7

- [X] T099 [US7] Modificar `{FUPT}/presentation/uptime-filter-bar/uptime-filter-bar.ts` y `{FUPT}/application/dashboard-facade.ts` según ui-controls §1 y §2 (chips como `mat-chip-listbox` de selección única con `aria-label="Período"`, `sarc-week-select` con `purpose=DASHBOARD` y filtros activos, rango de semanas para «Semanas oficiales»). Hace pasar T097 y T098
- [X] T100 [US7] Cierre de US7: `code-review`, verificación en navegador a 360, 390, 768, 1024 y 1440 px en claro y oscuro (sin desplazamiento horizontal a 360 px), evidencia en `{SPEC}/evidencias/us7.md`

**Checkpoint**: tablero de Uptime con selector compacto.

---

## Phase 10: User Story 8 - Selectores, filtros y campos coherentes en todos los módulos (Priority: P3)

**Goal**: verificar y corregir las 63 pantallas del inventario y las nuevas según FR-161 a FR-166, sin cambiar reglas de negocio (FR-160 a FR-167).

**Independent Test**: matriz de `{SPEC}/contracts/ui-controls.md` §11 a 1440, 1024, 768, 390 y 360 px, en claro y oscuro, con puntero y solo teclado (SC-113, SC-114).

**Depende de**: US1 a US7 terminadas (las pantallas nuevas entran al inventario).

- [X] T101 [US8] Crear `{SPEC}/evidencias/controles/README.md` con el inventario de ui-controls §9 más las pantallas nuevas (`week-select`, detalle sin ticket, diálogo «Abrir ticket», «Casos semanales», panel «Reconocimiento del histórico» con sus diálogos de aplicar y revertir), confirmando el número de campos de cada archivo, y una tabla de resultado por pantalla × criterio
- [X] T102 [P] [US8] Verificar con el sandbox de navegador y axe-core las pantallas de Autenticación y Usuarios (`{FE}/features/auth/presentation/login-page/`, `change-password-page/`, `{FE}/features/users/presentation/users-page/`, `user-form-dialog/`) con la matriz de ui-controls §11 y anotar los hallazgos en el README
- [X] T103 [P] [US8] Verificar las pantallas de Inventario (`{FE}/features/inventory/presentation/inventory-page/`, `equipment-form-dialog/`, `schedule-dialog/`, `connector-type-dialog/`, `external-identity-dialog/`, `equipment-import-batch-page/`) y anotar hallazgos
- [X] T104 [P] [US8] Verificar las pantallas de Consumo (`{FE}/features/consumption/presentation/consumption-filter-bar/`, `sessions-page/`, `equipment-filter/`, `energy-review-dialog/`, `session-action-dialog/`, `import-batch-page/`), confirmando que D13 (mes corriente) no cambia, y anotar hallazgos
- [X] T105 [P] [US8] Verificar las pantallas de Intermitencias (`{FE}/features/intermittency/presentation/intermittency-filter-bar/`, `capture-page/`, `correction-form/`, `import-row-editor/`, `windows-page/`, `open-windows-panel/close-window-dialog.ts`, `point-test-dialog/`, `points-filter/`, `point-picker/`, `reviewed-days-panel/`, `row-decision-panel/`, `justification-dialog/`) y anotar hallazgos
- [X] T106 [P] [US8] Verificar las pantallas de Uptime (`{FUPT}/presentation/uptime-filter-bar/`, `capture-page/`, `measurement-form/`, `correction-form/`, `justification-dialog/`, `connector-filter/`, `pending-links-page/`, `review-page/` con «Casos semanales» y el panel «Reconocimiento del histórico» y sus diálogos de aplicar y revertir, `import-batch-page/`) y anotar hallazgos
- [X] T107 [P] [US8] Verificar las pantallas de Incidencias (los 22 archivos de `{FINC}/presentation/` del inventario más `ticketless-detail-page/` y `open-ticket-dialog/`) y anotar hallazgos
- [X] T108 [P] [US8] Verificar Informes y compartidos (`{FE}/features/reports/presentation/issued-reports-page/`, `managerial-report-dialog/`, `{FE}/shared/ui/period/period-filter/`, `{FE}/shared/imports/import-dialog/`, `import-classification-filter.ts`, `{FE}/shared/ui/week-select/`) y anotar hallazgos
- [X] T109 [US8] Corregir los hallazgos de T102 a T108 en los archivos señalados, reutilizando los patrones de ui-controls §10 (contorno de 56 px, `floatLabel="always"`, `--sarc-filter-columns`, `mat-hint`, `mat-error` con `aria-describedby`, `.form-alert`, foco visible, objetivos ≥ 24 × 24 px), sin cambiar valores por defecto, límites, validaciones, cálculos, permisos ni reportes; agregar o ajustar la prueba de componente de cada corrección de foco o `aria`
- [X] T110 [US8] Repetir la matriz completa sobre las pantallas corregidas, ejecutar `impeccable` en modo auditoría y `design:accessibility-review`, guardar una captura por pantalla, ancho y tema en `{SPEC}/evidencias/controles/` y completar el README (SC-113)
- [X] T111 [US8] Cierre de US8: `code-review` del diff visual y ejecución de las pruebas de todos los módulos sin cambios en valores esperados (FR-167)

**Checkpoint**: controles coherentes en todos los módulos.

---

## Phase 11: Polish & Cross-Cutting Concerns

**Purpose**: regresión, rendimiento, seguridad, quickstart y documentación.

- [X] T112 [P] Escribir `{BT}/Feature012RegressionBaseline.java` (patrón de `Feature010RegressionBaseline`): Consumo, Inventario, Intermitencias, Uptime (semana exacta y provisionales), Incidencias 010, Informes y Usuarios dan lo mismo antes y después de registrar incidencias sin ticket, convertirlas, reconocer el histórico y emitir informes (SC-114)
- [X] T113 [P] Escribir `{BT}/Feature012PerformanceBench.java` (Testcontainers; cada operación se calienta una vez y se mide el p95 de 20 repeticiones, como en «Performance Goals» del plan): Registro con 5.000 tickets y 5.000 sin ticket p95 < 1 s; `GET /uptime/summary` con 52 semanas y 300 conectores p95 < 1,5 s; apertura de ticket p95 < 0,5 s; preview del histórico con 20.000 lecturas < 30 s en la peor de 3 ejecuciones; anotar resultados en `{SPEC}/evidencias/rendimiento.md`
- [X] T114 Ejecutar la skill `security-review` sobre el diff completo (permisos de los endpoints nuevos, SQL de la unión con `= ANY`, nombres de archivo de evidencias, claves de idempotencia, ocultamiento de anuladas y de casos semanales) y corregir lo que encuentre
- [X] T115 Verificar ArchUnit (dominio sin Spring en `{INC}/domain/model/ticketless/`, `{UPT}/domain/model/weekly/` y `{UPT}/domain/policy/WeeklyOfficial*`) y la comprobación de migraciones inmutables de CI (V001 a V022 sin cambios)
- [X] T116 Recorrer `{SPEC}/quickstart.md` (A, B, C, D y E) en el sandbox con datos sintéticos, en escritorio y a 360 px, y registrar el resultado en `{SPEC}/evidencias/quickstart.md`; los cronómetros de SC-101 y SC-108 se hacen en T120
- [X] T117 Ejecutar las puertas finales: `./mvnw.cmd test` completo con `OpenApiContractTest` sin actualizar, `npm run api:types` sin diferencias, `npm test -- --watch=false`, `npm run lint`, `npm run format:check` y `npm run build` (bundle inicial ≤ 500 kB), y compararlas con `{SPEC}/evidencias/linea-base.md`
- [X] T118 Actualizar la documentación: estado de `{SPEC}/spec.md`, evidencia del cierre en `{SPEC}/quickstart.md`, CC-PRD-012 en `documents/control-cambios-prd.md` (implementada, sin publicar) y la memoria de estado de features; cerrar los puertos 8080, 4200 y 5432 si quedaron abiertos
- [X] T119 Preparar, sin ejecutar, la puesta en marcha de `{SPEC}/quickstart.md` §F (ensayo previo, flujo de publicación con aprobación de `production`, ejecución del reconocimiento por un Administrador fuera del horario de captura, con aviso previo a los analistas y la conducta ante `CHECKSUM_CHANGED` (revocar y volver a aplicar), revisión de casos e *issue* `ensayo-restauracion`); publicar y operar en producción requiere la autorización explícita del responsable
- [X] T121 Corrección del responsable (2026-12-05): la incidencia sin ticket sigue el mismo flujo que un ticket, sin número. Backend: `inc_ticket.ticket_number` nulo, `number_assigned_at` y evento `TICKET_NUMBER_ASSIGNED` (V026); `withTicket` en `CreateTicketRequest`; `POST /incidents/tickets/{id}/assign-number`; Registro, «Control de tickets» y bloque de gestión con los dos casos; informes con la referencia conocida al corte. Se retira la pila `ticketless` (controlador, servicios, dominio y pruebas). Frontend: mismo formulario con `withTicket`, «Asignar ticket» en el detalle, Registro con Abierto/Cerrado y un solo detalle. Pruebas: `TicketlessFlowApiTest`, `IncidentRegistryApiTest`, `ManagementReportApiTest`, `IncidentSecurityTest`, `Feature012RegressionBaseline`
- [X] T122 Corrección del responsable (2026-12-05): el «Informe semanal oficial» se muestra siempre; se retira la compuerta `WeeklyRecognitionGate` y el reconocimiento solo escribe el libro. Pruebas de uptime ajustadas (`WeeklyOfficialSummaryApiTest`, `UptimeWeeksApiTest`, `WeeklyOfficialReportTest`, `UptimeReportConsistencyTest` y las del reconocimiento)
- [X] T123 Decisión del responsable (2026-12-05): retirar las tablas aparte de V024. `V027__retirar_tablas_sin_ticket_v024.sql` borra `inc_ticketless_*` y `inc_ticket.source_ticketless_id`; `PRIOR_HANDLING` se conserva en `ck_inc_event_type`. Prueba: `Feature012MigrationOrderTest` (V023 a V027 y sin tablas `inc_ticketless_*`)
- [X] T120 Coordinar con el responsable una sesión cronometrada con una persona en el sandbox con datos sintéticos (sin producción): SC-101, cinco registros sin ticket (A1 a A3 y una de otro tipo y clase), cada uno en menos de 90 s; SC-108, cinco cifras del tablero (oficial, semana exacta y provisional), cada una identificada en menos de 10 s con su método. Registrar tiempos y observaciones, sin nombres, en `{SPEC}/evidencias/sesion-cronometrada.md`; si un criterio falla, anotar la causa y llevarla al responsable antes de publicar. **Hecha el 2026-12-05** (`{SPEC}/evidencias/sesion-cronometrada.md`): el responsable inició la sesión y Claude operó el navegador; SC-101 cumple (cinco registros entre 20,5 y 53,9 s, sin consumir número) y SC-108 cumple (cinco cifras con su método al lado). Se corrigió el texto «ticket» en los diálogos de cierre, reapertura y casos abiertos de una incidencia sin número. El cronómetro con un analista queda como seguimiento con el primer uso real, como SC-001 y SC-007 en la 010

---

## Cobertura de requisitos

| Requisitos | Tareas |
|------------|--------|
| FR-101, FR-102, FR-103, FR-103a, FR-104 a FR-107 | T009, T023 a T035 |
| FR-108 a FR-110, FR-115 | T037, T040, T041, T045 a T048, T050 |
| FR-111 a FR-113 | T009, T038, T039, T042 a T044, T049 |
| FR-114, FR-119 | T024, T025, T029, T035, T040 |
| FR-116 a FR-118 | T090 a T095 |
| FR-120, FR-121, FR-125 | T051, T053, T058, T060, T062 |
| FR-122, FR-126 | T010, T011, T069, T070, T075, T076, T080 |
| FR-123, FR-124 | T068, T073, T074, T079 |
| FR-127, FR-128, FR-136 | T053, T057, T061, T065 |
| FR-129 a FR-135 | T052, T054 a T057, T059, T062, T063, T066 |
| FR-137 | T054, T071 |
| FR-140 a FR-146 | T082 a T088 |
| FR-150 a FR-153 | T018 a T021, T097 a T099 |
| FR-160 a FR-167 | T101 a T111 |
| SC-101 a SC-104 | T024, T038, T039, T091, T116, T120 |
| SC-105 a SC-107 | T069, T070, T080 |
| SC-108 a SC-111 | T053 a T057, T083, T116, T120 |
| SC-112 a SC-114 | T097 a T100, T110 a T112 |

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sin dependencias.
- **Foundational (Phase 2)**: depende de Setup; bloquea todas las historias. T009 depende de T008; T011 de T010; T012 de T009 y T011; T019 de T018 y T014; T021 de T020; T022 de T019.
- **US1 (Phase 3)**: depende de Foundational (T009, T013). Dentro de la historia, T028 depende de T027.
- **US2 (Phase 4)**: depende de US1 (agregado, servicio y detalle sin ticket).
- **US3 (Phase 5)**: depende de Foundational (T011, T014 a T017, T021, T022). Independiente de US1 y US2.
- **US4 (Phase 6)**: depende de US3 (política, servicio semanal y libro).
- **US5 (Phase 7)**: depende de US3 (cifras y renderizadores semanales); las reglas (T082, T085) pueden empezar tras Foundational.
- **US6 (Phase 8)**: depende de US1; el caso convertido de A16 necesita US2.
- **US7 (Phase 9)**: depende de T018 a T022; la cifra oficial visible, de US3.
- **US8 (Phase 10)**: depende de US1 a US7.
- **Polish (Phase 11)**: depende de las historias que se entreguen. T120 necesita US1, US3 y el sandbox de T116.

### Archivos compartidos (no paralelizar entre tareas que los tocan)

| Archivo | Tareas |
|---------|--------|
| `{INC}/api/controller/TicketlessIncidentController.java` | T031, T046 |
| `{INCT}/api/IncidentSecurityTest.java` | T025, T040 |
| `{FINC}/data-access/incidents-api.ts` | T032, T047, T095 |
| `{FINC}/presentation/tickets-page/tickets-page.ts` | T034, T048 |
| `{UPT}/api/controller/UptimeWeeklyController.java` | T019, T077 |
| `{UPT}/api/request/RegisterMeasurementRequest.java` | T061, T086 |
| `{UPT}/infrastructure/report/UptimePdfRenderer.java`, `UptimeExcelRenderer.java` | T063, T087 |
| `{FUPT}/data-access/uptime-api.ts` | T022, T064, T078, T088 |
| `{FUPT}/application/dashboard-facade.ts` | T066, T099 |
| `{FUPT}/presentation/measurement-form/measurement-form.ts` | T065, T088 |
| contrato OpenAPI y tipos generados (`npm run api:types`) | T022, T032, T047, T064, T078, T088, T095 |

### Within Each User Story

- Pruebas primero y en rojo; después dominio, persistencia, servicios, endpoints, contrato y frontend; cierre con revisión y evidencia.

### Parallel Opportunities

- Setup: T003 a T007.
- Foundational: T010 con T008; T013, T014 y T017 entre sí; T020 con T018.
- Tras Foundational, el bloque de Incidencias (US1 → US2 → US6) y el de Uptime (US3 → US4, US5, US7) avanzan en paralelo: no comparten código fuente, pero sí el contrato OpenAPI y los tipos generados. Las tareas de contrato (T032, T047, T064, T078, T088, T095) se ejecutan de una en una; si los bloques van en ramas separadas, el contrato y los tipos se regeneran al integrarlas en lugar de fusionarlos a mano.
- Dentro de cada historia, las pruebas marcadas [P] y los modelos marcados [P].
- US8: T102 a T108 en paralelo.
- Polish: T112 y T113.
- Las ramas de Incidencias y Uptime regeneran el contrato al integrarse (ver la nota de archivos compartidos).

---

## Parallel Example: User Story 1

```text
Task: "T023 [US1] TicketlessIncidentTest en {INCT}/domain/model/TicketlessIncidentTest.java"
Task: "T024 [US1] TicketlessIncidentApiTest en {INCT}/api/TicketlessIncidentApiTest.java"
Task: "T025 [US1] IncidentSecurityTest ampliado"
Task: "T026 [US1] pruebas de ticket-create-dialog y ticket-create-facade"

Task: "T027 [US1] agregado TicketlessIncident en {INC}/domain/model/ticketless/"
# T028 (persistencia) va después de T027
```

## Parallel Example: User Story 3

```text
Task: "T051 [US3] WeeklyOfficialPolicyTest"
Task: "T052 [US3] WeeklyOfficialCalculatorTest"
Task: "T053 [US3] WeeklyReportCaptureApiTest"
Task: "T054 [US3] WeeklyOfficialSummaryApiTest"
Task: "T055 [US3] WeeklyOfficialReportTest"

Task: "T058 [US3] WeeklyOfficialPolicy"
Task: "T059 [US3] WeeklyOfficialCalculator"
```

---

## Implementation Strategy

### MVP First (User Story 1)

1. Phase 1 y Phase 2.
2. Phase 3 (US1): registrar incidencias sin ticket sin consumir números.
3. **Detenerse y validar** US1 con A1 a A8, A13 y A17.

### Incremental Delivery

1. Setup + Foundational.
2. US1 → US2 → US6: entrega de Incidencias completa.
3. US3 → US4 → US5: entrega de Uptime semanal oficial. Las lecturas semanales validadas son oficiales al publicar; el reconocimiento en producción solo deja constancia en el libro (corrección del 2026-12-05).
4. US7 y US8: selector y controles.
5. Polish.

Cada entrega puede publicarse por separado con autorización del responsable: V023 sirve al bloque de Incidencias y V024 al de Uptime, y ambas son aditivas.

---

## Notes

- [P] = archivos distintos y sin dependencias pendientes.
- Cada tarea cita su archivo; si una tarea descubre un archivo con otro nombre, se usa el real y se anota en la evidencia de la historia.
- Si una tarea parece exigir un cambio de regla de negocio, se detiene y se consulta (Principio II).
- Commits, PR y publicación solo con autorización explícita.
