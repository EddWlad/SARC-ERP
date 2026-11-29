---
description: "Lista de tareas de Feature 011: ventanas e informes de intermitencias KIA"
---

# Tasks: Ventanas e informes de intermitencias KIA

**Input**: documentos de diseño en `specs/011-ventanas-informes-intermitencias/`:

- [spec.md](spec.md), [plan.md](plan.md), [research.md](research.md) y [data-model.md](data-model.md);
- [contracts/windows-day-api.md](contracts/windows-day-api.md), [contracts/reports.md](contracts/reports.md) y [contracts/dashboard.md](contracts/dashboard.md);
- [quickstart.md](quickstart.md) (escenarios Q1 a Q17).

**Tests**: se incluyen. La constitución, la spec (escenarios verificables pedidos) y el quickstart los exigen. En cada historia las pruebas se escriben primero y deben fallar antes de implementar (skill `agent-skills:test-driven-development`).

**Organization**: las tareas se agrupan por historia de usuario (US1 a US7), para implementarlas y probarlas por separado. Las fases siguen la prioridad: primero las P1 (US1, US2, US3, US7) y después las P2 (US4, US5, US6).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: se puede hacer en paralelo (archivos distintos y sin dependencias pendientes).
- **[Story]**: la historia a la que pertenece (US1 a US7).

## Path Conventions

| Alias | Ruta |
|-------|------|
| `{BE}` | `sarc-bakend/src/main/java/com/tidsec/sarc_bakend` |
| `{ITM}` | `{BE}/modules/intermittency` |
| `{SR}` | `{BE}/shared/report` |
| `{BT}` | `sarc-bakend/src/test/java/com/tidsec/sarc_bakend` |
| `{ITMT}` | `{BT}/modules/intermittency` |
| `{FE}` | `sarc-frontend/src/app` |
| `{FITM}` | `{FE}/features/intermittency` |
| `{SPEC}` | `specs/011-ventanas-informes-intermitencias` |

**Reglas que valen para todas las tareas**:

- **Repositorio público**: ningún dato real ni secreto en código, fixtures, registros, capturas o mensajes. Se usan los puntos sintéticos P1 a P60 con códigos ficticios `910001` en adelante, identificadores `00000000-0000-4000-8000-…` y el reloj fijo `2026-11-29T09:23-05:00` del quickstart. El Excel operativo de `documents/plantillas/` solo es referencia de formato: no se copia ningún dato suyo.
- No se leen `sarc-bakend/.env`, `documents/Usuario y contraseña de SARC_Servidor.txt` ni `documents/infraestructura-local/`.
- **Sin migración**: V001 a V022 no se tocan y no se crea ninguna (data-model §1, principio III). Si una tarea parece necesitar un cambio de esquema, se detiene y se consulta al responsable.
- **Aditiva** (FR-040): no se modifican datos de ventanas, correcciones, importaciones, disponibilidad estimada ni informes ya emitidos, ni los módulos de Usuarios, Inventario, Consumo, Uptime e Incidencias. `GET /windows` no cambia (la usan `open-windows-facade` y `review-facade`).
- **Compartidos**: `CorporatePdf` y `CorporateWorkbook` solo ganan sobrecargas u opciones; sus usos actuales no cambian y las pruebas de los renderers de Consumo, Uptime, Inventario, Incidencias e Intermitencias siguen verdes. `shared/ui/_dashboard.scss` no se toca.
- **UI**: solo los *tokens* de `design-system/` y los estilos de `shared/ui`, con los patrones de Consumo e Inventario; ningún color ni componente paralelo (FR-012). Antes de maquetar una pantalla se usa `impeccable` (shape), y al cerrarla, `impeccable` (critique y audit) con capturas en claro y oscuro.
- **Revisiones**: cada historia cierra con `code-review` sobre su diff y `verify-and-stop` con evidencia. Las tareas de permisos usan `springboot-security` y `security-review`; las de persistencia, `spring-data-jpa`; las de dominio, `clean-architecture`; y las de frontend, `angular-developer`.
- **Puertos**: al terminar una prueba local, se cierran los puertos 8080, 4200 y 5432 que se hayan abierto. El backend no se arranca contra la base de compose; las pruebas usan Testcontainers.
- **Fase de planificación**: este archivo no autoriza commits, PR ni publicación. Eso lo decide el responsable.

---

## Phase 1: Setup (infraestructura compartida)

**Purpose**: línea base y datos sintéticos comunes.

- [X] T001 Registrar la línea base antes de cambiar nada: ejecutar `./mvnw.cmd test` en `sarc-bakend/` y `npm test -- --watch=false`, `npm run lint`, `npm run format:check` y `npm run build` en `sarc-frontend/`, y anotar en un archivo nuevo `{SPEC}/evidencias/linea-base.md` el número de pruebas y su resultado, para comparar en T088 (sin rutas locales, datos reales ni secretos)
- [X] T002 [P] (Hecho reutilizando `Feature008Fixtures` y los datos de cada prueba, sin clase nueva) Datos sintéticos de la feature: puntos P1 a P60 (códigos `910001`…), reloj fijo `2026-11-29T09:23-05:00`, grupos de 1, 7 y 12 ventanas en un día, la ventana del 25 de 23:50 al 26 de 00:20, una que termina exactamente a las 00:00, una que empieza exactamente a las 00:00, una de tres días, una abierta desde el 26, estados mixtos (`OPEN`, `REVIEW`, `CONFIRMED`, `TEST`, `ANNULLED`), una anulada que se solapa con una confirmada, una fila solo con estados no confirmados, comentarios iguales, distintos y una fila con una ventana comentada y otra sin comentario, una fila de doce ventanas con comentarios distintos de 500 caracteres (el máximo de `itm_window.comment`), un punto renombrado después del hecho (D12), un punto desactivado, uno eliminado lógicamente y un LIBRE sin código con el mismo nombre que otro punto. Los puntos y horas son exactamente los P1 a P68 de `{SPEC}/quickstart.md` (sección «Datos sintéticos»), para que las pruebas y los escenarios Q1 a Q16 usen los mismos datos. Reutilizar `{ITMT}/support/SyntheticOperationalLog.java` donde sirva
- [X] T003 [P] Crear los fixtures del frontend en `{FITM}/testing/window-day-fixtures.ts` con las mismas formas de `WindowDayPageResponse` del contrato (`{SPEC}/contracts/windows-day-api.md`): página con una fila de 7 pares, fila con tramo de medianoche, fila abierta con `pendingClose`, fila con estados mixtos, comentario único, comentarios por par con un par sin comentario, y lista de comentarios vacía
- [X] T004 [P] Redactar la ADR `sarc-bakend/docs/adr/0015-ventanas-por-dia.md` (formato de `0013-modulo-intermitencias.md`): proyección en memoria sin esquema nuevo, paginación por grupos, un servicio de lectura para los tres canales, tipo de informe `INTERMITTENCY_WINDOWS` restringible y retiro de `pointDays` (research R1, R3, R6, R7 y R11)

---

## Phase 2: Foundational (prerrequisitos bloqueantes)

**Purpose**: reparto por día con límites, agrupación pura, conteo en rango y ampliaciones compartidas de informes. Ninguna historia empieza antes de terminar esta fase.

### Pruebas primero

- [X] T005 [P] Ampliar `{ITMT}/domain/policy/PeriodSlicerTest.java` con el reparto por tramos con límites: 25 23:50 a 26 00:20 da (25, 23:50–24:00, 10, continúa al día siguiente) y (26, 00:00–00:20, 20, viene del día anterior); fin exacto a las 00:00 sin tramo de 0 minutos en el día siguiente y sin marca «continúa»; inicio real a las 00:00 sin marca «viene del día anterior» (FR-015); ventana de tres días con día intermedio 00:00–24:00 de 1.440 minutos; ventana abierta repartida hasta el corte con `pendingClose` solo en el tramo del día del corte, y con un rango que termina antes del día del corte su último tramo lleva `continuesIntoNextDay` y `provisional` sin `pendingClose`; suma de tramos igual a la duración total; recorte al rango `[from, to)`; el `byDay` existente sin cambios
- [X] T006 [P] Crear `{ITMT}/domain/policy/WindowDayGridBuilderTest.java`: una fila por (día, punto) con tramo visible; orden de filas día ascendente, nombre con `Collator` es en fuerza PRIMARY (sin mayúsculas ni tildes), código con los `null` al final e `equipmentId`; orden de tramos por inicio, fin (abierta al final) e id, también con una anulada solapada; `pair` = posición + 1; `confirmedMinutes` solo `CONFIRMED`, y 0 en una fila sin tramos confirmados; `provisional` solo `OPEN`; regla del comentario (uno con `pair: null` si todas las ventanas visibles tienen el mismo; uno por cada par con comentario si difieren o si alguna no tiene; lista vacía si ninguna tiene; texto completo; nunca de estados no visibles); nombre y código registrados de un punto desactivado o eliminado lógicamente, y la etiqueta del hecho sin código solo cuando el punto no existe en el inventario (caso defensivo); `pairCount`, `windowCount` (ventanas distintas), `sliceCount` y `confirmedMinutes` del conjunto; paginación de grupos completos con `totalGroups` y `totalPages`
- [X] T007 [P] Crear `{ITMT}/infrastructure/persistence/WindowRangeCountTest.java` (Testcontainers): `countInRange` cuenta ventanas distintas con `startAt < to AND coalesce(endAt, cutOff) > from`, con filtro por `equipmentIds` y estados; una ventana de varios días cuenta una vez; coincide con el tamaño de `findInRange` para los mismos filtros
- [X] T008 [P] Crear `{BT}/shared/report/CorporateWorkbookTest.java`: la opción de columnas fijas congela debajo de la fila de encabezados y a la derecha de la tercera columna; los formatos por columna `dd/mm/yyyy`, `[hh]:mm` y `[h]:mm` se aplican a celdas numéricas; 1.0 se muestra `24:00` y 0.0 `00:00`; el filtro automático cubre la fila de encabezados; sin opciones, el libro es igual al de hoy (congelado solo de filas)
- [X] T009 [P] Crear `{BT}/shared/report/CorporatePdfTest.java`: la tabla con tamaño de letra explícito escribe el cuerpo al tamaño pedido y no baja de 6 pt; la medida de texto devuelve el ancho de «24:00» para 8, 7 y 6 pt; los encabezados se repiten en cada página; una fila que cabe en una página pasa entera a la siguiente y solo una fila más alta que una página se parte, con las celdas alineadas arriba; la tabla actual de 8 pt sin cambios
- [X] T010 [P] Ampliar `{BT}/shared/report/ReportPublicationTest.java` con la clave `windowStates` (lista ordenada de códigos de `WindowState` separada por comas) y su validación
- [X] T011 [P] Ampliar `{BT}/modules/reporting/domain/model/IssuedReportKindsTest.java`: `INTERMITTENCY_WINDOWS` existe, cabe en `VARCHAR(30)` y es restringible junto a `CONSUMPTION` e `INTERMITTENCY`

### Implementación

- [X] T012 Ampliar `{ITM}/domain/policy/PeriodSlicer.java` con un método nuevo de tramos con límites (día, minuto de inicio y de fin del día de 0 a 1.440, minutos, `continuesFromPreviousDay`, `continuesIntoNextDay`, `pendingClose`), con inicio inclusivo y fin exclusivo de cada día en `America/Guayaquil`, minutos enteros y sin tramos de 0 minutos (data-model §2, invariantes 1 a 3). `byDay` no cambia (hace pasar T005)
- [X] T013 Crear las proyecciones en `{ITM}/domain/model/window/WindowDayGrid.java` (ArchUnit impide que domain dependa de application): `WindowDaySlice` (`windowId`, `state`, `day`, `startTime` en `[00:00, 24:00)`, `endTime` en `(00:00, 24:00]` o `null` solo en el último tramo de una abierta, `minutes` entero ≥ 1, las cuatro marcas y `comment`), `WindowDayRow` (`day`, `equipmentId`, `code` que puede ser `null` para un LIBRE sin código, `name`, `slices`, `confirmedMinutes`, `comments`), `WindowDayComment` (`pair` o `null`, `text`) y `WindowDayGrid` (`rows`, `pairCount`, `windowCount`, `sliceCount`, `confirmedMinutes`, `cutOff`, `appliedStates`, `from`, `to`) según data-model §2
- [X] T014 Crear `{ITM}/domain/policy/WindowDayGridBuilder.java`, puro y sin Spring ni repositorio: recibe ventanas, nombres y códigos actuales (D12, con la etiqueta del hecho si el punto ya no está), rango, corte y estados visibles; reparte con T012, agrupa, ordena (FR-005), aplica la regla del comentario (FR-023) y pagina por grupos (hace pasar T006)
- [X] T015 Agregar `countInRange(from, to, cutOff, equipmentIds, states)` a `{ITM}/domain/repository/WindowRepository.java`, con su consulta `count(distinct)` en `{ITM}/infrastructure/persistence/WindowJpaRepository.java` y su adaptador en `{ITM}/infrastructure/persistence/WindowRepositoryAdapter.java`, con el mismo predicado de intersección que `findInRange` (hace pasar T007)
- [X] T016 [P] Ampliar `{SR}/CorporateWorkbook.java` con una opción de columnas fijas, formatos por columna (fecha, hora `[hh]:mm`, duración `[h]:mm`) y filtro automático, como sobrecarga que conserva el `write` actual (hace pasar T008)
- [X] T017 [P] Ampliar `{SR}/CorporatePdf.java` con una tabla de tamaño de letra explícito (`gridTable`, piso de 6 pt, `headerRows` repetidos, `setSplitLate(true)` y `setSplitRows(true)` para partir solo la fila que supera una página, celdas alineadas arriba) y una medida de ancho de texto para la fuente del cuerpo, sin cambiar `table(headers, rows, widths)` (hace pasar T009)
- [X] T018 [P] Agregar la clave `windowStates` a la lista permitida y a la validación de `{SR}/ReportPublication.java` (hace pasar T010)
- [X] T019 [P] Agregar `INTERMITTENCY_WINDOWS` como tipo restringible en `{BE}/modules/reporting/domain/model/IssuedReportKinds.java` (hace pasar T011)
- [X] T020 [P] Agregar `INTERMITTENCY_WINDOWS` con el rótulo «Ventanas de intermitencia» al tipo y a `KIND_LABELS` de `{FE}/features/reports/domain/issued-report.ts`, con su prueba en un `{FE}/features/reports/domain/issued-report.spec.ts` nuevo y comprobar que «Informes emitidos» lo muestra y filtra

**Checkpoint**: reparto, agrupación, conteo y ampliaciones compartidas listos y probados; las pruebas de los renderers existentes siguen verdes.

---

## Phase 3: User Story 1 - Leer las ventanas como una fila por fecha y cargador (Priority: P1) 🎯 MVP

**Goal**: la pestaña Ventanas muestra una fila por fecha operativa y cargador con pares «Inicio n / Fin n» sin tope, total confirmado, paginación por grupos, identificación fija al desplazarse, tarjetas en pantalla estrecha y corte visible.

**Independent Test**: con los datos de T002, abrir Ventanas con el día del grupo de 7 ventanas y ver una sola fila con 7 pares en orden; recorrer más de tres páginas sin que ningún grupo se parta (Q1, Q5, Q16).

### Pruebas de US1

- [X] T021 [P] [US1] Crear `{ITMT}/api/WindowDayGridApiTest.java` para `GET /api/v1/intermittency/windows/daily`: una fila con 7 pares y otra con 12 sin tope de cinco (US1-1, SC-001); campos y orden de la fila (US1-2); nombre actual tras renombrar (US1-3); P61 (desactivado) y P62 (eliminado lógicamente) con su nombre y código registrados, P63 (sin código) después de P64 por FR-005, y P68 con total 0:00 para un editor y sin fila para un Gerente, sin romper ninguna fila (Edge Cases); un editor sin `states` recibe todos los estados, anuladas incluidas, y con `states=CONFIRMED,REVIEW` solo esos (FR-006, US3-3); filtros `from`, `to`, `equipmentIds` sobre el día del tramo (US1-7, FR-006); más de tres páginas con `size` 10, `totalGroups` que cuenta grupos y ningún grupo partido (US1-6, Q5); `pairCount` de la página; `cutOff`, `from`, `to`, `appliedStates` y `timeZone` en la respuesta (US1-8); `from` omitido sin límite inferior y `to` omitido igual al día siguiente al del corte; 422 `PERIOD_INVALID` con `from >= to`; 400 con más de 200 `equipmentIds`; 401 sin sesión; sin `reviewReasons`, justificaciones, revisiones ni procedencia de lote
- [X] T022 [P] [US1] Crear `{FITM}/domain/window-days.spec.ts`: formato h:mm de horas acumuladas, rótulo de cada par («Inicio n», «Fin n»), texto de estado legible por `WindowState`, nombre accesible de cada par y texto del comentario de la fila (único, o «Par n: texto» por par)
- [X] T023 [P] [US1] Reescribir `{FITM}/application/windows-facade.spec.ts` para la carga por grupos: pide `/windows/daily` con los filtros vigentes, conserva los filtros al cambiar de página y de tamaño (10, 20, 50), expone `rows`, `pairCount`, `totalGroups` y `cutOff`, descarta respuestas viejas y maneja error con reintento
- [X] T024 [P] [US1] Crear `{FITM}/presentation/window-day-table/window-day-table.spec.ts`: columnas Fecha, Código y Nombre fijas (`sticky`); columna Comentario después de Nombre, no fija, con el texto completo y salto de línea, una sola vez si es común o con «Par n:» si difiere, y vacía sin comentario autorizado (FR-002, FR-023); tantas columnas de pares como `pairCount`, estado como texto para lo no confirmado, total en h:mm con sus minutos, cada par operable con teclado y foco visible, y emisión del `windowId` al abrir el detalle
- [X] T025 [P] [US1] Crear `{FITM}/presentation/window-day-cards/window-day-cards.spec.ts`: una tarjeta por grupo con fecha, código, nombre, comentario autorizado con la misma regla que la tabla, lista de pares y total, como las tarjetas de Consumo
- [X] T026 [P] [US1] Reescribir `{FITM}/presentation/windows-page/windows-page.spec.ts`: filtros actuales (punto por nombre o código, primer día, último día incluido), estados de carga, vacío y error con reintento en español, corte visible, tabla en pantalla amplia y tarjetas en estrecha, y apertura de `window-detail-dialog` desde un par

### Implementación de US1

- [X] T027 [US1] Crear `{ITM}/application/service/WindowDayGridService.java`: resuelve el rango (`from` omitido como `Instant.EPOCH`, `to` omitido como inicio del día siguiente al del corte, `to` exclusivo), toma el corte del reloj, aplica los estados efectivos con `IntermittencyReadAccess` (no editores, solo `CONFIRMED`), lee con `WindowRepository.findInRange`, obtiene nombres y códigos actuales y delega en `WindowDayGridBuilder`. Ofrece la página para la vista y el conjunto completo para los informes, con la misma función
- [X] T028 [P] [US1] Crear las respuestas `WindowDayPageResponse.java`, `WindowDayRowResponse.java`, `WindowDaySliceResponse.java` y `WindowCommentResponse.java` en `{ITM}/api/response/`, con `startTime` y `endTime` como texto `HH:mm` de 00:00 a 24:00 y `confirmedText` en h:mm, según el JSON de `{SPEC}/contracts/windows-day-api.md`
- [X] T029 [US1] Agregar `GET /windows/daily` a `{ITM}/api/controller/IntermittencyWindowController.java` con `from`, `to`, `equipmentIds` (hasta 200), `states`, `page` (≥ 0, defecto 0) y `size` (1 a 100, defecto 20), y los errores del contrato (hace pasar T021)
- [X] T030 [US1] Regenerar el contrato con `./mvnw.cmd test "-Dtest=OpenApiContractTest" "-Dopenapi.update=true"` en `sarc-bakend/` (actualiza `sarc-bakend/docs/api/openapi.json`) y los tipos con `npm run api:types` en `sarc-frontend/` (actualiza `{FE}/core/api/generated`); revisar que el diff solo agrega lo de `/windows/daily`
- [X] T031 [US1] Agregar `listWindowDays(filtros, page, size)` a `{FITM}/data-access/intermittency-api.ts`, sin tocar `listWindows`
- [X] T032 [P] [US1] Crear `{FITM}/domain/window-days.ts` con los rótulos de pares, estados, h:mm y comentario de la fila (hace pasar T022)
- [X] T033 [US1] Reescribir `{FITM}/application/windows-facade.ts` con señales para la carga por grupos, filtros, paginación, corte y guarda contra respuestas viejas (hace pasar T023). Comprobar que `open-windows-facade.ts` y `review-facade.ts` siguen usando `listWindows` sin cambios
- [X] T034 [US1] Ejecutar `impeccable` (shape) para la tabla y las tarjetas con los patrones de Consumo e Inventario, y crear `{FITM}/presentation/window-day-table/window-day-table.ts` con `mat-table`, columnas de identificación fijas, columna Comentario no fija, columnas de pares dinámicas y tokens del sistema de diseño (hace pasar T024)
- [X] T035 [P] [US1] Crear `{FITM}/presentation/window-day-cards/window-day-cards.ts` para pantallas estrechas, con el comentario autorizado (hace pasar T025)
- [X] T036 [US1] Integrar tabla, tarjetas, filtros, `MatPaginator` por grupos, corte y estados de carga, vacío y error en `{FITM}/presentation/windows-page/windows-page.ts`, conservando la apertura de `window-detail-dialog` por `windowId` (hace pasar T026)
- [X] T037 [US1] Cerrar US1: `impeccable` (critique y audit) con capturas en claro y oscuro a 360, 390, 768, 1024 y 1440 px (Q16), `code-review` del diff y `verify-and-stop` con la evidencia de Q1 y Q5

**Checkpoint**: US1 funciona y se prueba sola: la vista agrupada reemplaza a la lista sin cambiar `GET /windows`.

---

## Phase 4: User Story 2 - Repartir las ventanas que cruzan la medianoche (Priority: P1)

**Goal**: cada ventana aparece repartida en los días que ocupa, con límites de día y cierre pendiente identificados, y el detalle conserva el inicio y fin reales con sus tramos.

**Independent Test**: con la ventana del 25 23:50 al 26 00:20, filtrar ambos días (10 y 20 min), solo el 25 (10) y solo el 26 (20); abrir el detalle desde cualquiera de los dos tramos (Q2, Q3).

### Pruebas de US2

- [X] T038 [P] [US2] Crear `{ITMT}/api/WindowDayMidnightApiTest.java`: el caso base con ambos días, solo el 25 y solo el 26 (US2-1 a US2-3, SC-002); marcas `continuesIntoNextDay` y `continuesFromPreviousDay` (US2-4); ventana de tres días con día intermedio de 1.440 minutos y suma igual a la duración (US2-6); fin exacto a las 00:00 sin fila en el día siguiente y sin marca de límite (FR-015); ventana abierta hasta el día del corte con `pendingClose`, `endTime` nulo y `provisional`, y con un filtro que termina antes del día del corte, último tramo con `continuesIntoNextDay` y sin `pendingClose` (US2-7, Edge Cases); ventana `REVIEW` o `TEST` con estado visible para un editor y fuera de `confirmedMinutes` (US2-8, FR-018)
- [X] T039 [P] [US2] Ampliar `{ITMT}/api/WindowHistoryReadTest.java` con `dailySlices` en `GET /windows/{id}`: mismos tramos que `/windows/daily` para el mismo corte, `startAt` y `endAt` reales intactos, y mismo evento desde cualquiera de sus tramos (US2-5, FR-009)
- [X] T040 [P] [US2] Ampliar `{FITM}/domain/window-days.spec.ts` y `{FITM}/presentation/window-day-table/window-day-table.spec.ts` con los marcadores «Viene del día anterior», «Continúa al día siguiente» y «Cierre pendiente (provisional h:mm)», legibles sin color, y `24:00` mostrado como límite de día
- [X] T041 [P] [US2] Ampliar `{FITM}/presentation/window-detail-dialog/window-detail-dialog.spec.ts`: inicio y fin reales con fecha completa, duración total, estado y lista de tramos diarios con sus marcadores

### Implementación de US2

- [X] T042 [US2] Agregar `dailySlices` a `{ITM}/application/result/WindowDetail.java` y calcularlo en `{ITM}/application/service/WindowReadService.java` con el mismo método de tramos de `PeriodSlicer` y el corte de la lectura, sin cambiar los permisos del detalle (404 a no editores para no confirmadas, `revisions` nulo)
- [X] T043 [US2] Agregar el campo aditivo `dailySlices` a `{ITM}/api/response/WindowDetailResponse.java` (hace pasar T038 y T039 junto con T042)
- [X] T044 [US2] Regenerar `sarc-bakend/docs/api/openapi.json` y `{FE}/core/api/generated` como en T030; el diff solo agrega `dailySlices`
- [X] T045 [P] [US2] Agregar los marcadores de límite y de cierre pendiente a `{FITM}/domain/window-days.ts` y mostrarlos en `{FITM}/presentation/window-day-table/window-day-table.ts` y `{FITM}/presentation/window-day-cards/window-day-cards.ts` (hace pasar T040)
- [X] T046 [P] [US2] Mostrar los tramos diarios en `{FITM}/presentation/window-detail-dialog/window-detail-dialog.ts` (hace pasar T041)
- [X] T047 [US2] Cerrar US2: `code-review` del diff y `verify-and-stop` con la evidencia de Q2 y Q3

**Checkpoint**: US1 y US2 funcionan juntas; el reparto es el mismo en la vista y en el detalle.

---

## Phase 5: User Story 3 - Descargar el informe PDF y el Excel desde Ventanas (Priority: P1)

**Goal**: «Informe PDF» y «Excel» en Ventanas emiten el conjunto completo autorizado por el flujo corporativo de emisión y archivo, con tope, rechazo sin datos, perfil de acceso y auditoría.

**Independent Test**: con más de tres páginas en la vista, descargar desde la primera y la última página y obtener el mismo contenido con el 100 % de los grupos; el informe queda en «Informes emitidos» con su perfil (Q5, Q9, Q10, Q11).

### Pruebas de US3

- [X] T048 [P] [US3] Crear `{ITMT}/application/service/WindowDaysReportServiceTest.java`: rechazo 422 `REPORT_TOO_LARGE` con más de 50.000 ventanas distintas **antes** de leer, generar o archivar (el conteo usa `countInRange`; una ventana de varios días cuenta una vez); 422 `REPORT_NO_DATA` con «No hay ventanas con estos filtros» sin generar ni archivar; perfil `WITH_OPERATIONS` si hay algún tramo no confirmado y `OFFICIAL_ONLY` si no; `criteria` con `from` y `to` efectivos, `timeZone`, `equipmentIds` y `windowStates`, donde con `from` omitido el `from` efectivo es el día del primer tramo del conjunto (nunca `Instant.EPOCH` ni 1970) y con `to` omitido es el día siguiente al del corte; `scope` legible con la regla de nombres de la 008 FR-038; auditoría `INTERMITTENCY_WINDOWS_REPORT_GENERATED` con `rows`, `windows`, `slices` y `pairs`, sin secretos (FR-041); conteo y lectura en la misma transacción `REPEATABLE READ`
- [X] T049 [P] [US3] Crear `{ITMT}/api/WindowDaysReportApiTest.java` para `GET /windows/daily/report?format=PDF|XLSX`: cabeceras `Content-Disposition`, `X-Report-Id` y `X-Report-Cut-Off`; nombre `ventanas-intermitencias-{yyyyMMdd-HHmm}`; 400/422 `REPORT_FORMAT_NOT_SUPPORTED`; 422 `PERIOD_INVALID`; el informe contiene todos los grupos aunque la vista tenga varias páginas (US3-2); un editor con estados elegidos recibe exactamente esos (US3-3); el informe queda archivado con tipo `INTERMITTENCY_WINDOWS` (US3-7)
- [X] T050 [P] [US3] Crear `{ITMT}/api/WindowDaysReportParityTest.java`: para el mismo filtro, permisos y corte, los tramos (día, cargador, inicio, fin, minutos, estado) y los totales confirmados por fila y global de la API, del PDF (texto con `PdfTextExtractor`) y del Excel (celdas con POI) coinciden (US2-9, FR-019, FR-028, SC-003, Q9, Q10). La lectura del Excel normaliza cada celda a un valor (hora `HH:mm`, minutos, fecha) sin depender de su tipo, para que la prueba no cambie cuando US4 pase las horas a celdas numéricas (T069); dos descargas con el mismo corte desde la primera y la última página tienen los mismos tramos y totales (SC-004); una ventana corregida después de emitir no cambia el archivo emitido
- [X] T051 [P] [US3] Crear `{ITMT}/infrastructure/report/WindowDaysReportContentTest.java`: encabezado con título «Ventanas de intermitencia KIA por día», período `dd/MM/yyyy al dd/MM/yyyy` (primer día pedido o, si se omitió, el del primer tramo; último día incluido = `to` efectivo menos un día), alcance, estados, zona y corte en ambos formatos (US3-5, FR-022); filas con fecha, código, nombre, comentario autorizado y completo (el de más de 300 caracteres aparece entero en ambos formatos), pares y total (US3-6, FR-023); resumen con filas, ventanas, tramos y total confirmado, y lo no confirmado por estado aparte (FR-024); sin UID/PUK, URL OCPP, disponibilidad estimada, motivos ni «Días-equipo» (FR-032, FR-034)
- [X] T052 [P] [US3] Ampliar `{FITM}/application/windows-facade.spec.ts` y `{FITM}/presentation/windows-page/windows-page.spec.ts`: acciones «Informe PDF» y «Excel» con el patrón del Tablero y Consumo, descarga con los filtros activos sin `page` ni `size`, acciones deshabilitadas o explicadas sin filas (US3-10), mensajes de `REPORT_TOO_LARGE` y `REPORT_NO_DATA`

### Implementación de US3

- [X] T053 [US3] Crear el puerto `{ITM}/application/port/WindowDaysReportRenderer.java` (renderiza un `WindowDayGrid` con su encabezado a PDF o XLSX)
- [X] T054 [US3] Crear `{ITM}/application/service/WindowDaysReportService.java` siguiendo `IntermittencyReportService`: transacción de solo lectura `REPEATABLE READ`, `countInRange` y tope de 50.000, conjunto completo de `WindowDayGridService`, rechazo sin filas, render, perfil, `criteria` con `windowStates`, `scope`, archivo con `ReportArchive.archive` y auditoría (hace pasar T048)
- [X] T055 [P] [US3] Crear `{ITM}/infrastructure/report/WindowDaysPdfRenderer.java` con la presentación corporativa apaisada: encabezado, «Resumen», «Detalle por fecha y cargador» en una tabla de un solo bloque a 8 pt con nombre y comentario completos y salto de línea, y «Notas». Es un paso intermedio: hasta US5 un grupo con muchos pares puede no cumplir FR-026, así que US3 no se publica sin US5
- [X] T056 [P] [US3] Crear `{ITM}/infrastructure/report/WindowDaysExcelRenderer.java` con las hojas «Resumen» y «Ventanas» y las columnas Fecha, Código, Nombre, Comentario, los pares y el total (las celdas numéricas, el congelado y el filtro llegan en US4)
- [X] T057 [US3] Agregar `GET /windows/daily/report` a `{ITM}/api/controller/IntermittencyWindowController.java` con `format`, los filtros de `/windows/daily` y las cabeceras del informe gerencial (hace pasar T049, T050 y T051)
- [X] T058 [US3] Regenerar `sarc-bakend/docs/api/openapi.json` y `{FE}/core/api/generated` como en T030; el diff solo agrega `/windows/daily/report`
- [X] T059 [US3] Agregar `downloadWindowsReport(filtros, format)` a `{FITM}/data-access/intermittency-api.ts` con el `fileSaver` que usa `downloadReport`
- [X] T060 [US3] Agregar las acciones de informe a `{FITM}/application/windows-facade.ts` y `{FITM}/presentation/windows-page/windows-page.ts` con el patrón visual del Tablero y de Consumo (hace pasar T052)
- [X] T061 [US3] Cerrar US3: `code-review` del diff, `security-review` del endpoint de emisión y `verify-and-stop` con la evidencia de Q9, Q10 y Q11

**Checkpoint**: la vista y los dos informes coinciden para el mismo corte; los informes se archivan y se auditan.

---

## Phase 6: User Story 7 - Los permisos por rol se conservan (Priority: P1)

**Goal**: consulta, detalle, emisión y descarga posterior respetan los roles en el servidor, también por acceso directo y tras perder un rol.

**Independent Test**: con la matriz de Q6, cada rol recibe en la vista y en los informes solo lo permitido, y un no editor no abre un informe archivado con contenido operativo.

### Pruebas de US7

- [X] T062 [P] [US7] Crear `{ITMT}/api/WindowDayAccessTest.java` con la matriz de Q6 para `/windows/daily`, `/windows/{id}` y `/windows/daily/report`: Gerente, Supervisor y Asistente reciben solo `CONFIRMED` aunque pidan otros `states` por acceso directo, sin duración provisional, sin comentario de ventanas no confirmadas y con el comentario de las confirmadas (US7-1, US7-3, FR-023); Administrador y Analista eligen estados y ven abiertas, por revisar, de prueba y anuladas (US7-2); roles combinados; detalle igual al de hoy por rol (US7-4); rol retirado entre dos peticiones aplica el permiso nuevo en la siguiente (US7-5); los informes no incluyen la disponibilidad estimada de prueba (US7-6, FR-032)
- [X] T063 [P] [US7] Ampliar `{BT}/modules/reporting/api/IssuedReportAccessApiTest.java` con `INTERMITTENCY_WINDOWS`: un informe `WITH_OPERATIONS` se bloquea con `REPORT_OPERATIONAL_CONTENT_RESTRICTED` y la opción de emitir uno nuevo para quien no lee lo operativo, también si perdió el rol después de emitirlo; uno `OFFICIAL_ONLY` se entrega a todos; una copia con huella alterada no se entrega (US3-8, FR-027)
- [X] T064 [P] [US7] Ampliar `{FITM}/presentation/windows-page/windows-page.spec.ts` y `{FITM}/domain/intermittency-permissions.spec.ts`: el selector de estados solo aparece para Administrador y Analista, y los no editores no ven duración provisional ni estados no confirmados

### Implementación de US7

- [X] T065 [US7] Corregir en `{ITM}/application/service/WindowDayGridService.java`, `{ITM}/domain/policy/WindowDayGridBuilder.java` y `{ITM}/application/service/WindowDaysReportService.java` lo que T062 y T063 detecten: estados efectivos calculados con los roles vigentes en cada petición, comentario filtrado por estado visible y ningún dato reservado en la proyección (FR-029 a FR-031)
- [X] T066 [US7] Ajustar `{FITM}/presentation/windows-page/windows-page.ts` con `{FITM}/domain/intermittency-permissions.ts` para mostrar el selector de estados solo a editores (hace pasar T064)
- [X] T067 [US7] Cerrar US7: `springboot-security` y `security-review` sobre los tres endpoints, `code-review` del diff y `verify-and-stop` con la evidencia de Q4 y Q6

**Checkpoint**: las cuatro historias P1 están completas y probadas juntas.

---

## Phase 7: User Story 4 - Excel con pares ampliables y encabezados fijos (Priority: P2)

**Goal**: el Excel tiene exactamente N pares (máximo real del conjunto), estado y límite por par, horas, fechas y duraciones numéricas, y encabezado e identificación fijos.

**Independent Test**: abrir el Excel con un grupo de 12 ventanas: 12 pares sin pares vacíos, panel congelado en la fila de encabezados y tres columnas, `24:00` numérico y distinto de `00:00`, total igual a la suma de tramos confirmados (Q8).

### Pruebas de US4

- [X] T068 [P] [US4] Crear `{ITMT}/infrastructure/report/WindowDaysExcelRendererTest.java`: exactamente N pares con N el máximo de todo el conjunto (US4-1); columnas en el orden Fecha, Código, Nombre, Comentario, luego Inicio n, Fin n, Estado n y Límite n por par, y al final «Total inactivo confirmado (h:mm)» y «Minutos confirmados»; congelado debajo de los encabezados y a la derecha de Nombre (US4-2); Fecha como fecha `dd/mm/yyyy`, Código como texto con ceros a la izquierda, Inicio y Fin como fracción de día con `[hh]:mm` (`24:00` = 1, `00:00` = 0), Fin vacío en una abierta, total como `[h]:mm` y minutos como entero (US4-3); «Límite n» con el mismo texto que la vista (US4-4); hoja «Resumen» con las cifras del PDF (US4-5); filtro automático sobre los encabezados; comentario completo sin recortar

### Implementación de US4

- [X] T069 [US4] Completar `{ITM}/infrastructure/report/WindowDaysExcelRenderer.java` con las columnas por par, los tipos de celda y formatos de `{SPEC}/contracts/reports.md` (sección Excel), las columnas fijas y el filtro automático usando las opciones de T016 (hace pasar T068)
- [X] T070 [US4] Cerrar US4: `code-review` del diff y `verify-and-stop` con la evidencia de Q8, abriendo el archivo sintético en Excel o LibreOffice para comprobar el congelado y que `24:00` se usa en una fórmula

**Checkpoint**: el Excel es utilizable para filtrar, ordenar y calcular, y sigue en paridad con la vista (T050).

---

## Phase 8: User Story 5 - PDF apaisado con bloques de continuación (Priority: P2)

**Goal**: el PDF elige el mayor tamaño de letra que deja todos los pares en una línea y, si no cabe, continúa en bloques a 7 pt (6 pt solo si ni un par cabe) con numeración consecutiva, identificación repetida y cada par junto.

**Independent Test**: un PDF con un grupo de 12 ventanas sale en bloques con «Continuación: pares a a b», encabezados repetidos, el total solo en el último bloque del grupo, ninguna letra bajo 6 pt y las 12 ventanas presentes (Q7, SC-009).

### Pruebas de US5

- [X] T071 [P] [US5] Crear `{ITMT}/infrastructure/report/WindowDaysPdfRendererTest.java`: un conjunto que cabe sale en un bloque al mayor tamaño de `[8, 7, 6]` (US5-2); el grupo de 12 sale en bloques a 7 pt con `cap = max(1, floor((778 − W_id) / W_par(7)))`, numeración consecutiva entre bloques, fecha, código y nombre repetidos, comentario solo en el bloque 1, encabezados repetidos en cada página y rótulo de continuación (US5-3, US5-5); ningún inicio separado de su fin (US5-4); total una sola vez en el último bloque y «continúa» en los anteriores (US5-5); las 12 ventanas presentes y ninguna omitida (US5-6); ningún texto del cuerpo bajo 6 pt (US5-7); nombre y comentario completos, sin recorte, con salto de línea dentro de su celda (el comentario de más de 300 caracteres aparece entero); una fila alta que cabe en una página pasa entera a la siguiente, y una fila de 12 comentarios distintos de 500 caracteres se parte entre páginas con todas sus horas de inicio y fin en la primera parte, la parte siguiente rotulada «(continúa: dd/MM/yyyy · código · nombre)» y sin perder texto (FR-021, FR-023, contrato paso 6); apaisado y con la presentación corporativa (US5-1)

### Implementación de US5

- [X] T072 [US5] Implementar el algoritmo de bloques de `{SPEC}/contracts/reports.md` (sección PDF, pasos 1 a 10) en `{ITM}/infrastructure/report/WindowDaysPdfRenderer.java`, con la medida de texto y la tabla de tamaño explícito de T017 (hace pasar T071)
- [X] T073 [US5] Cerrar US5: `code-review` del diff y `verify-and-stop` con la evidencia de Q7, revisando a ojo el PDF sintético de 12 ventanas y uno con nombres y comentarios largos

**Checkpoint**: el PDF incluye todas las ventanas con letra legible y sigue en paridad con la vista (T050).

---

## Phase 9: User Story 6 - Tablero sin «Días-equipo» y con indicadores legibles (Priority: P2)

**Goal**: el Tablero y las emisiones nuevas no tienen «Días-equipo»; los cinco indicadores restantes conservan su cálculo y se leen completos a cualquier ancho y en ambos temas; lo ya archivado no cambia.

**Independent Test**: abrir el Tablero con cada rol a 360 y 1440 px y ver cinco tarjetas legibles; emitir PDF y Excel desde el Tablero sin ninguna mención de «Días-equipo»; descargar un informe archivado antes y comprobar la misma huella (Q12 a Q15).

### Pruebas de US6

- [X] T074 [P] [US6] Ajustar `{ITMT}/domain/policy/IntermittencyCalculatorTest.java` y `{ITMT}/api/IntermittencySummaryApiTest.java`: `official` ya no tiene `pointDays`; `minutes`, `affectedPoints`, `windows`, `recurrentPoints` y `averageMinutes` son iguales a los de antes para el mismo período y corte (US6-8, FR-038, Q14); `byPoint[].days`, `top[].days` y `recurrence` sin cambios (FR-035)
- [X] T075 [P] [US6] Ajustar `{ITMT}/infrastructure/report/IntermittencyPdfRendererTest.java`, `{ITMT}/infrastructure/report/IntermittencyExcelRendererTest.java` e `{ITMT}/api/IntermittencyReportConsistencyTest.java`: cinco tarjetas en el PDF, resumen ejecutivo reformulado sin la cláusula y sin frases incompletas, hoja «Resumen» sin la fila, y ningún texto del PDF ni celda del Excel con `Días-equipo`, `días-equipo` o `día-equipo` comparando sin mayúsculas ni tildes (US6-6, FR-034, Q12). Reutilizar `{ITMT}/infrastructure/report/IntermittencyReportSamples.java`
- [X] T076 [P] [US6] Crear `{BT}/modules/reporting/api/IssuedReportAccessApiTest.java`: un informe `INTERMITTENCY` archivado antes del cambio con «Días-equipo» (bytes sintéticos de prueba) se descarga idéntico byte a byte y con la misma huella (US6-7, FR-036, Q13)
- [X] T077 [P] [US6] Ajustar `{FITM}/presentation/dashboard-page/dashboard-page.spec.ts` y `{FITM}/testing/summary-fixtures.ts`: exactamente cinco indicadores para todos los roles, ninguno «Días-equipo» (US6-1), cifra y unidad en un mismo elemento `nowrap` (US6-3), modificador `kpi-grid--readable` presente

### Implementación de US6

- [X] T078 [US6] Retirar `pointDays` de `Official` en `{ITM}/domain/policy/IntermittencyCalculator.java` y de `{ITM}/api/response/IntermittencySummaryResponse.java`, sin tocar `CoverageBlocks.pointDays`, que es otro concepto (research R11) (hace pasar T074)
- [X] T079 [US6] Quitar la tarjeta, reescribir el resumen ejecutivo según `{SPEC}/contracts/dashboard.md` §2 y ordenar las cinco tarjetas en filas de 3 y 2 en `{ITM}/infrastructure/report/IntermittencyPdfRenderer.java`; quitar la fila de la hoja «Resumen» en `{ITM}/infrastructure/report/IntermittencyExcelRenderer.java`; revisar `{ITM}/infrastructure/report/IntermittencyLabels.java` e `{ITM}/infrastructure/report/IntermittencyReports.java` por menciones restantes (hace pasar T075 y T076)
- [X] T080 [US6] Regenerar `sarc-bakend/docs/api/openapi.json` y `{FE}/core/api/generated` como en T030; el diff solo retira `pointDays` de `OfficialIndicators`
- [X] T081 [US6] Quitar la tarjeta «Días-equipo» y su condición de `{FITM}/presentation/dashboard-page/dashboard-page.html`, y agregar el modificador local `kpi-grid--readable` en `{FITM}/presentation/dashboard-page/dashboard-page.scss` (`repeat(auto-fit, minmax(min(100%, 11.5rem), 1fr))`, cifra y unidad con `white-space: nowrap`, etiquetas completas con `overflow-wrap: normal`, `hyphens: manual` y `text-wrap: balance`, `.kpi-tile` y tokens `--mat-sys-*` intactos), sin tocar `{FE}/shared/ui/_dashboard.scss` (hace pasar T077)
- [X] T082 [US6] Buscar con `git grep -niE "d[ií]as?-equipo|pointDays"` en `sarc-bakend/src`, `sarc-frontend/src` y `sarc-bakend/docs/api/openapi.json`, y dejar solo `CoverageBlocks.pointDays` y las menciones históricas de specs y documentos
- [X] T083 [US6] Cerrar US6: `impeccable` (critique y audit) del Tablero con capturas a 360, 390, 768, 1024 y 1440 px en claro y oscuro, `code-review` del diff y `verify-and-stop` con la evidencia de Q12 a Q15

**Checkpoint**: las siete historias están completas y probadas por separado.

---

## Phase 10: Polish & Cross-Cutting Concerns

**Purpose**: regresión, rendimiento, revisión en navegador, documentación y validación previa a la publicación.

- [X] T084 [P] Crear `{ITMT}/api/Feature011PerformanceBench.java`, activo solo con `-Dsarc.qa.perf011=true` como `Feature008PerformanceBench`: la vista con unas 6.000 ventanas sintéticas responde en menos de 1 s en el servidor y un informe de 50.000 ventanas termina en menos de 30 s sin agotar memoria (plan, Performance Goals)
- [X] T085 [P] Ampliar la revisión en navegador del proyecto (`{BT}/Feature008BrowserSandbox.java` o un `{BT}/Feature011BrowserSandbox.java` vecino con `@EnabledIfSystemProperty`) para Q15 y Q16: Ventanas y Tablero a 360, 390, 768, 1024 y 1440 px en claro y oscuro, teclado, foco visible, identificación fija al desplazarse (SC-005) y los tableros de Consumo, Inventario, Uptime e Incidencias sin diferencias (FR-039)
- [X] T086 Comprobar que `git diff --stat` no toca `{FE}/shared/ui/_dashboard.scss`, ninguna migración de `sarc-bakend/src/main/resources/db/migration`, `GET /windows` ni los módulos de Usuarios, Inventario, Consumo, Uptime e Incidencias (FR-039, FR-040)
- [X] T087 Ejecutar los escenarios Q1 a Q16 de `{SPEC}/quickstart.md` con los datos sintéticos y anotar el resultado de cada uno en su matriz de trazabilidad. Para SC-005, hacer una revisión con una persona: diez filas de más de cinco pares, desplazamiento horizontal, y medir si identifica fecha y cargador de una hora en menos de 5 s sin errores. Registrar el resultado, o, si no hay nadie disponible, el seguimiento aceptado, en un archivo nuevo `{SPEC}/evidencias/revision-humana-sc005.md`, como permiten los Assumptions de la spec
- [X] T088 Ejecutar la regresión completa: `./mvnw.cmd test` en `sarc-bakend/` (incluye ArchUnit y `OpenApiContractTest` sin `-Dopenapi.update`) y `npm test -- --watch=false`, `npm run lint`, `npm run format:check` y `npm run build` en `sarc-frontend/`; comparar con la línea base de T001 (SC-010) y cerrar los puertos 8080, 4200 y 5432 que queden abiertos
- [X] T089 [P] Actualizar el estado de CC-PRD-011-20261129 en `documents/control-cambios-prd.md` a «Implementada, pendiente de publicación», con las pruebas que la sustentan
- [X] T090 [P] Revisar que `specs/008-intermitencias-kia/spec.md` no necesita edición (la 011 declara qué sustituye de su FR-033 y del escenario 1 de su US4) y anotar la referencia cruzada en `{SPEC}/checklists/requirements.md` si hace falta
- [X] T091 Preparar la validación previa a la publicación de la Feature 007 (Q17): candidato desde CI verde de `main`, ensayo sin datos de producción y lista de comprobación posterior. No se publica sin la aprobación del responsable (FR-042)
- [X] T092 Cierre: `code-review` sobre el diff completo de la feature y `verify-and-stop` con la evidencia de T087 y T088

---

## Dependencies & Execution Order

### Dependencias entre fases

- **Setup (fase 1)**: sin dependencias. T001 va primero; T002 a T004 en paralelo.
- **Foundational (fase 2)**: depende de T002. Bloquea todas las historias.
- **US1 (fase 3)**: depende de la fase 2. Es el MVP.
- **US2 (fase 4)**: depende de US1 (usa la vista y `WindowDayGridService`). Su parte de detalle (T039, T041 a T043, T046) solo necesita la fase 2.
- **US3 (fase 5)**: depende de US1 (`WindowDayGridService`) y de T016 a T019. Se beneficia de US2 para la paridad de medianoche en T050.
- **US7 (fase 6)**: depende de US1 y US3 (prueba los tres endpoints).
- **US4 (fase 7)** y **US5 (fase 8)**: dependen de US3 (completan sus renderers). Son independientes entre sí.
- **US6 (fase 9)**: depende solo de la fase 2 en lo funcional (no usa la vista agrupada); puede hacerse en paralelo con US1 a US5 si se coordinan los archivos compartidos.
- **Polish (fase 10)**: depende de todas las historias.

### Dentro de cada historia

- Pruebas primero; deben fallar antes de implementar.
- Proyecciones y dominio, luego servicio, luego endpoint, luego regeneración de contratos, luego frontend.
- Cada historia cierra con su tarea de revisión.

### Archivos compartidos (no paralelizar entre historias)

| Archivo | Tareas |
|---------|--------|
| `{ITM}/api/controller/IntermittencyWindowController.java` | T029, T057 |
| `sarc-bakend/docs/api/openapi.json` y `{FE}/core/api/generated` | T030, T044, T058, T080 |
| `{FITM}/data-access/intermittency-api.ts` | T031, T059 |
| `{FITM}/application/windows-facade.ts` y su `.spec.ts` | T023, T033, T052, T060 |
| `{FITM}/presentation/windows-page/windows-page.ts` y su `.spec.ts` | T026, T036, T052, T060, T064, T066 |
| `{FITM}/presentation/window-day-table/*` | T024, T034, T040, T045 |
| `{FITM}/domain/window-days.ts` y su `.spec.ts` | T022, T032, T040, T045 |
| `{ITM}/application/service/WindowDayGridService.java` | T027, T065 |
| `{ITM}/infrastructure/report/WindowDaysExcelRenderer.java` | T056, T069 |
| `{ITM}/infrastructure/report/WindowDaysPdfRenderer.java` | T055, T072 |

Las regeneraciones de OpenAPI se hacen en serie, una por historia, para que cada diff muestre solo su cambio.

## Parallel Example

```text
# Fase 2, pruebas a la vez (archivos distintos):
T005 PeriodSlicerTest · T006 WindowDayGridBuilderTest · T007 WindowRangeCountTest
T008 CorporateWorkbookTest · T009 CorporatePdfTest · T010 ReportPublicationTest · T011 IssuedReportKindsTest

# Fase 2, implementación compartida a la vez:
T016 CorporateWorkbook · T017 CorporatePdf · T018 ReportPublication · T019 IssuedReportKinds · T020 issued-report.ts

# US1, pruebas a la vez:
T021 WindowDayGridApiTest · T022 window-days.spec · T023 windows-facade.spec
T024 window-day-table.spec · T025 window-day-cards.spec · T026 windows-page.spec

# US3, pruebas a la vez:
T048 WindowDaysReportServiceTest · T049 WindowDaysReportApiTest · T050 WindowDaysReportParityTest · T051 WindowDaysReportContentTest

# Después de US3, en paralelo:
US4 (T068 a T070) · US5 (T071 a T073)

# US6 con otra persona desde el fin de la fase 2:
T074 · T075 · T076 · T077 a la vez; luego T078 a T083 (T080 en serie con las demás regeneraciones)
```

## Implementation Strategy

### MVP (US1 + US2)

1. Fases 1 y 2.
2. US1: la vista agrupada con pares sin tope y paginación por grupos.
3. US2: reparto por medianoche visible en la vista y en el detalle.
4. **Parar y validar** con Q1, Q2, Q3, Q5 y Q16. Es la mejora de lectura que pide la spec, aunque todavía sin informes.

### Entrega incremental

1. MVP (US1 + US2).
2. US3 + US7: informes desde Ventanas con permisos; cierra todas las P1.
3. US4 y US5: calidad del Excel y del PDF. US3 no se publica sin US5, porque su PDF de un solo bloque (T055) no cumple FR-026 con grupos de muchos pares.
4. US6: Tablero sin «Días-equipo» (puede adelantarse porque es independiente).
5. Fase 10: regresión, rendimiento, revisión en navegador y validación previa a la publicación.

Cada incremento deja verdes todas las pruebas existentes y no rompe la historia anterior.

## Cobertura de requisitos

| Requisito | Tareas |
|-----------|--------|
| FR-001 a FR-003 (fila por día y cargador, orden de campos, pares sin tope) | T006, T013, T014, T021, T024, T027, T028, T029, T034, T036 |
| FR-004 (número, horas y estado legible por par) | T022, T024, T032, T034 |
| FR-005 (orden de filas y de pares) | T006, T014, T021 |
| FR-006, FR-007 (filtros por día del tramo, paginación por grupos) | T006, T014, T021, T023, T027, T033, T036 |
| FR-008 (identificación fija, tarjetas) | T024, T025, T034, T035, T085 |
| FR-009 (detalle desde el par, tramos en el detalle) | T026, T036, T039, T041, T042, T043, T046 |
| FR-010, FR-011 (corte visible, carga, vacío, error) | T021, T023, T026, T036 |
| FR-012 (accesibilidad, responsive, sistema de diseño) | T024, T034, T037, T085 |
| FR-013 a FR-017 (reparto, minutos enteros, límites, abiertas, filtro de un día) | T005, T012, T038, T040, T045 |
| FR-018 (total solo confirmado) | T006, T014, T038 |
| FR-019 (mismo reparto en los tres canales) | T027, T050 |
| FR-020, FR-021 (acciones, conjunto completo) | T049, T052, T054, T057, T059, T060 |
| FR-022 a FR-024 (encabezado, filas, comentario en vista e informes, resumen) | T006, T022, T024, T025, T032, T034, T035, T051, T055, T056, T071 |
| FR-025 (Excel) | T008, T016, T068, T069 |
| FR-026 (PDF en bloques) | T009, T017, T071, T072 |
| FR-027 (archivo y acceso posterior) | T010, T011, T018, T019, T020, T048, T049, T063 |
| FR-028 (paridad y tope de 50.000) | T007, T015, T048, T050 |
| FR-029 a FR-031 (permisos en el servidor) | T021, T062, T064, T065, T066, T067 |
| FR-032 (sin disponibilidad estimada, UID/PUK ni OCPP) | T051, T062 |
| FR-033 (cinco indicadores) | T074, T077, T078, T081 |
| FR-034 (sin «Días-equipo» en emisiones nuevas) | T051, T075, T079, T082 |
| FR-035 («Días afectados» y recurrentes intactos) | T074, T078 |
| FR-036 (archivados intactos) | T076 |
| FR-037 (tarjetas legibles) | T077, T081, T083, T085 |
| FR-038 (cálculo de los cinco igual) | T074 |
| FR-039 (otros tableros sin cambios) | T081, T085, T086 |
| FR-040 (aditiva) | T030, T033, T086 |
| FR-041 (auditoría) | T048, T054 |
| FR-042 (publicación por la Feature 007) | T091 |
| SC-001 | T021, T068, T071 |
| SC-002 | T005, T038 |
| SC-003 | T050 |
| SC-004 | T021, T049 |
| SC-005 | T037, T085, T087 |
| SC-006 | T062, T063 |
| SC-007 | T075, T076, T082 |
| SC-008 | T074, T081, T083 |
| SC-009 | T071 |
| SC-010 | T001, T088 |

## Notes

- [P] = archivos distintos y sin dependencias pendientes.
- [Story] enlaza cada tarea con su historia para trazarla.
- Cada historia se completa y se prueba por separado.
- Se comprueba que las pruebas fallan antes de implementar.
- Se cierra la historia en su checkpoint antes de seguir.
- Se evitan tareas vagas, conflictos en el mismo archivo y dependencias entre historias que rompan su independencia.
