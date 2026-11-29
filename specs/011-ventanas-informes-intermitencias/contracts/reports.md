# Contrato: informes PDF y Excel de Ventanas

**Feature**: `011-ventanas-informes-intermitencias` | **Requisitos**: FR-020 a FR-028, FR-032, FR-041 | **Base**: [`specs/008-intermitencias-kia/contracts/reports.md`](../../008-intermitencias-kia/contracts/reports.md) y el contrato de informes de la Feature 010

Los informes usan la infraestructura compartida: `CorporatePdf` (OpenPDF, apaisado A4, logos de EOS Tech Company y Autoeastern, pie con fecha de corte), `CorporateWorkbook` (POI) y `ReportArchive.archive`, que guarda la copia privada, su SHA-256 y la auditoría.

## Endpoint

`GET /api/v1/intermittency/windows/daily/report?format=PDF|XLSX&from&to&equipmentIds&states`

| Aspecto | Regla |
|---------|-------|
| Parámetros | Los mismos de `GET /windows/daily` ([windows-day-api.md](windows-day-api.md)) sin `page` ni `size`, más `format` obligatorio |
| Conjunto | **Todo** el conjunto autorizado que corresponde a los filtros, leído en el servidor. El navegador nunca recorre páginas |
| Rol | T. Un no editor solo recibe tramos `CONFIRMED`, pida lo que pida en `states` |
| Respuesta 200 | Bytes del documento. Cabeceras `Content-Disposition`, `X-Report-Id` (id del informe archivado) y `X-Report-Cut-Off` (instante del corte), como el informe gerencial |
| Archivo | `ventanas-intermitencias-{yyyyMMdd-HHmm}.pdf` o `.xlsx` (hora UTC, como `IntermittencyReportService`) |
| `IssuedReportFile.kind` | `INTERMITTENCY_WINDOWS` (rótulo «Ventanas de intermitencia»), restringible |
| Instantánea | Transacción de solo lectura `REPEATABLE READ`: conteo y lectura ven los mismos datos |

### Errores

| Situación | Resultado |
|-----------|-----------|
| `format` ausente o no soportado | 400 / 422 `REPORT_FORMAT_NOT_SUPPORTED` |
| Más de 50.000 **ventanas distintas** con algún tramo en el filtro | 422 `REPORT_TOO_LARGE`, mensaje de la 008, **antes** de leer, generar o archivar |
| Ninguna fila para los filtros y el permiso | 422 `REPORT_NO_DATA`: «No hay ventanas con estos filtros». No se genera ni se archiva |
| `from >= to` | 422 `PERIOD_INVALID` |
| Almacenamiento no disponible | Se entrega igual y se audita con su huella, como los demás informes (comportamiento de `ReportArchive`) |

### Metadatos archivados (`ReportPublication`)

| Campo | Valor |
|-------|-------|
| `profile` | `WITH_OPERATIONS` si hay al menos un tramo no confirmado; `OFFICIAL_ONLY` si todo es de ventanas confirmadas |
| `cutOff` | Corte de la lectura |
| `criteria` | `from` y `to` efectivos (el pedido o el que resulta del primer tramo y el día siguiente al corte), `timeZone=America/Guayaquil`, `equipmentIds?` y `windowStates?` (nueva clave: códigos de `WindowState` ordenados y separados por comas) |

## Acceso posterior

`IssuedReportService.download` aplica `IssuedReportKinds.restrictable("INTERMITTENCY_WINDOWS")`: si el perfil no es `OFFICIAL_ONLY` y los roles vigentes del solicitante no leen lo operativo, responde `REPORT_OPERATIONAL_CONTENT_RESTRICTED` con la opción de emitir uno nuevo. Los roles se evalúan al descargar, así que perder el rol después de emitir bloquea el acceso. Antes de entregar se compara la huella; una copia alterada no se entrega. Esto no cambia para los informes existentes.

## Contenido común

Encabezado (PDF y hoja del Excel): título «Ventanas de intermitencia KIA por día», **período consultado** (`dd/MM/yyyy al dd/MM/yyyy`: el primer día es el `from` pedido o, si se omitió, el día del primer tramo del conjunto; el último es el día anterior al `to` efectivo, es decir, el último día incluido), **alcance** (puntos elegidos con la regla de la 008 FR-038: hasta 5 puntos KIA en alcance con nombre actual y código; más de 5, solo la cantidad; fuera de alcance, «no disponible»; sin filtro, «Todos los puntos KIA»), **estados** aplicados («Estados: Confirmada, Abierta, …» o «Estados: todos los permitidos»), zona `America/Guayaquil` y fecha de corte.

Cada fila: fecha, código, nombre actual del cargador, comentario cuando corresponda y esté autorizado, pares numerados de inicio y fin, estado de cada par, límite de día o cierre pendiente, y total inactivo confirmado. No incluye UID/PUK, URL OCPP, disponibilidad estimada ni motivos, justificaciones o revisiones.

Resumen del conjunto: filas, ventanas distintas, tramos, total inactivo confirmado (h:mm y minutos) y, para quien lo ve, la cantidad de tramos y minutos de cada estado no confirmado, separados de lo confirmado. No contiene «Días-equipo».

## Excel

| Hoja | Contenido |
|------|-----------|
| «Resumen» | Período, alcance, estados, zona, corte y las cifras del resumen |
| «Ventanas» | Una fila por fecha y cargador, con `N` pares (`N` = máximo de tramos de todo el conjunto, no de una página) |

Columnas de «Ventanas», en este orden: **Fecha**, **Código**, **Nombre**, **Comentario**, luego por cada par `n` de 1 a `N`: **Inicio n**, **Fin n**, **Estado n**, **Límite n**, y al final **Total inactivo confirmado (h:mm)** y **Minutos confirmados**.

| Columna | Tipo de celda | Formato | Nota |
|---------|---------------|---------|------|
| Fecha | Fecha de Excel | `dd/mm/yyyy` | |
| Código | Texto | | Se conserva como texto (ceros a la izquierda) |
| Nombre, Comentario | Texto | | Comentario completo, sin recortar (FR-023) |
| Inicio n, Fin n | Número (fracción de día) | `[hh]:mm` | `00:00` = 0; `24:00` = 1, distinto de `00:00` y numérico. Fin n vacío en una ventana abierta |
| Estado n | Texto | | `Confirmada`, `Abierta`, `Por revisar`, `Prueba`, `Anulada` |
| Límite n | Texto | | Vacío, «Viene del día anterior», «Continúa al día siguiente», «Cierre pendiente (provisional h:mm)» o la combinación separada por «; » |
| Total inactivo confirmado | Número (fracción de día) | `[h]:mm` | Acumula más de 24 h |
| Minutos confirmados | Entero | General | Suma de tramos `CONFIRMED` de la fila |

- **Encabezados y identificación fijos**: el panel se congela debajo de la fila de encabezados y a la derecha de Nombre (tres columnas). Requiere ampliar `CorporateWorkbook` con una opción de columnas fijas y formatos por columna, sin cambiar sus usos actuales.
- Filtro automático sobre la fila de encabezados.
- Sin pares vacíos adicionales: si el máximo real es 9, hay 9 pares.
- El número de columnas está acotado por el límite de Excel (16.384); con 4 columnas por par se cubre hasta unos 4.000 pares, muy por encima de cualquier caso.

## PDF

Apaisado A4 (ancho útil 778 pt), con la presentación corporativa.

**Secciones**: encabezado, «Resumen» (filas, ventanas, tramos, total confirmado y, si corresponde, lo no confirmado por estado), «Detalle por fecha y cargador» y «Notas»: reparto por medianoche, marcas de límite, total solo confirmado, minutos provisionales de las abiertas.

**Algoritmo de bloques** (determinista, sobre el conjunto completo):

1. `N` = máximo de tramos de cualquier fila del conjunto.
2. Ancho fijo de identificación `W_id`: fecha, código, nombre (con comentario en segunda línea) y total.
3. Para cada tamaño `s` en `[8, 7, 6]` pt: ancho de un par `W_par(s) = 2 × (ancho de «24:00» en s + relleno)`, ampliado al ancho de la etiqueta de estado o de límite más larga que aparezca en el conjunto (en s). Elegir el mayor `s` tal que `W_id + N × W_par(s) ≤ 778`. Si existe, todas las filas van en un solo bloque a ese tamaño.
4. Si ninguna cabe, el tamaño es 7 pt y la capacidad es `cap = max(1, floor((778 − W_id) / W_par(7)))`. Si aun así un solo par no cabe a 7, se usa 6 pt (piso de la spec).
5. Bloque 1: todas las filas, pares `1..cap`. Bloque `k > 1`: solo las filas con más de `(k−1)·cap` pares, con fecha, código y nombre repetidos y los pares `(k−1)·cap+1 .. k·cap`, bajo el rótulo «Continuación: pares a a b». El comentario de la fila (único o con «Par n:») aparece **solo en el bloque 1**; los bloques siguientes no lo repiten, para no duplicar textos que pueden sumar unos 6.000 caracteres. Los encabezados de columna se repiten en cada tabla y en cada página (`headerRows`).
6. Cada par es un conjunto de columnas contiguas de la misma fila de la tabla, así que el inicio y el fin de un par nunca quedan en bloques distintos. Una fila que cabe en una página pasa entera a la página siguiente si no cabe en lo que queda. Solo una fila más alta que una página completa (por ejemplo 12 comentarios distintos de 500 caracteres, el máximo de `itm_window.comment`) se parte entre páginas. En ese caso las celdas se alinean arriba, de modo que todas las horas de inicio y fin quedan juntas en la primera parte, y en la siguiente página solo continúa el texto de la celda de identificación, con el encabezado de columnas repetido. Esa continuación empieza con el rótulo «(continúa: dd/MM/yyyy · código · nombre)» del grupo, para que se sepa a qué fila pertenece.
7. El rótulo es siempre «Inicio n / Fin n» con numeración consecutiva entre bloques.
8. El total inactivo confirmado se escribe **una sola vez**, en el último bloque del grupo. En los bloques anteriores de ese grupo la celda dice «continúa».
9. Ningún texto de cuerpo de tabla baja de 6 pt. Nombres y comentarios largos: salto de línea dentro de su celda, que crece en alto. El comentario se muestra completo, nunca recortado (FR-021, FR-023); la paginación de filas altas sigue el paso 6.
10. **Todas** las ventanas del conjunto aparecen. Ningún bloque, página ni límite descarta filas.

## Paridad y pruebas

Para el mismo filtro, permisos y corte, la vista, el PDF y el Excel muestran los mismos tramos (día, cargador, inicio, fin, minutos, estado) y los mismos totales confirmados por fila y global. Las pruebas leen el texto del PDF con `PdfTextExtractor`, las celdas del Excel con POI y las filas de la vista con la API (escenarios Q9 y Q10 de [quickstart.md](../quickstart.md)).

## Trazabilidad

| FR | Dónde |
|----|-------|
| FR-020 | Botones en la pestaña; endpoint |
| FR-021 | Conjunto completo en el servidor |
| FR-022 | Contenido común |
| FR-023 | Columnas por fila y regla del comentario |
| FR-024 | Resumen del conjunto |
| FR-025 | Sección Excel |
| FR-026 | Algoritmo de bloques |
| FR-027 | Metadatos archivados y acceso posterior |
| FR-028 | Tope y paridad |
| FR-032 | Contenido excluido |
