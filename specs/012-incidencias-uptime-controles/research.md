# Research: Incidencias con ticket opcional, Uptime semanal oficial y controles responsivos

**Feature**: `012-incidencias-uptime-controles` | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md)

Cada apartado sigue el formato **Decisión**, **Motivo** y **Alternativas descartadas**. Ninguna decisión crea reglas de negocio nuevas: aplican requisitos de la spec, citados entre corchetes, y las cinco aclaraciones del 2026-11-30. El contexto técnico no tiene incógnitas abiertas.

Base revisada en el repositorio:

- Backend `modules/incident`: `TicketCreationService`, `TicketListRepositoryAdapter`, `IncidentManagementQuery`, `IncidentReportQuery`, `EvidenceService`, tablas `inc_*` de V021 y V022.
- Backend `modules/uptime`: `UptimeQueryService` (incluido `referenceView`), `UptimeCalculator` (`referenceKpis`, `reportMean`), `MeasurementRules`, `UptimeTemporalTransitionService`, tablas `upt_*` de V013, V014 y V016.
- Frontend: `features/incidents` (`tickets-page`, `ticket-create-dialog`, `dashboard-page`), `features/uptime` (`uptime-filter-bar`, `capture-page`, `dashboard-page`, `review-page`), `shared/ui` (`period`, `chart`, `_list-page.scss`, `handset.ts`) y `DESIGN.md`.

---

## Bloque A. Incidencias con ticket opcional

### R1. La incidencia sin ticket es un registro propio, no un ticket sin número

- **Decisión**: tabla nueva `inc_ticketless_incident` dentro del módulo `incident`, con su propio agregado `TicketlessIncident`. Reutiliza los tipos de dominio de 010: `AffectedElement`, `ElementClass`, `IncidentType` (con `allowedFor`), `ReportOrigin`, `DuplicateKey` y `ElementLabelComposer`. No toca `inc_ticket.ticket_number` (sigue `NOT NULL`) [FR-106, FR-115].
- **Motivo**:
  - `inc_ticket` exige número, episodio, hitos T0–T4, prioridad y responsable. Hacer el número opcional obligaría a excluir los sin ticket en cada consulta de 010 (Control, tablero, KPI, estado al final del período) y abriría la puerta a mezclarlos por error [FR-117].
  - Las restricciones `CHECK` por clase de V021 se replican tal cual, así una incidencia sin ticket admite exactamente las mismas clases y tipos [FR-103a].
- **Alternativas descartadas**:
  - `ticket_number` nulo con un estado `TICKETLESS`: invade 30 consultas de 010 y rompe `uq_inc_ticket_number` como garantía de secuencia.
  - Tabla padre «incidencia» para ambos casos: refactor grande de 010 ya publicado, sin beneficio funcional.

### R2. Resultado y estado de la incidencia sin ticket

- **Decisión**: dos columnas independientes:
  - `outcome`: `RESOLVED` («Resuelta») o `NO_ACTION_REQUIRED` («Sin acción requerida») [Q1, FR-104];
  - `status`: `RECORDED`, `ANNULLED` o `CONVERTED`.

  `CHECK` por resultado: `RESOLVED` exige `action_taken`, `resolution_confirmation` y `resolved_at`; `NO_ACTION_REQUIRED` exige `no_action_reason` y prohíbe los tres anteriores. `resolved_at ≥ reported_at`; ambos no futuros (validado en el servicio con `Clock`) [FR-105].
- **Motivo**: el estado visible combina ambos («Sin ticket · Resuelta», «Anulada»). Separarlos evita cuatro estados cruzados y deja el resultado intacto al anular o convertir [FR-109, FR-112].
- **Alternativas descartadas**: un solo campo con cinco valores; pierde el resultado original de una incidencia anulada o convertida.

### R3. Formulario único con elección explícita

- **Decisión**: el diálogo actual `ticket-create-dialog` pasa a llamarse «Registrar incidencia» y gana un grupo de opciones obligatorio («Abrir ticket» / «Sin ticket») sin valor inicial. El botón «Guardar» queda deshabilitado hasta elegir. Al elegir «Sin ticket» aparecen el resultado y sus campos condicionales; los campos de ticket (prioridad, motivo de prioridad, T0 retroactivo) se ocultan. El `ticket-create-facade` envía a `POST /tickets` o a `POST /ticketless` según la elección [Q5, FR-102, FR-104].
- **Motivo**: reutiliza el selector de elemento (`element-picker`, `site-element-fields`, `asset-search`), el aviso de ticket abierto y la evidencia inicial, ya probados en 010. Un solo diálogo cumple «una sola acción de entrada» [FR-101].
- **Alternativas descartadas**: dos diálogos separados (duplica el selector de elemento); preseleccionar una opción (descartado por Q5).

### R4. Apertura posterior del ticket: misma transacción, una sola vez

- **Decisión**: `POST /ticketless/{id}/open-ticket` con `clientRequestId` (UUID del cliente) y la `version` leída. En una transacción:
  1. Si ya existe un ticket con ese `clientRequestId`, devuelve ese ticket (reintento idempotente).
  2. Bloquea la fila de la incidencia (`SELECT … FOR UPDATE`) y comprueba `status = RECORDED` y la `version`.
  3. Comprueba el ambiente y la numeración igual que `TicketCreationService.nextNumber()` y toma el número.
  4. Crea el ticket con el mismo elemento, tipo, origen y descripción, `source_ticketless_id` y T0 = `reported_at` marcado retroactivo con el motivo automático «Hora del aviso de la incidencia registrada sin ticket el {fecha}».
  5. Copia las evidencias como filas nuevas de `inc_evidence` que apuntan al mismo `storage_ref` y `sha256` (sin duplicar el archivo).
  6. Escribe el evento `PRIOR_HANDLING` («Gestión previa sin ticket») con `occurred_at` = `resolved_at` o `reported_at`, `recorded_at` y `recorded_by` del registro original, y `details` con resultado, acción, confirmación o motivo.
  7. Marca la incidencia `CONVERTED` con `converted_ticket_id` y `converted_at`, y audita `TICKETLESS_CONVERTED`.

  `inc_ticket.source_ticketless_id` es `UNIQUE`: aunque fallara el bloqueo, la base impide dos tickets de la misma incidencia. Una segunda solicitud con otro `clientRequestId` recibe 409 `TICKETLESS_ALREADY_CONVERTED` con el id del ticket [FR-111 a FR-113, edge cases].
- **Motivo**: el número solo se consume dentro de esta transacción; si algo falla, el contador revierte (mismo patrón R2 de 010). La cronología conserva autor, hora del aviso, hora de la solución, hora de registro original y hora de apertura (`inc_ticket.created_at`) [FR-112].
- **Alternativas descartadas**:
  - Mover las evidencias al ticket: altera el registro original [FR-112].
  - Convertir los datos previos en hitos T1–T3: lo prohíbe FR-111 y crearía horas que el analista no registró.
  - Exigir al analista una justificación de T0 retroactivo: el motivo es objetivo y automático; si cambia T0, aplica FR-018 normal.

### R5. Registro unificado con SQL nativo `UNION ALL`

- **Decisión**: puerto nuevo `IncidentRegistryRepository` con un adaptador JDBC que extiende el patrón de `TicketListRepositoryAdapter`. Arma `SELECT … FROM inc_ticket UNION ALL SELECT … FROM inc_ticketless_incident WHERE status <> 'CONVERTED'` con columnas comunes:

  | Columna | Ticket | Sin ticket |
  |---------|--------|------------|
  | `kind` | `TICKET` | `TICKETLESS` |
  | `number` | `ticket_number` | `NULL` |
  | `state` | `OPEN` / `CLOSED` | `TICKETLESS_RESOLVED` / `TICKETLESS_NO_ACTION` / `ANNULLED` |
  | `reported_at` | T0 del primer episodio | `reported_at` |
  | `last_activity_at` | `last_activity_at` | `updated_at` |
  | tipo, clase, red, equipo | columnas de 010 | columnas equivalentes |
  | prioridad, responsable | columnas de 010 | `NULL` |

  Filtros nuevos: `record = ALL | TICKET | TICKETLESS` (inicial `ALL`) y los estados de la tabla. Los filtros de campos que solo tienen los tickets (prioridad, responsable, condición) dejan fuera las filas sin ticket, porque no cumplen el criterio; la interfaz lo indica en una ayuda. Orden inicial `REPORTED_AT DESC`; ordenar por número usa `NULLS LAST`. Paginación `LIMIT/OFFSET` con `count(*)` sobre la misma unión. Las filas `ANNULLED` solo se incluyen para editores [FR-108 a FR-110].
- **Motivo**: una sola consulta paginada da un total exacto y un orden estable entre ambos tipos. Los índices nuevos (`reported_at`, `status`) mantienen el listado bajo 1 s con 5.000 + 5.000 filas (SC-009 de 010 como referencia).
- **Alternativas descartadas**:
  - Paginar cada tabla por separado y mezclar en memoria: total y páginas incorrectos.
  - Vista SQL materializada: añade refresco y otra migración por cada cambio de columnas.

### R6. Conteo de incidencias sin ticket en tablero, PDF y Excel

- **Decisión**: `IncidentManagementQuery` calcula, con el mismo `cutOff` y la misma transacción `REPEATABLE READ` del reporte de gestión, un bloque `ticketless`:
  - incluye las incidencias con `reported_at` en `[from, to)`, que a la hora del corte no estaban anuladas (`annulled_at IS NULL OR annulled_at > cutOff`) ni convertidas (`converted_at IS NULL OR converted_at > cutOff`) y que existían al corte (`created_at ≤ cutOff`);
  - devuelve total, «Resueltas», «Sin acción requerida» y reparto por tipo;
  - aplica los filtros de red, clase y tipo; con filtro de prioridad el bloque vale 0 y lleva la nota «Las incidencias sin ticket no tienen prioridad».

  `IncidentSummaryResponse`, el PDF y el Excel leen el mismo `ManagementData`. El Excel añade la hoja «Sin ticket» con el detalle de FR-118 y la huella del informe la incluye [FR-116 a FR-118, SC-104].
- **Motivo**: reproducir el conteo con el `cutOff` permite reconstruir un informe archivado aunque después se convierta una incidencia (US6-4).
- **Alternativas descartadas**: contar por `status` actual (no reproducible); sumar los sin ticket a «tickets únicos» (prohibido por FR-117).

### R7. Corrección, anulación y evidencias de la incidencia sin ticket

- **Decisión**:
  - **Historia**: tabla de solo anexión `inc_ticketless_event` (`REGISTERED`, `DATA_CORRECTED`, `EVIDENCE_ADDED`, `ANNULLED`, `CONVERTED`) con valores anteriores y nuevos en `details`, autor y momento. Cada operación audita con `AuditTrail` [FR-114, FR-119].
  - **Corrección**: descripción, origen, tipo, hora del aviso, resultado y sus campos, con justificación obligatoria y `version` optimista (409 `TICKETLESS_VERSION_CONFLICT`). El elemento afectado no se corrige: se anula y se registra otra.
  - **Anulación**: motivo obligatorio; queda visible para editores como «Anulada»; no admite apertura de ticket.
  - **Evidencias**: `inc_ticketless_evidence`, con el mismo validador de formato y tamaño de `EvidenceService` (JPEG, PNG, WEBP, PDF; 10 MB) y la carpeta `incidents/evidence/ticketless/{id}/{evidenceId}` en `FileStorage`.
- **Motivo**: replica el patrón de solo anexión de 010 sin acoplar la historia del registro a `inc_event`, que exige `ticket_id`.
- **Alternativas descartadas**: hacer `inc_event.ticket_id` nulo: rompe índices, la cronología y las reglas de 010.

---

## Bloque B. Informe semanal oficial y reconocimiento del histórico

### R8. «Oficial» se deriva con una política pura, no se reescribe en las mediciones

- **Decisión**: política de dominio `WeeklyOfficialPolicy` (sin Spring) que, a partir de los `MeasurementFact` de un rango y de las decisiones de revisión, clasifica cada par conector-semana de referencia en:
  - `OFFICIAL` (una lectura elegible, inequívoca);
  - `IN_REVIEW` con motivo `DUPLICATE`, `NO_REFERENCE_WEEK` o `INCOHERENT_WEEK`;
  - `NO_MEASUREMENT`.

  Una lectura es elegible si cumple FR-120.1–4 y .6: conector en alcance y vinculado; precisión `REFERENCE_WEEK` (Excel) o `KNOWN_RANGE` con `reference_week` y `period_type = ROLLING_7D` (captura); semana lunes a domingo ya cerrada; revisión vigente `VALIDATED`, sin observaciones y no excluida; y, si tiene horario, `period_end` dentro de `[fin de semana, fin de semana + 7 días]`. Las mediciones (`upt_measurement`, `upt_measurement_revision`) **no cambian** [FR-120 a FR-122, Q2].
- **Motivo**:
  - Conservar valores, fechas, procedencia, validación e historial es automático: nada se escribe en esas tablas [FR-122, SC-105].
  - Las lecturas nuevas que se validan en la operación habitual quedan oficiales sin pasos extra, y una lectura que después se corrige, excluye o duplica sale de lo oficial sola [FR-121, FR-125, edge cases].
  - La reversión es volver a la versión anterior de la aplicación: no hay datos que deshacer.
- **Alternativas descartadas**:
  - Cambiar `period_type` a `EXACT_WEEK` o `period_precision`: viola FR-122 y confunde los dos métodos [FR-132].
  - Una columna `official` mantenida por disparadores o servicios: hay seis caminos que cambian una medición (registro, corrección, validación, exclusión, restauración, importación) y cualquier olvido desincroniza.

### R9. Auditoría del reconocimiento y ejecución histórica repetible

- **Decisión**:
  - Tabla `upt_weekly_recognition_run` (una sola no revocada por `policy_version`, `012-WEEKLY-1`: índice parcial `WHERE status <> 'REVOKED'`) y libro `upt_weekly_recognition_entry` (una fila por medición y versión de lectura en cada ejecución, `UNIQUE (run_id, measurement_id, measurement_version) WHERE run_id IS NOT NULL`; las filas diarias, con `run_id` nulo, se escriben en la transacción de su operación), con resultado, motivo y criterio aplicado.
  - **Simulación** (`dryRun = true`): `GET /api/v1/uptime/weekly-official/recognition/preview` devuelve el resumen sin escribir nada. Se ejecuta primero sobre una copia aislada.
  - **Aplicación**: `POST …/recognition` con cabecera `Idempotency-Key` (patrón de `UptimeTemporalTransitionService` y `upt_temporal_transition_work`), procesa por lotes de 500 mediciones, cada lote en su transacción. Si se interrumpe, `retry` continúa: las filas ya escritas no se repiten por la restricción única.
  - **Habilitación**: la presentación «Informe semanal oficial» se activa cuando existe un `run` `COMPLETED` para la versión de política vigente. Antes, el tablero sigue como en 006. Desde ese momento, cada validación, corrección, exclusión, restauración o confirmación de importación de una lectura semanal agrega su fila al libro en la misma transacción. La revisión de casos semanales no espera a la habilitación: el analista puede consultar y decidir casos antes de aplicar el reconocimiento, para dejar resueltos los duplicados, y cada decisión escribe su fila `REVIEW_DECISION` en el libro desde el primer momento.
  - **Reversión**: `POST …/recognition/{runId}/revoke` marca el `run` como `REVOKED` (auditado). El tablero vuelve a la presentación de 006 sin tocar mediciones. Volver a aplicar crea otro `run` con una clave nueva; sus filas del libro no chocan con las de la ejecución revocada, que se conservan como historia. Una ejecución `INTERRUPTED` o `FAILED` se continúa con `retry` o se revoca; mientras exista, otra clave recibe 409 `UPTIME_RECOGNITION_ALREADY_ACTIVE`.
  - **Huella y uso concurrente**: la huella cubre todas las mediciones, así que cualquier cambio de un usuario durante la ejecución la deja `FAILED` con `CHECKSUM_CHANGED`. Esa ejecución no admite `retry`, porque su huella inicial quedó desactualizada: se revoca y se vuelve a aplicar. El Administrador la ejecuta fuera del horario de captura. Descartado: bloquear las escrituras de Uptime mientras corre, porque crearía una regla visible para los analistas que la spec no tiene.
- **Motivo**: cumple FR-121 (auditoría por lectura) y FR-126 (resumen) con un procedimiento repetible, verificable y reversible, y separa «decidir oficial» (política pura) de «dejar constancia» (libro).
- **Alternativas descartadas**: escribir el reconocimiento en `upt_measurement_temporal_change`: su `CHECK` de resultados y su semántica son temporales; mezclarlas confunde la historia de 006.

### R10. Revisión de casos semanales y lote de duplicados

- **Decisión**: tabla `upt_weekly_review_decision` con conector, semana, motivo, acción (`CHOOSE`, `ASSIGN_WEEK`, `KEEP_PROVISIONAL`), lectura elegida, vía elegida (`CAPTURE` o `REPORT_FILE`), justificación, lote (`decision_batch_id`) y la **instantánea de candidatas** (id y revisión validada vigente de cada medición).
  - Una decisión vale mientras el conjunto de candidatas y sus revisiones validadas vigentes sea idéntico a la instantánea. Si aparece otra candidata o se valida una corrección de una de ellas, el par vuelve a `IN_REVIEW` [FR-124, FR-125]. Una corrección pendiente no la invalida: la versión validada anterior sigue oficial (005 FR-021).
  - **Lote** (porcentajes iguales): el analista filtra los duplicados, elige la vía y confirma con una justificación. El servidor solo aplica la decisión a los pares donde la vía deja **exactamente una** candidata; los demás quedan en revisión y se devuelven con motivo `ROUTE_NOT_UNIQUE` [aclaración Q3].
  - «Mismo porcentaje» compara el porcentaje del conector en esa semana a dos decimales (`HALF_UP`), la precisión con que se presenta (FR-131). Porcentajes distintos solo admiten decisión individual (409 `UPTIME_WEEKLY_BATCH_PERCENT_DIFFERS`).
  - `ASSIGN_WEEK` usa el flujo existente `temporal-classification` con una nueva versión de política, que deja `upt_measurement_temporal_change` y exige justificación.
- **Motivo**: la instantánea garantiza que ninguna decisión vieja aprueba una candidata nueva y que nada pendiente entra en la cifra oficial (SC-106).
- **Alternativas descartadas**: elegir automáticamente la captura con horario (descartado por Q3); aplicar el lote aunque la vía deje dos capturas (ambiguo).

### R11. Cifra del informe semanal oficial y procedencia del porcentaje

- **Decisión**:
  - **Valor por conector y semana**: `reported_percent` si existe (procedencia `REPORTED`, «Porcentaje informado por Enerlink»); si no, el porcentaje de los cuatro estados con `UptimeFormula` (procedencia `DERIVED_FROM_STATES`, «Calculado con los cuatro estados entregados por Enerlink»). La procedencia se muestra en detalle, Excel y PDF por conector.
  - **Semana**: media aritmética de los valores incluidos (reutiliza `reportMean`, ampliado para admitir capturas con `reference_week`).
  - **Varias semanas**: media aritmética de **todos** los pares conector-semana incluidos, redondeada al final a dos decimales `HALF_UP`. Prueba fija: 100, 90 y 50 → 80,00 (no 72,50) [Q4, FR-131].
  - **Método** en cada cifra, serie y punto: `ENERLINK_WEEKLY_REPORT` o `EXACT_CALENDAR_WEEK` [FR-130]. La semana exacta conserva `officialUnits` y la ponderación por minutos; no hay una cifra combinada [FR-132].
- **Motivo**: con el porcentaje informado validado dentro de la tolerancia de 0,01 (005 FR-007), usarlo directamente evita diferencias de redondeo entre pantalla y archivo. La media de pares usa la unidad de cobertura de 005 FR-017.
- **Alternativas descartadas**: promediar las medias semanales (descartado por Q4); usar siempre el calculado (pierde la cifra que Enerlink informa).

### R12. Tablero: apertura, accesos rápidos y tendencia

- **Decisión**:
  - «Últimos 7 días» con el selector de semanas (R15) muestra una semana: el bloque «Informe semanal oficial» y, aparte, las ventanas de 7 días no reconocidas como PROVISIONAL.
  - «Semanas oficiales» muestra un rango de semanas con las dos cifras oficiales por método, separadas, y la tendencia. Sin rango elegido, va desde el primer informe semanal oficial del alcance hasta la última semana cerrada, dentro del tope de 366 días.
  - **Apertura** («Más reciente»): la semana más reciente con cifra oficial de cualquiera de los dos métodos; si no hay, la apertura provisional de 005 FR-030 [FR-134].
  - **Tendencia**: un punto por semana; `null` cuando no hay medición, con la etiqueta «Sin medición» en el eje, el tooltip y la tabla accesible; `IN_REVIEW` se rotula «En revisión». Una gráfica por método, porque `DESIGN.md` exige una serie por gráfica. `sarc-chart-view` ya admite `null` (`spanGaps: false`) y dibuja puntos con radio 3 por debajo de 45 etiquetas, así que un solo punto se ve [FR-133, SC-110].
- **Motivo**: cumple FR-129, FR-133 y FR-150 sin crear un tercer tipo de período ni cambiar los accesos rápidos existentes.
- **Alternativas descartadas**: dibujar las dos series en una gráfica (prohibido por `DESIGN.md`); rellenar con 0 las semanas sin medición (FR-133).

### R13. Coherencia tablero, PDF y Excel

- **Decisión**: `UptimeReportService` y el tablero consumen la misma vista (`UptimeView`) con el mismo `cutOff`. `UptimeLabels` centraliza los rótulos nuevos: «Informe semanal oficial», los dos métodos, las dos procedencias, «Sin medición», «En revisión» y «0,00 %». El Excel escribe «Sin medición» como texto en la celda, nunca vacío ni 0. Los informes archivados no se regeneran [FR-135, FR-141, FR-122].
- **Motivo**: un solo origen de cifras y de rótulos evita divergencias (SC-006 de 005).
- **Alternativas descartadas**: rótulos duplicados en cada renderizador.

---

## Bloque C. Cero por ciento y caídas

### R14. Reglas nuevas en `MeasurementRules`

- **Decisión**:
  - **«Estados no informados»**: nueva columna `states_reported` en `upt_measurement_revision` y `upt_import_row` (por defecto `TRUE`). Con `FALSE` (solo en `REFERENCE_WEEK` con `REPORTED_PERCENT`) los cuatro estados quedan nulos y no se añade `DURATION_INVALID`. Así un 0 % informado sin duraciones es validable y nunca se completa con 10.080 min [FR-145].
  - **Observaciones nuevas, no validables**, con el campo y el valor esperado:
    - `ZERO_PERCENT_WITH_UPTIME_STATES`: porcentaje 0 con Disponible u Ocupado mayor que 0 → corregir Disponible/Ocupado a 0 h o el porcentaje;
    - `FULL_OFFLINE_WITH_PERCENT`: Fuera de línea igual a la duración (± margen de 005 FR-007) con porcentaje mayor que 0 → corregir el porcentaje a 0 o Fuera de línea [FR-146].
  - La semana completa (0 % y 10.080 min, resto 0) ya es coherente con las reglas vigentes: suma igual a la duración y porcentaje calculado 0. No requiere excepción [FR-142].
  - Dos semanas consecutivas iguales no chocan: la identidad incluye inicio y fin (`KNOWN_RANGE`) o la semana (`REFERENCE_WEEK`) [FR-143].
  - Las reglas nuevas solo se evalúan al registrar o corregir. Las mediciones ya validadas conservan sus observaciones; el reconocimiento usa las observaciones guardadas [FR-122].
- **Motivo**: son las relaciones deterministas de FR-146; las demás inconsistencias ya las cubren `SUM_*`, `PERCENT_MISMATCH` y `PERCENT_OUT_OF_RANGE`.
- **Alternativas descartadas**: distinguir «no informado» por nulos (hoy un nulo significa «no cupo en minutos» y vive en `source_values`).

### R15. Errores en pantalla y conservación de lo digitado

- **Decisión**: el servidor devuelve cada observación con `field` y `expected` en `problem+json` (`observations[]`). `measurement-form` las muestra como `mat-error` bajo el campo afectado y un resumen en `.form-alert`. El formulario no se reinicia ante un 400 ni ante una observación; la acción «Semana completa fuera de línea» solo rellena valores para la semana elegida y deja la traza `origin = MANUAL` [FR-142, FR-146, FR-164].
- **Motivo**: patrón de errores de `DESIGN.md` (error de campo con `mat-error`, error del servidor en `.form-alert`).

---

## Bloque D. Selectores, filtros e inputs

### R16. Selector compacto de semanas compartido

- **Decisión**: componente `shared/ui/week-select` (`sarc-week-select`): `mat-select` con `appearance="outline"` y `floatLabel="always"`, opciones «23 nov – 29 nov 2026» (formato `es-EC`, zona `America/Guayaquil`), de la más reciente a la más antigua, con la más reciente seleccionada. Dos fuentes:
  - **Tablero**: `GET /api/v1/uptime/weeks?purpose=DASHBOARD&…filtros` devuelve solo semanas con lecturas según los filtros activos [FR-151].
  - **Captura**: `purpose=CAPTURE` devuelve las 12 últimas semanas cerradas, tengan o no lecturas, con una marca «sin lecturas»; la opción final «Otra semana…» abre un `mat-datepicker` que solo habilita lunes de semanas cerradas, para registrar semanas antiguas sin un tope nuevo [FR-127, FR-151].

  Con lista vacía muestra «No hay semanas con datos para estos filtros» y queda deshabilitado [US7-5]. El calendario de rango solo aparece con «Personalizado» [FR-152].
- **Motivo**: un componente común asegura el mismo aspecto en ambas pantallas y en ambos temas. 12 semanas cubren la operación semanal y el histórico reciente sin desplazamiento largo; «Otra semana…» evita inventar un límite que la spec no fija.
- **Alternativas descartadas**: calcular las semanas con datos en el cliente (exige descargar todas las mediciones); un calendario completo (es lo que la solicitud quiere retirar).

### R17. Inventario y verificación de controles

- **Decisión**: el inventario de FR-160 está en [contracts/ui-controls.md](contracts/ui-controls.md): 63 archivos de presentación con controles en 8 módulos y `shared`. Patrones que ya cumplen `DESIGN.md` y se reutilizan: `appearance="outline"`, `floatLabel="always"`, `subscriptSizing="dynamic"` (presentes en todos los campos), contorno de 56 px de `_base.scss`, `_list-page.scss` con `--sarc-filter-columns`, `.form-alert`, `section-tabs` y los chips de `period-filter`. Las diferencias encontradas son de uso, no de patrón:
  - 22 archivos usan `type="date"` o `datetime-local` nativos y solo dos usan `mat-datepicker` (`uptime-filter-bar` y `period-filter`): se mantienen nativos (la regla de etiqueta de `DESIGN.md` ya los contempla) y se igualan su ancho y ayuda;
  - las barras de filtro de Uptime e Intermitencias tienen chips y campos propios en lugar de `period-filter`;
  - los grupos de casillas (`mat-checkbox`) y los chips no comparten espaciado ni foco visible en tema oscuro.

  La verificación es una matriz pantalla × ancho (360, 390, 768, 1024, 1440) × tema × teclado con los criterios FR-161 a FR-166, ejecutada con el sandbox de navegador y `impeccable` en modo auditoría, más pruebas de componente de foco y `aria` [SC-113].
- **Motivo**: la base ya es homogénea; el trabajo es corregir los usos que se apartan sin rediseñar ni cambiar reglas [FR-167].
- **Alternativas descartadas**: sustituir todos los campos de fecha por `mat-datepicker` (cambio de comportamiento sin requisito y más peso en el bundle).

---

## Skills por etapa

| Etapa | Skills |
|-------|--------|
| Migraciones V023 y V024 | `migration`, `postgresql-code-review` |
| Dominio y servicios | `spring-boot-engineer`, `clean-architecture`, `test-driven-development` |
| Registro unificado y concurrencia | `spring-data-jpa`, `postgresql-code-review` |
| Interfaz y controles | `angular-developer`, `impeccable`, `design:accessibility-review` |
| Reconocimiento del histórico | `migration`, `verify-and-stop` |
| Cierre | `agent-skills:code-review-and-quality`, `verify-and-stop` |
