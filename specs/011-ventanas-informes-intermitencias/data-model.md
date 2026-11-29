# Modelo de datos: Ventanas e informes de intermitencias KIA

**Feature**: `011-ventanas-informes-intermitencias` | **Spec**: [spec.md](spec.md) | **Investigación**: [research.md](research.md)

**No hay cambios de esquema ni migración nueva.** La feature solo lee `itm_window` y reutiliza `report_issued`. Las migraciones V001 a V022 quedan intactas (principio III). Los datos persistidos, las proyecciones de lectura y los metadatos de informe se separan abajo.

## 1. Datos persistidos (sin cambios)

| Tabla | Uso en esta feature | Referencia |
|-------|---------------------|------------|
| `itm_window` | Fuente de todos los tramos. Campos que importan: `id`, `equipment_id`, `point_label` (etiqueta del hecho), `start_at`, `end_at` (nulo si está abierta), `duration_minutes`, `state` (`OPEN`, `REVIEW`, `CONFIRMED`, `TEST`, `ANNULLED`), `comment` | V018 |
| `itm_window_revision` | Solo el detalle de la ventana para editores (sin cambios) | V018 |
| `report_issued` | Archivo de cada informe emitido: `kind`, `scope`, `file_ref`, `checksum`, `content_profile`, `cut_off`, `criteria` | V007, V011 |

Índices que sustentan las lecturas: `ix_itm_window_start`, `ix_itm_window_end`, `ix_itm_window_equipment_start`, `ix_itm_window_state` y la exclusión parcial `ex_itm_window_overlap`. No se agregan índices (research R3).

`report_issued.kind` admite `INTERMITTENCY_WINDOWS` (22 caracteres en una columna `VARCHAR(30)`), así que tampoco hay cambio de columnas.

## 2. Proyecciones de lectura (en memoria, no persistidas)

### Tramo diario (`WindowDaySlice`)

Parte de una ventana dentro de un día operativo (`America/Guayaquil`). No es un evento propio.

| Campo | Significado | Regla |
|-------|-------------|-------|
| `windowId` | Evento al que pertenece | Identidad estable del tramo: `(windowId, day)` |
| `state` | Estado del evento | El de la ventana; no se recalcula |
| `day` | Fecha operativa | `LocalDate` en la zona operativa |
| `startTime` | Hora de inicio dentro del día | `[00:00, 24:00)`; la hora de inicio del día es `00:00` |
| `endTime` | Hora de fin dentro del día | `(00:00, 24:00]`; `null` solo si el tramo es el último de una ventana abierta |
| `minutes` | Minutos del tramo | `endTime − startTime`, entero ≥ 1; para un tramo abierto, hasta el corte |
| `continuesFromPreviousDay` | La ventana empezó antes de este día | `startAt < inicio(day)` |
| `continuesIntoNextDay` | La ventana termina después de este día | Cerrada: `endAt > inicio(day+1)`. Abierta: `day < día del corte` |
| `pendingClose` | Cierre pendiente | `state = OPEN` y es el tramo del día del corte. Si el filtro termina antes, ningún tramo visible lo lleva |
| `provisional` | Minutos provisionales | Verdadero solo para `OPEN`; no suman al total confirmado |
| `comment` | Comentario de la ventana | Solo si el actor puede ver ese estado (spec Q1): confirmadas para todos, el resto para Administrador y Analista |

Invariantes:

1. `Σ minutes` de los tramos de una ventana cerrada = `duration_minutes` de la ventana (FR-014). Para una abierta, = minutos hasta el corte.
2. Ninguna ventana produce un tramo de 0 minutos. Una ventana que termina exactamente a las 00:00 no produce tramo en ese día.
3. `startTime < endTime` en cada tramo cerrado.
4. Solo cuentan para el total confirmado los tramos con `state = CONFIRMED`.

### Fila agrupada (`WindowDayRow`)

Un grupo de tramos de un mismo punto y un mismo día. Es la unidad de paginación.

| Campo | Significado |
|-------|-------------|
| `day` | Fecha operativa |
| `equipmentId` | Identidad interna del punto |
| `code` | Código asignado actual del punto (`null` para un LIBRE sin código) |
| `name` | Nombre actual del punto (D12); si el punto ya no está disponible, la etiqueta del hecho de la ventana |
| `slices` | Tramos ordenados por inicio de la ventana, fin (abierta al final) e id. El número de par es la posición + 1 |
| `confirmedMinutes` | Σ minutos de tramos `CONFIRMED` |
| `comments` | Comentarios autorizados y completos: uno solo, sin número de par, si todas las ventanas visibles de la fila tienen el mismo comentario (una sin comentario no coincide); si no, uno por cada par con comentario, con su número; vacío si ninguna tiene (FR-023) |

Orden de filas: `day` ascendente, `name` sin distinguir mayúsculas ni tildes, `code` (los `null` al final), `equipmentId`. Si el punto está desactivado o eliminado lógicamente, la fila se conserva con su nombre y su código registrados: `KiaPointDirectoryService.findByIds` resuelve también los puntos `DELETED`. Solo si el punto no existe en el inventario se usa la etiqueta del hecho (`point_label`), sin código; es un caso defensivo que los datos actuales no producen.

### Cuadrícula (`WindowDayGrid`)

Resultado completo de una lectura, de donde salen la vista, el PDF y el Excel.

| Campo | Significado |
|-------|-------------|
| `rows` | Todas las filas ordenadas del conjunto autorizado |
| `pairCount` | Máximo de tramos de cualquier fila del conjunto |
| `windowCount` | Ventanas distintas con algún tramo en el conjunto (la cifra del tope de 50.000) |
| `sliceCount` | Número de tramos |
| `confirmedMinutes` | Σ de `confirmedMinutes` de las filas |
| `cutOff` | Instante de la lectura |
| `appliedStates` | Estados efectivos tras aplicar el permiso |
| `from`, `to` | Rango efectivo, `to` exclusivo |

La vista agrega `page`, `size`, `totalGroups` y `totalPages` sobre `rows`.

### Detalle con tramos

`WindowDetail` gana `dailySlices`: los tramos de esa ventana, con el mismo cálculo y hasta el corte, para mostrar los límites de cada día junto al inicio y fin reales.

## 3. Metadatos del informe emitido

Se guardan en `report_issued` con el flujo vigente (`ReportArchive.archive`); no hay tabla nueva.

| Dato | Valor para el informe de Ventanas |
|------|-----------------------------------|
| `kind` | `INTERMITTENCY_WINDOWS` |
| `scope` | Texto legible: «Ventanas por día · aaaa a bbbb · Zona America/Guayaquil · Todos los puntos KIA o los puntos elegidos · Estados: …» con la regla de nombres de la 008 FR-038 |
| `file` | `ventanas-intermitencias-{yyyyMMdd-HHmm}.pdf` o `.xlsx` |
| `checksum` | SHA-256 de los bytes entregados (existente) |
| `content_profile` | `WITH_OPERATIONS` si hay algún tramo no confirmado en el contenido; `OFFICIAL_ONLY` en otro caso (research R7) |
| `cut_off` | Corte del informe |
| `criteria` | `{from, to, timeZone, equipmentIds?, windowStates?}`. `windowStates` es una clave nueva de `ReportPublication`, lista ordenada de códigos de `WindowState` |
| `details` (auditoría) | `rows`, `windows`, `slices`, `pairs` |

Auditoría: `INTERMITTENCY_WINDOWS_REPORT_GENERATED`, sin secretos.

## 4. Transiciones y estados

La feature no cambia el ciclo de vida de una ventana (spec 008 FR-011, FR-012, FR-016, FR-017). Los tramos heredan el estado y lo reflejan al instante en la siguiente lectura. Un informe ya emitido no cambia nunca.

## 5. Trazabilidad con la spec

| Entidad | FR |
|---------|----|
| Tramo diario | FR-013 a FR-019 |
| Fila agrupada | FR-001 a FR-007 |
| Cuadrícula y corte | FR-010, FR-021, FR-028 |
| Metadatos del informe | FR-022, FR-027, FR-041 |
