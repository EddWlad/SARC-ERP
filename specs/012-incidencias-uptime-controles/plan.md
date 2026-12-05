# Implementation Plan: Incidencias con ticket opcional, Uptime semanal oficial y controles responsivos

**Branch**: `012-incidencias-uptime-controles` (rama de trabajo por crear; hoy se trabaja en `main`) | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md)

**Input**: especificación de `specs/012-incidencias-uptime-controles/spec.md`, con las cinco aclaraciones del 2026-11-30 (Q1 B, Q2 A, Q3 B, Q4 A, Q5 C) como requisitos.

**Alcance de esta etapa**: solo planificación y documentación. No se implementa código, no se ejecutan migraciones, no se genera `tasks.md` y no se opera en producción.

## Summary

Cuatro bloques sobre el monolito modular existente, sin módulos nuevos:

1. **Incidencias con ticket opcional** (US1, US2, US6): el diálogo de 010 pasa a «Registrar incidencia» con una elección explícita y sin opción marcada. «Sin ticket» guarda un agregado propio, `TicketlessIncident` (tabla `inc_ticketless_incident`), ya cerrado como «Resuelta» o «Sin acción requerida», sin tocar la numeración. Desde ese registro se abre un ticket una sola vez, reutilizando `TicketCreationService`, con T0 = hora del aviso y la «Gestión previa sin ticket» en la cronología. La pestaña «Registro» une ambos casos con una consulta `UNION ALL` paginada. El reporte de gestión suma un bloque de conteo calculado con el mismo corte en tablero, PDF y Excel.
2. **Informe semanal oficial** (US3, US4): una política pura de dominio, `WeeklyOfficialPolicy`, deriva en cada consulta qué lecturas (Excel semanal o captura de 7 días con semana de referencia) son oficiales, cuáles están en revisión y cuáles no aplican. **No reescribe mediciones**: el reconocimiento del histórico solo deja un libro auditado, con simulación previa, ejecución idempotente reanudable, huella antes y después, y reversión sin tocar datos. Los duplicados se resuelven con decisiones guardadas con la instantánea de candidatas; el lote por vía nunca elige entre dos lecturas de la misma vía.
3. **Cero por ciento** (US5): 0 % de semana completa ya es coherente; se agregan «estados no informados» (`states_reported`) para el 0 % informado solo como porcentaje, dos observaciones con campo y valor esperado, y la distinción «0,00 %» / «Sin medición» en vista, gráfica y exportaciones.
4. **Controles** (US7, US8): componente compartido `sarc-week-select` para el tablero y la captura, chips de período anunciados, y una verificación de las 63 pantallas del inventario con los patrones vigentes de `DESIGN.md`, en cinco anchos, dos temas y teclado.

Las decisiones están en [research.md](research.md) (R1 a R17); el modelo en [data-model.md](data-model.md); los contratos en [contracts/](contracts/); la validación en [quickstart.md](quickstart.md).

## Verificación previa

| Comprobación | Resultado |
|--------------|-----------|
| Aclaraciones resueltas | 5/5 integradas en la spec (sesión 2026-11-30) |
| Checklist de calidad de la spec | 16/16; la nota desactualizada se corrige en esta etapa |
| Contradicciones funcionales con efectos distintos para el usuario | Ninguna encontrada (ver «Revisión de contradicciones») |
| Migración más reciente | V023 (Feature 014, Enerlink); esta feature usa V024 y V025 |
| ADR más reciente | 0015 (`sarc-bakend/docs/adr/`); se proponen 0016 y 0017 |
| Hooks de Spec Kit | No existe `.specify/extensions.yml`; sin hooks |

## Technical Context

**Language/Version**: Java 25 (backend), TypeScript con Angular 22 (frontend)

**Primary Dependencies**: Spring Boot 4.1.1, Spring Data JPA/Hibernate, Spring Security (`@PreAuthorize`), Flyway, OpenPDF (`CorporatePdf`), Apache POI (`CorporateWorkbook`), Cloudinary (`FileStorage`); Angular Material 3, Signals y Signal Forms, `@lucide/angular`, Chart.js por `sarc-chart-view`

**Storage**: PostgreSQL 18; Cloudinary para evidencias (carpeta propia en pruebas)

**Testing**: JUnit 5 + Testcontainers (PostgreSQL 18), ArchUnit, `OpenApiContractTest`; Vitest/Karma del proyecto Angular (`npm test`), axe-core en el sandbox de navegador

**Target Platform**: servidor Linux en contenedor (producción vigente) y navegadores de escritorio y móvil

**Project Type**: aplicación web (backend Spring + frontend Angular)

**Performance Goals**: Registro unificado p95 < 1 s con 5.000 tickets + 5.000 sin ticket; `GET /uptime/summary` p95 < 1,5 s con 52 semanas y 300 conectores; apertura de ticket p95 < 0,5 s; simulación del histórico < 30 s con 20.000 lecturas. Medición: tras una llamada de calentamiento, p95 de 20 repeticiones; para la simulación, la peor de 3 ejecuciones

**Constraints**: migraciones aditivas e inmutables; ninguna escritura sobre `upt_measurement*` en el reconocimiento; informes archivados intactos; numeración solo se consume al abrir un ticket; permisos en cada servicio; WCAG 2.2 AA; sin desplazamiento horizontal a 360 px; presupuesto de bundle inicial 500 kB

**Scale/Scope**: 8 historias, 57 FR (FR-101 a FR-167, con FR-103a), 14 SC; 2 módulos backend (`incident`, `uptime`), 2 features frontend con cambio funcional y 63 pantallas en la verificación de controles

Sin `NEEDS CLARIFICATION`.

## Constitution Check

*GATE: antes de la Fase 0 y otra vez después del diseño.*

| Regla | Antes del diseño | Después del diseño | Evidencia |
|-------|------------------|--------------------|-----------|
| I. Especificación antes del cambio | Cumple: spec 012 con escenarios y SC | Cumple | `spec.md` |
| II. Reglas de negocio explícitas | Cumple: cada regla del plan cita su FR | Cumple: las tres reglas nuevas que surgieron del diseño (habilitación del reconocimiento, «mismo porcentaje» a dos decimales, conteo con filtro de prioridad) se agregaron a la spec como [Propuesta] en FR-126, FR-124 y FR-116. Los `CHECK` de V024/V025 solo repiten reglas de la spec | `data-model.md` §1.1, §2.1, §2.2 |
| III. Migraciones inmutables | Cumple | Cumple: V024 y V025 nuevas y aditivas; `ck_inc_event_type` se recrea en V024 sin tocar V021 | `data-model.md` |
| D06 continuidad del conector | No aplica cambios | Cumple: los pares conector-semana usan el UUID de la posición | R8 |
| D07 reemplazo | No aplica cambios | Cumple: el alcance usa la regla vigente de 005 | — |
| D09 hojas del Excel | Excepción vigente del informe semanal | Cumple: la importación no cambia; solo se reconoce lo ya importado | R8 |
| D12 nombres actuales | Aplica a reportes nuevos | Cumple: etiquetas actuales en Registro y reportes; archivados intactos | `contracts/reports.md` |
| D13 mes corriente | Debe conservarse | Cumple: FR-167; los filtros de Consumo no cambian de comportamiento | `contracts/ui-controls.md` §11 |
| Flujo §2: SQL no crea políticas | — | Cumple | — |
| Jerarquía documental: control de cambios del PRD | Requiere CC-PRD-012 | Registrado en esta etapa | `documents/control-cambios-prd.md` |

Resultado: **sin violaciones**. No hace falta «Complexity Tracking».

## Project Structure

### Documentation (this feature)

```text
specs/012-incidencias-uptime-controles/
├── spec.md
├── plan.md                         # este archivo
├── research.md                     # R1–R17
├── data-model.md                   # V024, V025, políticas y proyecciones
├── quickstart.md                   # validación de punta a punta
├── contracts/
│   ├── incidents-registry-api.md   # sin ticket, apertura de ticket, Registro
│   ├── uptime-weekly-official-api.md  # semanas, captura semanal, revisión, reconocimiento
│   ├── reports.md                  # gestión de Incidencias y reporte de Uptime
│   └── ui-controls.md              # selector de semanas, pantallas nuevas, inventario FR-160, matriz
├── checklists/requirements.md
└── tasks.md                        # lo crea /speckit-tasks (no esta etapa)
```

### Source Code (repository root)

Rutas relativas a `sarc-bakend/src/main/java/com/tidsec/sarc_bakend/modules/` y `sarc-frontend/src/app/`. «Nuevo» crea el archivo; el resto se modifica.

```text
sarc-bakend/src/main/resources/db/migration/
├── V024__incidencias_sin_ticket.sql            # nuevo (antes V023)
└── V025__uptime_informe_semanal_oficial.sql    # nuevo (antes V024)

modules/incident/
├── domain/model/ticketless/                    # nuevo: TicketlessIncident, TicketlessOutcome, TicketlessStatus,
│                                               #        TicketlessEvent, TicketlessEvidence
├── domain/repository/TicketlessIncidentRepository.java      # nuevo (puerto)
├── domain/repository/IncidentRegistryRepository.java        # nuevo (puerto de lectura)
├── domain/model/ticket/EventType.java                       # + PRIOR_HANDLING
├── application/command/RegisterTicketlessCommand.java, CorrectTicketlessCommand.java,
│                       OpenTicketFromTicketlessCommand.java  # nuevos
├── application/service/TicketlessIncidentService.java       # nuevo: registrar, corregir, anular, evidencia
├── application/service/TicketlessConversionService.java     # nuevo: abrir ticket (R4)
├── application/service/TicketCreationService.java           # extraer el núcleo reutilizable (número, referencias,
│                                                            #  apertura) para que lo use la conversión
├── application/service/IncidentRegistryQuery.java           # nuevo
├── application/service/IncidentManagementQuery.java         # + bloque TicketlessCounts con cutOff
├── application/service/EvidenceService.java                 # validar y almacenar evidencias sin ticket
├── infrastructure/persistence/TicketlessIncident*Entity/Repository/Adapter   # nuevos (JPA)
├── infrastructure/persistence/IncidentRegistryRepositoryAdapter.java          # nuevo (JDBC UNION ALL, patrón de
│                                                                               #  TicketListRepositoryAdapter)
├── infrastructure/report/ManagementReportPdfRenderer.java   # bloque «Incidencias sin ticket» y nota
├── infrastructure/report/ManagementReportExcelRenderer.java # filas en «Resumen» y hoja «Sin ticket»
├── api/controller/TicketlessIncidentController.java         # nuevo: /ticketless/**
├── api/controller/IncidentRegistryController.java           # nuevo: /registry
├── api/request|response/…                                   # nuevos según contracts/incidents-registry-api.md
└── api/response/IncidentSummaryResponse.java                # + ticketless

modules/uptime/
├── domain/policy/WeeklyOfficialPolicy.java       # nuevo (R8, data-model §2.5)
├── domain/policy/WeeklyOfficialCalculator.java   # nuevo (R11)
├── domain/policy/MeasurementRules.java           # states_reported y dos observaciones (R14)
├── domain/policy/UptimeCalculator.java           # reportMean admite capturas con semana (reutilizado)
├── domain/model/measurement/MeasurementFact.java # + referenceWeek, statesReported, observations, version
├── domain/model/weekly/                          # nuevo: WeeklyPair, WeeklyReviewDecision, RecognitionRun,
│                                                 #        RecognitionEntry, TrendPoint, WeekOption
├── application/service/WeeklyOfficialService.java      # nuevo: vista semanal para summary y reportes
├── application/service/WeeklyReviewService.java        # nuevo: casos y decisiones (individual y lote)
├── application/service/WeeklyRecognitionService.java   # nuevo: preview, run, retry, revoke (patrón de
│                                                       #  UptimeTemporalTransitionService)
├── application/service/UptimeWeeksQuery.java           # nuevo: GET /weeks
├── application/service/MeasurementService.java         # captureMode WEEKLY_REPORT, statesReported, libro
├── application/service/MeasurementValidationService.java # escribe entrada del libro al validar/excluir/restaurar
├── application/service/UptimeImportService.java        # entrada del libro al confirmar importación
├── application/service/UptimeQueryService.java         # integra weeklyOfficial en view(); apertura FR-134
├── application/service/UptimeReportService.java        # mismo UptimeView y cutOff para PDF/Excel
├── application/result/UptimeView.java                  # + weeklyOfficial
├── infrastructure/persistence/Weekly*Entity/Repository/Adapter   # nuevos
├── infrastructure/bootstrap/InterruptedUptimeImportRecovery.java # + recuperar ejecuciones RUNNING del reconocimiento
├── infrastructure/report/UptimeLabels.java             # rótulos nuevos (R13)
├── infrastructure/report/UptimePdfRenderer.java        # sección «Informe semanal oficial», «Sin medición»
├── infrastructure/report/UptimeExcelRenderer.java      # hoja «Informe semanal oficial», textos
├── api/controller/UptimeWeeklyController.java          # nuevo: /weeks, /weekly-cases/**, /weekly-official/**
└── api/request/RegisterMeasurementRequest.java         # captureMode, statesReported, periodos opcionales

shared/ (backend)                                       # sin cambios previstos

sarc-frontend/src/app/
├── shared/ui/week-select/                              # nuevo: sarc-week-select (+ spec)
├── features/incidents/
│   ├── incidents.routes.ts                             # ruta «registro», redirección desde «tickets»,
│   │                                                   #  «registro/sin-ticket/:id»
│   ├── data-access/incidents-api.ts                    # endpoints nuevos (tipos generados)
│   ├── application/registry-facade.ts                  # nuevo (sustituye el uso de tickets-facade en la lista)
│   ├── application/ticket-create-facade.ts             # envía a /tickets o /ticketless
│   ├── application/ticketless-detail-facade.ts         # nuevo
│   ├── application/dashboard-facade.ts                 # bloque sin ticket
│   ├── domain/incident-labels.ts, incident-permissions.ts   # estados y permisos nuevos
│   └── presentation/
│       ├── incidents-page/                             # pestaña «Registro»
│       ├── tickets-page/                               # pasa a lista del Registro (filtro Todas/Con/Sin ticket)
│       ├── ticket-create-dialog/                       # «Registrar incidencia», elección y campos sin ticket
│       ├── ticketless-detail-page/                     # nuevo
│       ├── open-ticket-dialog/                         # nuevo
│       ├── correction-dialog/, annul-dialog/, evidence-panel/   # reutilizados para sin ticket
│       └── dashboard-page/                             # bloque «Incidencias sin ticket»
├── features/uptime/
│   ├── data-access/uptime-api.ts                       # weeks, weekly-cases, recognition, captureMode
│   ├── application/dashboard-facade.ts, capture-facade.ts, review-facade.ts
│   ├── domain/uptime-labels.ts                         # rótulos nuevos (misma fuente que UptimeLabels)
│   └── presentation/
│       ├── uptime-filter-bar/                          # sarc-week-select, chips anunciados
│       ├── dashboard-page/, dashboard-results/         # bloque oficial, dos gráficas, procedencia
│       ├── capture-page/, measurement-form/            # tipo semanal, estados no informados, errores por campo
│       ├── correction-form/                            # errores por campo
│       └── review-page/                                # sección «Casos semanales» y diálogo de lote
└── features/{auth,users,inventory,consumption,intermittency,reports}/presentation/**
                                                        # solo correcciones que salgan de la matriz de controles
```

**Structure Decision**: aplicación web existente. Todo el backend vive en los módulos `incident` y `uptime` (capas `api`, `application`, `domain`, `infrastructure`; dominio sin Spring, verificado por ArchUnit). El frontend sigue `features/<módulo>/{data-access,application,domain,presentation}` y `shared/ui`.

## Arquitectura y reutilización

| Necesidad | Lógica existente reutilizada | Cambio |
|-----------|------------------------------|--------|
| Elemento afectado, clases y tipos | `AffectedElement`, `ElementClass`, `IncidentType.allowedFor`, `ReportOrigin`, `ElementLabelComposer`, `element-picker`, `site-element-fields`, `asset-search` | ninguno |
| Aviso de ticket abierto | `DuplicateKey.of`, `findOpenByDuplicateKey`, aviso del diálogo de 010 | se llama también desde «Sin ticket» |
| Numeración | `nextNumber()` con `UPDATE … RETURNING` y comprobación de ambiente | se llama solo desde la apertura |
| Creación de ticket | `TicketCreationService` (T0, versión de referencia, prioridad propuesta, `Ticket.open`, evento, auditoría) | extracción de un núcleo común para la conversión |
| Evidencias | validador de `EvidenceService`, `FileStorage`, hash SHA-256 | tabla propia y copia de metadatos en la apertura |
| Listado paginado | `TicketListQuery`, `TicketListRepositoryAdapter` (JDBC, `count` + ids) | consulta `UNION ALL` nueva |
| Reporte de gestión | `IncidentManagementQuery` con `cutOff` y `REPEATABLE READ`, renderizadores, `ReportArchive` | bloque nuevo |
| Lecturas semanales | `MeasurementFact`, `UptimeCalculator.referenceKpis`/`reportMean`, `UptimeFormula`, `referenceView` | política nueva sobre los mismos hechos |
| Trabajo idempotente | `upt_temporal_transition_work`, `UptimeTemporalTransitionService`, `InterruptedUptimeImportRecovery` | mismo patrón para el reconocimiento |
| Asignar semana | `POST /measurements/{id}/temporal-classification` y `upt_measurement_temporal_change` | nueva versión de política |
| Reglas de medición | `MeasurementRules.assess` y observaciones vigentes | dos observaciones, `statesReported` |
| Gráficas | `sarc-chart-view` (`null` como hueco, puntos visibles) | dos instancias, rótulos en tooltip/tabla |
| Filtros y campos | `period-filter`, `_list-page.scss`, `_badges.scss`, `dialog-sizes.ts`, `handset.ts`, `unsaved-changes.ts`, `.form-alert` | componente `week-select` |
| Seguridad y auditoría | `@PreAuthorize` con los conjuntos de roles de 010 y 005, `AuditTrail` | acciones nuevas |

## Bloques de trabajo y trazabilidad

| Bloque | Contenido | FR | Historias | SC | Contrato |
|--------|-----------|----|-----------|----|----------|
| W1. Esquema de incidencias | V024: tablas sin ticket, `source_ticketless_id`, `PRIOR_HANDLING` | FR-103a, FR-104–FR-106, FR-113 | US1, US2 | SC-102 | data-model §1 |
| W2. Registro sin ticket | agregado, servicio, API, diálogo con elección explícita | FR-101–FR-107, FR-114, FR-119 | US1 | SC-101, SC-102 | incidents-registry-api §1–2, ui-controls §6 |
| W3. Registro unificado | consulta, API, lista con filtro, detalle sin ticket | FR-108–FR-110, FR-115 | US2 | SC-103 | §4–5, ui-controls §5 |
| W4. Abrir ticket | conversión transaccional, idempotencia, concurrencia, cronología | FR-111–FR-113 | US2 | SC-102, SC-103 | §3, ui-controls §7 |
| W5. Conteo y reportes de Incidencias | `TicketlessCounts`, tablero, PDF, Excel | FR-116–FR-118 | US6 | SC-104 | reports §1 |
| W6. Esquema de Uptime | V025: `states_reported`, decisiones, ejecuciones, libro | FR-121, FR-124, FR-126, FR-145 | US3–US5 | SC-105–SC-107 | data-model §2 |
| W7. Política y cifras oficiales | `WeeklyOfficialPolicy`, calculadora, vista, apertura, tendencia | FR-120, FR-125, FR-129–FR-135 | US3 | SC-106, SC-108, SC-110 | uptime-weekly §3, §6 |
| W8. Captura semanal | `captureMode`, semana del selector, horario opcional, 24 h intacta | FR-127, FR-128, FR-136 | US3 | SC-111 | §2 |
| W9. Revisión semanal | casos, decisiones individuales y en lote, instantánea | FR-123–FR-125, FR-137 | US4 | SC-106 | §4, ui-controls §8 |
| W10. Reconocimiento del histórico | preview, run idempotente, retry, revoke, huellas, libro | FR-121, FR-122, FR-126 | US4 | SC-105, SC-107 | §5 |
| W11. Cero por ciento | reglas, estados no informados, «Semana completa fuera de línea», rótulos | FR-140–FR-146 | US5 | SC-109 | §2, §6, ui-controls §4 |
| W12. Reportes de Uptime | secciones y hoja «Informe semanal oficial», coherencia | FR-129, FR-130, FR-135, FR-141 | US3, US5 | SC-108, SC-109 | reports §2 |
| W13. Selector de semanas | `sarc-week-select`, `GET /weeks`, filtro y captura | FR-150–FR-153 | US7 | SC-112 | uptime-weekly §1, ui-controls §1–2 |
| W14. Controles en todos los módulos | inventario, matriz, correcciones | FR-160–FR-167 | US8 | SC-113, SC-114 | ui-controls §9–11 |

Orden sugerido para tareas: W1 → W2 → W3 → W4 → W5 (incidencias, entregable por sí solo); W6 → W11 → W7 → W8 → W13 → W9 → W10 → W12 (uptime); W14 al final, cuando las pantallas nuevas existan. W13 puede adelantarse en paralelo a W7 porque solo depende de `GET /weeks`.

## Comprobaciones

| Tipo | Qué se comprueba | Dónde |
|------|------------------|-------|
| Integridad | `CHECK` por resultado y estado; `UNIQUE (client_request_id)`; `UNIQUE (source_ticketless_id)`; una decisión vigente por par; `UNIQUE` del libro; invariantes `total = resolved + noAction` y `Σ byType = total`; prueba que compara `CHECK` y reglas de dominio | pruebas de persistencia y dominio |
| Concurrencia | dos aperturas simultáneas (una 201, otra 409, numeración +1); corrección con versión vieja (409); decisión semanal con candidatas cambiadas (409); dos `POST /recognition` con la misma clave (una ejecución) | pruebas de integración con barrera de hilos |
| Permisos | matriz de seis conjuntos de roles × endpoints nuevos; anuladas ocultas a lectores; casos semanales ocultos a lectores con conteo visible | `IncidentSecurityTest`, `UptimeSecurityTest` |
| Rendimiento | límites de «Technical Context» | `Feature012PerformanceBench` (Testcontainers) |
| Regresión | resultados de negocio de todos los módulos; suite de 010 sin cambiar esperados; semana exacta y provisionales de 005/006 iguales | `Feature012RegressionBaseline` |
| Preservación | huella de mediciones antes y después del reconocimiento; huella de informes archivados | quickstart §B2 |
| Coherencia | tablero = PDF = Excel para Incidencias y Uptime | Uptime: `Feature012UptimeCoherenceTest`; Incidencias: `ManagementReportApiTest` ampliado |
| Uso con personas | SC-101 (< 90 s) y SC-108 (< 10 s) cronometrados con una persona en el sandbox | evidencia en `evidencias/sesion-cronometrada.md` |
| Visual | matriz de `ui-controls.md` §11, axe-core, `impeccable` en auditoría, capturas en `evidencias/controles/` | sandbox de navegador |
| Contrato | `OpenApiContractTest` actualizado y `npm run api:types` sin diferencias | CI |

## Migraciones, ensayo y reversión

- **V024** (aditiva, antes V023): tablas `inc_ticketless_*`, columna `inc_ticket.source_ticketless_id` con `UNIQUE`, `ck_inc_event_type` recreada con `PRIOR_HANDLING`. Reversión: volver a la imagen anterior; las tablas nuevas quedan sin uso y la columna nula no afecta a 010. Si ya existen tickets convertidos, conservan su número y su cronología; el evento `PRIOR_HANDLING` lo muestra la versión nueva y la anterior lo ignora (la interfaz de 010 debe tolerar un tipo de evento desconocido; se verifica en el ensayo).
- **V025** (aditiva, antes V024): `states_reported` con valor por defecto `TRUE`, tablas de revisión, ejecuciones y libro. Reversión: volver a la imagen anterior; una lectura con `states_reported = FALSE` registrada en la versión nueva se ve en la anterior con estados vacíos y `DURATION_INVALID` solo si se vuelve a evaluar (no se reevalúa al leer).
- **Ensayo**: V024, V025 y la simulación del reconocimiento sobre una copia restaurada en un PostgreSQL 18 desechable, nunca sobre la base de `compose` (quickstart §B2).
- **Reconocimiento en producción**: lo ejecuta un Administrador después de publicar; hasta entonces la vista es la de 006 (FR-126).

## Riesgos

| Riesgo | Efecto | Mitigación |
|--------|--------|------------|
| Extraer el núcleo de `TicketCreationService` cambia el comportamiento de 010 | regresión en tickets | refactor con pruebas de 010 verdes antes y después (`safe-refactor`) |
| La política se evalúa en cada consulta con muchas lecturas | tablero lento | consulta acotada al rango, índices por `reference_week` y conector, medición en el bench |
| Margen de 7 días deja fuera capturas válidas | semanas faltantes en la tendencia | `marginSensitivity` en la simulación y revisión humana antes de publicar (quickstart §B3) |
| Muchos duplicados históricos | revisión larga | lote por vía con mismo porcentaje; conteos por motivo |
| Rótulos distintos entre backend y frontend | incoherencia de FR-135 | fuente única y prueba que compara `UptimeLabels` con `uptime-labels.ts` |
| Inventario de 63 pantallas | esfuerzo visual alto | corregir solo lo que falle la matriz; reutilizar patrones existentes |
| Copia de evidencias por referencia | borrar una evidencia del registro afectaría al ticket | ninguna operación borra evidencias (solo anexión, 010 FR-037) |

## Revisión de contradicciones

Se revisaron los cruces entre FR-108 y los filtros de solo tickets, FR-116/FR-117 y la conversión posterior al corte, FR-120.5 y FR-124 (lote), FR-129 y FR-122 (archivados), FR-131 y FR-132, FR-151 (semanas con datos) y la captura de semanas sin lecturas, y FR-111 (T0 propuesto) con 010 FR-018. Todos tienen una lectura única compatible con la spec; las interpretaciones de diseño quedaron en la spec y el responsable las confirmó el 2026-11-30. **No hay una decisión funcional bloqueante antes de `/speckit-tasks`.**

## Decisiones confirmadas en la revisión del plan

El 2026-11-30 el responsable del producto confirmó, tal como estaban redactadas, todas las decisiones que la spec marcaba [Propuesta]; ahora figuran como [Confirmado]. El margen de 7 días se contrasta igualmente con la simulación del histórico antes de publicar (quickstart §B3):

FR-104 (hora de la solución propuesta con la hora actual), FR-105 (sin justificación de retroactividad), FR-110 (orden inicial por hora del aviso), FR-113 (sin apertura desde anulada o convertida), FR-116 (reparto por tipo y conteo con filtro de prioridad), FR-118 (detalle en Excel y nota en PDF), FR-120.6 (margen de 7 días, medido en la simulación), FR-124 (igualdad a dos decimales e invalidación por cambio de candidatas), FR-126 (resumen y habilitación tras el reconocimiento), FR-134 (apertura del tablero) y FR-142 (acción «Semana completa fuera de línea»).

Tras el análisis de consistencia del mismo día, el responsable confirmó también FR-151: la Captura lista las 12 últimas semanas cerradas y ofrece «Otra semana…» para cualquier semana cerrada anterior. El análisis concilió además FR-124 con el caso límite de corrección: las candidatas se comparan por su revisión validada vigente. Fijó también el procedimiento del reconocimiento ante uso concurrente: se ejecuta fuera del horario de captura y, ante `CHECKSUM_CHANGED`, se revoca y se vuelve a aplicar (research R9).

## ADR propuestos (se escriben en la etapa de implementación)

- **0016** — La incidencia sin ticket es un agregado propio y abre ticket una sola vez (R1, R4).
- **0017** — El informe semanal oficial se deriva con una política pura y un libro auditado, sin reescribir mediciones (R8, R9).

## Skills por etapa

Ver [research.md](research.md), «Skills por etapa».
