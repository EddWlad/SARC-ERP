# Investigación: Ventanas e informes de intermitencias KIA

**Feature**: `011-ventanas-informes-intermitencias` | **Fecha**: 2026-11-29 | **Spec**: [spec.md](spec.md)

Cada decisión cita los archivos del repositorio que la sustentan. No quedaban marcadores `NEEDS CLARIFICATION` en la spec; las dudas abiertas eran de diseño y se resuelven aquí.

## R1. Dónde filtrar, repartir y agrupar

**Decisión**: tres pasos, todos en la capa de aplicación y dominio, sin lógica temporal en SQL.

1. Filtrar por intersección con `WindowRepository.findInRange(equipmentIds, from, to, cutOff, states)`. Ya existe, ya expresa `start_at < to AND coalesce(end_at, cutOff) > from` y ordena por `start_at, id`.
2. Repartir cada evento en tramos diarios con `PeriodSlicer`. Se amplía con un método que devuelve, además de los minutos, el inicio y el fin de cada tramo (hoy `byDay` solo devuelve `DaySlice(day, minutes)`).
3. Agrupar los tramos por (día, punto), ordenar y paginar los grupos en memoria.

Un servicio nuevo, `WindowDayGridService`, orquesta los tres pasos y es la única fuente de la vista, el PDF y el Excel.

**Evidencia**:

- `modules/intermittency/domain/repository/WindowRepository.java`: contrato de `findInRange` y de `search` (el `search` actual pagina eventos, no grupos).
- `modules/intermittency/domain/policy/PeriodSlicer.java`: el bucle de `byDay` ya recorta en las medianoches locales con `day.plusDays(1).atStartOfDay(zone)`, trata el fin abierto con `min(corte, hasta)` y produce minutos enteros. Los tramos de esta feature son exactamente esas porciones.
- `application/service/IntermittencySummaryService` (`confirmedPortions`) y `IntermittencyReportService` ya reparten con ese mismo slicer, así que el Tablero y la vista nueva usan una sola regla temporal (spec 008 FR-013).
- `V018__intermitencias_kia.sql`: `itm_window` guarda `start_at`/`end_at` en `TIMESTAMPTZ` con segundos en cero y `duration_minutes`; no existe tabla de tramos y no hace falta.

**Alternativas descartadas**:

- *Repartir con `generate_series` o `LATERAL` en SQL*: duplicaría la regla temporal en SQL, contra el principio II de la constitución (ninguna regla de negocio vive solo en una función SQL), y no la compartirían el PDF ni el Excel.
- *Tabla persistida de tramos (por trigger o por escritura)*: obliga a una migración, a mantener sincronía con correcciones, cierres y anulaciones, y a recalcular las ventanas abiertas cada día. Solo se justificaría con millones de ventanas.
- *Paginar eventos y agrupar después*: parte un grupo entre páginas y viola FR-007.

## R2. Semántica de rango y corte

La API conserva los parámetros actuales de `GET /windows`: `from` y `to` son días `LocalDate`, `from` inclusivo y `to` exclusivo, y el frontend suma un día al «último día (incluido)» (`windows-facade.ts`, `addDays`). Así no cambia la semántica que ya conocen los consumidores.

| Caso | Resultado |
|------|-----------|
| `from` y `to` presentes | Se consulta `[inicio(from), inicio(to))` en `America/Guayaquil` (`OperatingZone.startOf`). |
| `from` omitido | Sin límite inferior. Se usa `Instant.EPOCH` como centinela de la consulta; el recorte de cada tramo parte de `max(inicio de la ventana, from)`, así que no se recorre un día antes de la primera ventana. |
| `to` omitido | `inicio(día del corte + 1)`. Incluye el día del corte completo y nada futuro (FR-021b de la 008 impide ventanas futuras). |
| Último día = hoy | Incluido. Un tramo del día en curso termina a la hora del corte si la ventana está abierta, o en su fin real si está cerrada. |
| Fin exactamente a medianoche | La ventana `25 23:50` a `26 00:00` produce solo el tramo del 25 (10 min, termina a las 24:00). No crea tramo de 0 minutos el 26, porque el bucle del slicer termina cuando `cursor == límite`. |
| Inicio exactamente a medianoche | El tramo empieza a las 00:00 y no se marca como «viene del día anterior». |
| Ventana de varios días | Un tramo por día; los intermedios van de 00:00 a 24:00 con 1.440 min. |
| Ventana abierta | Tramos desde su inicio (o desde `from`) hasta el día del corte. El último termina en la hora del corte, no tiene hora de fin, lleva «cierre pendiente» y sus minutos son provisionales. |
| Caso base | `25 23:50` a `26 00:20`: tramo del 25 de 10 min (23:50 a 24:00) y del 26 de 20 min (00:00 a 00:20). Con filtro solo del 26 sale solo el tramo de 20. Con filtro solo del 25, el de 10. |

**Marcas de continuidad** (por tramo, calculadas en la proyección y no guardadas):

- `continuesFromPreviousDay` = inicio real de la ventana anterior al inicio del día.
- `continuesIntoNextDay` = fin real posterior al fin del día; para una ventana abierta, el día del tramo es anterior al día del corte.
- `pendingClose` = ventana abierta (estado `OPEN`) y es el tramo del día del corte.

Los límites de día se rotulan siempre con texto (FR-015). Una ventana cerrada que termina justo a las 24:00 muestra «24:00» sin marca de continuidad.

El **corte** es `Instant.now(clock)` al iniciar la petición (mismo reloj que `WindowReadService`). Se devuelve en la respuesta y la vista lo muestra (FR-010). El corte solo afecta a las ventanas abiertas; para las cerradas el resultado depende solo de los datos.

## R3. Orden y paginación sobre grupos

**Decisión**: leer el conjunto autorizado una vez, construir los grupos, ordenarlos con un comparador total y devolver `[page·size, page·size+size)`. El contador es el número de grupos.

Comparador de grupos (FR-005): día ascendente; nombre actual del cargador sin distinguir mayúsculas ni tildes (`Collator` en `es` con fuerza PRIMARY); código, con los nulos al final; id del punto como desempate final. Dentro de un grupo: inicio de la ventana, fin (abierta al final) e id de la ventana.

**Costo, con el esquema real**:

- Volumen declarado en la spec 008: unos 80 puntos y 250 a 500 ventanas por quincena, unas 6.000 al año.
- Índices de `itm_window`: `ix_itm_window_equipment_start`, `ix_itm_window_start`, `ix_itm_window_end`, `ix_itm_window_state` y la exclusión GiST parcial `ex_itm_window_overlap` (solo `state <> 'ANNULLED'`). Con tablas de decenas de miles de filas, el predicado de intersección es un barrido corto; no se agregan índices.
- Peor caso de grupos: 80 puntos × 366 días = 29.280 grupos al año; sin límites de fecha y con varios años, del orden de 10^5. Cabe en memoria como lista de registros pequeños y se ordena en milisegundos.
- Ventana abierta antigua: produce un tramo por día hasta el corte (por ejemplo 200 tramos para una abierta de 200 días). Está acotada por los días transcurridos y por el rango pedido, porque el recorte parte de `max(inicio, from)`.
- Se descarta cualquier tope de tramos: la regla de negocio del tope cuenta ventanas (spec Q3) y el costo real de tramos no lo justifica con estos volúmenes.

**Alternativa descartada**: paginar en SQL con `DENSE_RANK` sobre (día, punto) generado con `LATERAL`: complica la consulta, duplica la regla temporal (R1) y no sirve a los informes.

## R4. Proyección común y representación

Tres niveles, solo el primero persistido:

| Nivel | Qué es | Vida |
|-------|--------|------|
| Evento | `IntermittencyWindow` (`itm_window`) | Persistido, sin cambios |
| Tramo diario | `WindowDaySlice`: `windowId`, `state`, día, inicio y fin del tramo, minutos, marcas | Proyección en memoria |
| Fila agrupada | `WindowDayRow`: día, punto, tramos ordenados, `confirmedMinutes` | Proyección en memoria |

Detalle en [data-model.md](data-model.md). La identidad estable del tramo es `(windowId, día)`; no se persiste ni se expone como recurso.

**Detalle desde cualquier tramo**: cada tramo lleva `windowId`; el cliente abre `GET /windows/{id}` (sin cambios de permiso: un no editor solo ve confirmadas y recibe 404 en las demás, `WindowReadService.detail`). El detalle recibe un campo aditivo `dailySlices` con todos los tramos de la ventana hasta el corte, calculados con el mismo slicer. Así el detalle muestra el inicio y el fin reales y los límites de cada tramo (FR-009).

## R5. Paridad entre vista, PDF y Excel

**Decisión**: una sola operación de lectura, `WindowDayGridService.read(query)`, devuelve la lista completa de filas ya ordenadas y con totales. La vista toma una página de esa lista; el PDF y el Excel reciben la lista completa. Ningún canal repite el reparto ni el orden.

**Cómo se comprueba** (ver [quickstart.md](quickstart.md), escenarios Q9 y Q10):

- Prueba de integración con reloj fijo y datos sintéticos: se pide la vista página por página, se concatenan las filas y se comparan con las filas que se leen del PDF (texto extraído) y del Excel (celdas) para los mismos filtros, permisos y corte. Se comparan los tramos (día, punto, inicio, fin, minutos, estado) y los totales confirmados por fila y global.
- Invariante: `suma de minutos de tramos de una ventana == duración total` y `suma de totales de fila == total confirmado del informe`.

**Si los datos cambian entre la consulta y la emisión**: la vista y el informe no comparten instantánea. El informe lee su propia instantánea (`REPEATABLE READ`, como `IntermittencyReportService`) con su propio corte y declara ese corte. La paridad se garantiza para el mismo corte y los mismos datos; con datos distintos, cada canal es coherente consigo mismo. La spec ya lo asume (FR-028) y la vista muestra su corte para poder comparar.

## R6. Contratos y consumidores

| Cambio | Tipo | Justificación |
|--------|------|---------------|
| `GET /api/v1/intermittency/windows/daily` (lectura agrupada) | Nuevo | Aditivo. |
| `GET /api/v1/intermittency/windows/daily/report` (PDF o Excel) | Nuevo | Aditivo. |
| `GET /api/v1/intermittency/windows` (lista plana) | Sin cambios | La usan `open-windows-facade.ts` y `review-facade.ts` (cuatro llamadas). Cambiarla rompería esas pantallas. |
| `WindowDetailResponse.dailySlices` | Campo aditivo | Un cliente antiguo lo ignora. |
| `OfficialIndicators.pointDays` | **Se retira** | Ver R11. |

`OpenApiContractTest` obliga a regenerar `sarc-bakend/docs/api/openapi.json` (`-Dopenapi.update=true`) y `npm run api:types` regenera los tipos de `sarc-frontend/src/app/core/api/generated`. Contratos detallados en [contracts/](contracts/).

## R7. Emisión, archivo y «Informes emitidos»

**Decisión**: nuevo tipo de informe emitido `INTERMITTENCY_WINDOWS`, rotulado «Ventanas de intermitencia», distinto del `INTERMITTENCY` gerencial.

**Evidencia**:

- `reporting/domain/model/IssuedReportKinds.java`: `restrictable(kind)` solo reconoce `CONSUMPTION` e `INTERMITTENCY`; el nuevo tipo se agrega ahí.
- `reporting/application/service/IssuedReportService.download`: bloquea la copia si el tipo es restringible, el perfil no es `OFFICIAL_ONLY` y el rol vigente no puede leer lo operativo. Verifica la huella SHA-256 antes de entregar. Esto cubre el acceso posterior y la pérdida del permiso (los roles se leen al descargar, no al emitir).
- `V007__correcciones_qa.sql`: `report_issued.kind` es `VARCHAR(30)`; `INTERMITTENCY_WINDOWS` mide 22. `V011` ya tiene `content_profile`, `cut_off` y `criteria JSONB`. **No se necesita migración.**
- `ReportArchiveService` audita `{KIND}_REPORT_GENERATED` (`INTERMITTENCY_WINDOWS_REPORT_GENERATED`).
- `ReportPublication`: valida claves permitidas y formas de los criterios. Se agrega la clave `windowStates` (lista de códigos de `WindowState` separados por comas, validados). `from` y `to` son obligatorios en el modo `ACTUAL_RANGE`; el informe fija el rango efectivo (R2) con `from` = el pedido o el día del primer tramo, y `to` = el pedido o el día siguiente al del corte.
- `frontend features/reports/domain/issued-report.ts`: se agrega `INTERMITTENCY_WINDOWS: 'Ventanas de intermitencia'` en `ReportKind` y `KIND_LABELS`; el filtro por tipo de «Informes emitidos» ya admite códigos nuevos (`[A-Z_]{1,30}`).

**Perfil de acceso**: `WITH_OPERATIONS` si el contenido incluye algún tramo no confirmado (y por tanto su comentario); `OFFICIAL_ONLY` si todo el contenido es de ventanas confirmadas. Se decide por el contenido real del informe, no por el permiso de quien lo emite, para que un editor que solo pida confirmadas emita un informe que cualquier rol pueda reabrir (spec Q1, US3-8).

**Autorización de consulta, detalle, emisión y descarga**: se calcula en el servidor con los roles vigentes en cada petición (`IntermittencyReadAccess.canReadOperational`, que lee `CurrentActor` y por eso cubre roles combinados). Un no editor recibe siempre `CONFIRMED`, pida lo que pida, igual que `WindowReadService.list`.

**Comentario frente a datos reservados** (spec Q1): el comentario de una ventana confirmada ya lo ve todo rol en `WindowResponse`; el de una no confirmada solo llega a editores porque esos estados no llegan a otros roles. Motivos de revisión, justificaciones, revisiones y procedencia de lote nunca entran en la proyección agrupada ni en los informes.

## R8. Excel

**Decisión**: una hoja «Ventanas» ancha y una hoja «Resumen». Los pares se dimensionan con el máximo real del conjunto completo, no del primer bloque ni de cinco.

**Evidencia del generador vigente**: `shared/report/CorporateWorkbook.write` (a) fija solo filas (`createFreezePane(0, fila)`), (b) escribe todo número como `double` sin formato y (c) no tiene tipo fecha ni hora. Debe ampliarse de forma compatible: una sobrecarga `sheet(name, title, headers, rows, SheetOptions)` con `freezeColumns` y un formato por columna. Los usos actuales de `sheet(name, title, headers, rows)` no cambian.

**Columnas** (siguen el libro operativo `documents/plantillas/Intermitencias 25-11-2026_27-11-2026.xlsx`, ampliadas): Fecha, Código, Nombre, Comentario, por cada par `n` las columnas Inicio n, Fin n, Estado n y Límite n, y al final Total inactivo confirmado (h:mm) y Minutos confirmados.

**Representación de horas** (verificada con el POI del proyecto, ver más abajo):

| Valor | Celda | Formato |
|-------|-------|---------|
| Fecha | Serie de fecha de Excel (`DateUtil.getExcelDate(LocalDate)`) | `dd/mm/yyyy` |
| Hora de inicio o de fin de tramo | Fracción de día: `minutoDelDía / 1440` | `[hh]:mm` |
| `00:00` | `0` | `[hh]:mm` muestra `00:00` |
| `24:00` | `1` | `[hh]:mm` muestra `24:00`; con `hh:mm` sería `00:00`, por eso el formato lleva corchetes |
| Total confirmado (duración) | Fracción de día: `minutos / 1440` | `[h]:mm` (acumula más de 24 h) |
| Minutos | Entero | General |
| Fin de ventana abierta | Celda vacía | Estado n = «Abierta» y Límite n = «Cierre pendiente (provisional h:mm)» |

**Verificación hecha en esta fase**: con el classpath de Maven del backend se escribió una hoja de prueba con POI y el formato `[h]:mm`; al leerla con `DataFormatter` el valor `0.0` se muestra `0:00`, `1.0` se muestra `24:00`, `23/24` se muestra `23:00` y `1.5` se muestra `36:00`; un `createFreezePane(3, 1)` deja `col=3, row=1` en la información del panel. Se usará `[hh]:mm` para las horas (con cero inicial) y `[h]:mm` para duraciones. La prueba definitiva queda como T-prueba en `quickstart.md` (Q8), con el generador real y un libro completo.

**Encabezados fijos**: la fila de encabezados de la hoja es la quinta (`HEADER_ROW = 4`, índice 0); se congelan esa fila y las tres primeras columnas.

## R9. PDF apaisado y bloques de continuación

**Decisión**: el cálculo de pares por bloque es determinista y se hace sobre el conjunto completo.

**Evidencia**: `CorporatePdf` usa `PageSize.A4.rotate()` con márgenes de 32 pt (ancho útil 778 pt), `BODY` y las celdas de tabla en 8 pt fijos y `table(headers, rows, widths)` sin parámetro de tamaño. Se agrega `gridTable(headers, rows, relativeWidths, fontSize)` y la medida de texto con `BaseFont.getWidthPoint`.

**Algoritmo** (contrato completo en [contracts/reports.md](contracts/reports.md)):

1. `N` = máximo de pares de cualquier fila del conjunto.
2. Ancho de identificación fijo: fecha, código, nombre (con comentario debajo si aplica) y total.
3. Para tamaños de letra candidatos `[8, 7, 6]`, el ancho de un par es `2 × (ancho(«24:00») + ancho(etiqueta de estado más larga que aparezca) + relleno)`. Se elige el mayor tamaño tal que `N` pares caben en `778 − identificación`. Si cabe con alguno, no hay bloques.
4. Si no cabe ni a 6 pt, se trabaja a 7 pt, que es más legible que el mínimo de la spec (6 pt) y deja el mínimo como piso, y la capacidad es `floor((778 − identificación)/anchoPar)` pares por bloque, con mínimo 1.
5. Bloque 1: todas las filas con los pares `1..cap`. Bloque `k`: solo las filas con más de `(k−1)·cap` pares, con fecha, código y nombre repetidos (el comentario solo va en el bloque 1) y los pares `(k−1)·cap+1 .. k·cap`, rotulado «Continuación: pares a a b». Cada par es una unidad de columnas dentro de la misma fila de la tabla, por lo que nunca se parte; una fila pasa entera a la página siguiente, y solo la que supera una página completa se parte, con las horas juntas en la primera parte (ver «Nombres y comentarios largos»).
6. El total confirmado solo aparece en el último bloque de cada grupo; antes dice «continúa».
7. El rotulado «Inicio n / Fin n» usa numeración consecutiva entre bloques.

**Nombres y comentarios largos**: el nombre ocupa su celda con salto de línea; el comentario va en una segunda línea de esa misma celda en un gris más claro, completo y con salto de línea, igual que en el Excel (FR-021 y FR-023 no permiten recortarlo; ajuste del 2026-11-29 tras `/speckit-analyze`). Como va dentro de la celda de identificación, de ancho fijo, un comentario largo hace la fila más alta pero no quita ancho a los pares. Una fila que no cabe en lo que resta de la página pasa entera a la siguiente (OpenPDF `setSplitLate(true)`). Como `itm_window.comment` admite 500 caracteres (V018), una fila de 12 comentarios distintos puede superar una página completa; solo esa fila se parte (`setSplitRows(true)`), con las celdas alineadas arriba para que las horas de todos los pares queden en la primera parte, sin perder texto; la parte siguiente empieza con «(continúa: dd/MM/yyyy · código · nombre)» (contracts/reports.md, paso 6).

**Prueba**: el PDF es texto extraíble; las pruebas leen su texto con `PdfTextExtractor` de OpenPDF, como ya hace `IntermittencyPdfRendererTest` y cuentan pares, rótulos de continuación y tamaños de letra declarados por el generador.

## R10. Tope de 50.000 ventanas

**Ampliación tras la implementación**: la vista también lo aplica (422 `WINDOWS_RANGE_TOO_LARGE`) porque agrupa en memoria todo el conjunto del filtro; sin él, un rango sin acotar sobre mucha historia cargaría toda la base. Medido con datos sintéticos: 6.000 ventanas, página de la vista en 339 ms; 50.000 ventanas, Excel en 6,4 s y PDF en 6,3 a 10,8 s.

**Decisión**: se aplica a ventanas distintas con algún tramo dentro del filtro (spec Q3), antes de generar o archivar, con un conteo previo.

- Se agrega `WindowRepository.countInRange(equipmentIds, from, to, cutOff, states)` con el mismo predicado que `findInRange`. Si el conteo supera 50.000, responde 422 `REPORT_TOO_LARGE` con el mismo mensaje de la 008, sin leer las entidades, sin generar y sin archivar.
- El conteo y la lectura posterior van en la misma instantánea `REPEATABLE READ`, así que el conteo no puede quedar desfasado de la lectura.
- La constante `IntermittencyReportService.MAX_WINDOWS` se mueve a un lugar común (`WindowDayGridService` y el informe gerencial la comparten) sin cambiar su valor ni la regla del informe gerencial, que sigue contando ventanas confirmadas con tiempo en el rango (008 FR-041a).
- Una ventana de muchos tramos no cambia el conteo; su costo de tramos está acotado por R3.

## R11. Retiro de «Días-equipo»

**Rastro completo** (búsqueda en `sarc-bakend`, `sarc-frontend`, `specs`):

| Lugar | Uso | Acción |
|-------|-----|--------|
| `domain/policy/IntermittencyCalculator.java` (`Official.pointDays`, cálculo en las líneas 181 a 191) | Suma de días de cada punto | Se retira del registro `Official`. La suma de días por punto se conserva dentro de `PointTotals` porque «Días afectados» y «Equipos recurrentes» la usan |
| `api/response/IntermittencySummaryResponse.java` (`OfficialIndicators.pointDays`) | Campo del contrato | **Se retira del contrato** |
| `infrastructure/report/IntermittencyPdfRenderer.java` líneas 56 y 94 | Tarjeta del PDF y frase del resumen ejecutivo | Se retira la tarjeta y se reescribe la frase |
| `infrastructure/report/IntermittencyExcelRenderer.java` línea 87 | Fila del Resumen | Se retira |
| `presentation/dashboard-page/dashboard-page.html` línea 79 | Tarjeta del Tablero | Se retira |
| `core/api/generated/types.gen.ts` | Tipo generado | Se regenera |
| Pruebas: `IntermittencyReportConsistencyTest`, `IntermittencySummaryApiTest`, `IntermittencyCalculatorTest`, `IntermittencyPdfRendererTest`, `dashboard-page.spec.ts`, `summary-fixtures.ts` | Esperan el campo o el texto | Se actualizan y se agrega la ausencia como aserción |
| `specs/008-intermitencias-kia/contracts/intermittency-api.md` | Documentación histórica | Se deja como está; esta feature declara que la sustituye |
| `application/service/CoverageBlocks.java` (`pointDays`) | Mapa interno de cobertura de la disponibilidad estimada, otro concepto con nombre parecido | No se toca |

**¿Retirar el campo del contrato o conservar compatibilidad?** Se retira. Motivos: la spec exige retirarlo «para todos los roles» (FR-033), y un campo conservado en la API seguiría entregando la cifra por acceso directo; el único consumidor es la SPA de este repositorio, que se publica junto al backend por el flujo de la Feature 007; y `OpenApiContractTest` fuerza la actualización del contrato versionado. El riesgo residual es una pestaña con el bundle anterior abierta durante la publicación: leería un campo ausente. Es una vista de solo lectura sin efectos, y se recarga al refrescar.

**Cálculos que se conservan** (comprobados por la prueba de paridad Q12): tiempo confirmado, cargadores afectados, ventanas completas, equipos recurrentes, promedio por ventana, «Días afectados» por cargador (Top 10 y hoja «Por cargador») y el porcentaje de días del período.

**Resumen ejecutivo reescrito** (`IntermittencyPdfRenderer.executive`): «Durante el período se registraron N cargadores afectados, con M ventanas completas y H de tiempo fuera de línea confirmado. …». Se elimina la cláusula «en X días-equipo». Las notas de metodología no mencionan el concepto (búsqueda confirmada: solo aparece en las líneas anteriores).

**Informes ya emitidos**: no se tocan. `IssuedReportService.download` lee la copia archivada y verifica su huella, y ningún proceso regenera informes. La prueba Q13 emite un informe sintético con «Días-equipo» antes del cambio y comprueba que su descarga posterior es idéntica byte a byte y con la misma huella.

## R12. Ventanas en Angular

**Reutilización** (todo existe y se verifica en el código):

- Filtros: `PointPicker`, campos de fecha y selector de estados de `windows-page.ts` (se conservan tal cual).
- Paginador: `MatPaginator` con `SpanishPaginatorIntl`; ahora cuenta grupos.
- Diálogo: `WindowDetailDialog` y `WindowsFacade.detail`.
- Acciones de informe: el patrón de `dashboard-page.html` (botones `Informe PDF` y `Excel`, estado `Generando...`, `FileSaver`, `ReportFormat`).
- Carga, vacío y error: `mat-progress-bar`, bloque `.state` con «Reintentar ahora».
- Tarjetas de pantalla estrecha: `injectIsHandset()`.

**Escritorio**: `mat-table` dentro de un contenedor con `overflow-x: auto`, `role="region"`, `aria-label` y `tabindex="0"` (para desplazar con teclado). Las tres primeras columnas (Fecha, Código, Nombre) usan `sticky` de `MatColumnDef`, con ancho fijo para que los desplazamientos de `sticky` sean exactos. Después de Nombre va la columna Comentario, no fija, con ancho máximo y salto de línea: muestra el texto completo una sola vez si es común a la fila, o cada uno precedido de «Par n:» si difieren, y queda vacía si no hay comentario autorizado (FR-002, FR-023). Hoy la lista ya muestra el comentario de cada ventana (`windows-page.ts`), así que la vista nueva lo conserva. Las columnas de pares se generan dinámicamente a partir de `pairCount`. El total confirmado es la última columna.

**Par**: dos celdas (inicio y fin). Cada una es un `<button>` de texto con `aria-label` completo («Ver el detalle de la ventana 3 de {cargador} del {fecha}»), foco visible heredado del sistema de diseño. Debajo de la hora, texto de estado (`STATE_LABELS` y `STATE_BADGES`) cuando no es Confirmada, y las marcas: «Viene del día anterior», «Continúa al día siguiente» y «Cierre pendiente (provisional h:mm)», con el mismo texto que la columna «Límite n» del Excel (US4-4). Las marcas y el estado son texto, nunca solo color.

**Pantalla estrecha**: una tarjeta por grupo con fecha, código, nombre, comentario autorizado (con la misma regla que la tabla), lista de pares «n · inicio a fin · estado» y el total.

**Temas**: solo tokens `--mat-sys-*` y `--sarc-*`; nada de colores propios. Se verifican claro y oscuro en los cinco anchos.

## R13. Cinco tarjetas del Tablero

**Evidencia**: `shared/ui/_dashboard.scss` define `.kpi-grid` con `repeat(auto-fit, minmax(min(100%, 128px), 1fr))` y `.kpi-value` con `overflow-wrap: anywhere`; `consumption`, `inventory`, `uptime`, `incidents` e `intermittency` lo usan. Con mínimo de 128 px las tarjetas de intermitencia caben demasiado estrechas, la etiqueta «Tiempo confirmado fuera de línea» se parte y la unidad puede separarse de la cifra.

**Decisión**: no tocar `_dashboard.scss` (compartido por cinco pantallas). En `intermittency/presentation/dashboard-page` se agrega una clase propia `kpi-grid--readable` con `minmax(min(100%, 11.5rem), 1fr)`, una cifra y su unidad dentro de un único elemento `white-space: nowrap`, y etiquetas con `overflow-wrap: normal; hyphens: manual; text-wrap: balance`. Se conserva el estilo de tarjeta (`.kpi-tile`).

**Regresión de los tableros que comparten estilos**: como `_dashboard.scss` queda intacto, la comprobación es que `git diff` no lo toca, que pasan las pruebas de Consumo, Uptime, Inventario e Incidencias, y una revisión visual de esos tableros a 360 y 1440 px en ambos temas (Q15).

## R14. Control de cambios del PRD

La spec exige registrar la nueva lectura de Ventanas y el retiro de «Días-equipo» en `documents/control-cambios-prd.md`. Se agrega la entrada `CC-PRD-011-20261129`, arriba de `CC-PRD-010`, con estado «propuesta especificada», las decisiones de la spec y las cuatro aclaraciones del 2026-11-29. No se modifica el PDF maestro del PRD.

## R15. Validación previa a la publicación (Feature 007)

La feature se publica por el flujo de `docs/operacion/version-candidata.md` y `publicar.md`: integración en `main` con CI verde (backend, frontend, migraciones inmutables, dependencias, secretos, scripts), versión candidata y publicación aprobada. Como **no hay migración nueva**, la comprobación de migraciones inmutables debe seguir verde y `schemaChanges` será `false`. Antes de publicar se ejecutan las verificaciones de [quickstart.md](quickstart.md): `./mvnw.cmd test` completo con `OpenApiContractTest` sin actualizar, `npm run api:types` sin cambios, `npm test`, `npm run lint`, `npm run format:check` y `npm run build`, más la revisión en navegador y la restauración con datos de ventanas ya cubiertas por la 008 (FR-051).

## Resumen de decisiones y qué requiere decisión de producto

Ninguna decisión queda pendiente. El responsable del producto ratificó el 2026-11-29, al revisar el plan, las cuatro de criterio que se le presentaron:

- retirar `pointDays` del contrato de la API (R11);
- rechazar un informe sin filas con 422 `REPORT_NO_DATA`, sin generarlo ni archivarlo (spec US3-10);
- usar 7 pt en los bloques de continuación, con 6 pt solo como piso (R9, spec FR-026);
- ordenar las filas por fecha ascendente (R3, spec FR-005).

El tipo de informe propio `INTERMITTENCY_WINDOWS` (R7) es una decisión técnica sin efecto sobre los requisitos.

**Ajustes tras `/speckit-analyze` (2026-11-29)**. Resuelven contradicciones internas de la spec aplicando el requisito normativo ya escrito. No agregan alcance:

- los pares son siempre el máximo real, sin completar hasta cinco (spec Assumptions, FR-003, US4-1, R8);
- un editor sin estados elegidos ve todos los que puede consultar, anuladas incluidas, como hoy hace `WindowReadService.list` con `states` vacío (spec Edge Cases, US3-3, FR-006);
- el comentario va completo también en el PDF (R9, FR-021, FR-023);
- solo hay marca de límite cuando la ventana continúa (FR-015), la regla del comentario por par considera las ventanas sin comentario (FR-023), los códigos nulos van al final (FR-005) y las marcas tienen el mismo texto en la vista y en el Excel (R12, US4-4).
