# Contrato REST: lectura de ventanas por día y cargador

**Feature**: `011-ventanas-informes-intermitencias` | **Requisitos**: FR-001 a FR-019, FR-029 a FR-032 | **Base**: [`specs/008-intermitencias-kia/contracts/intermittency-api.md`](../../008-intermitencias-kia/contracts/intermittency-api.md)

Las convenciones son las de la 008: rutas bajo `/api/v1/intermittency`, sesión obligatoria, errores `application/problem+json` con `code` estable, días `yyyy-MM-dd` con el fin exclusivo y fechas con desfase `-05:00`. El contrato definitivo lo genera `OpenApiContractTest` en `sarc-bakend/docs/api/openapi.json`.

Roles: **E** = Administrador o Analista; **T** = cualquier rol autenticado.

## Resumen de cambios

| Ruta | Rol | Cambio |
|------|-----|--------|
| `GET /windows/daily` | T | **Nueva.** Filas por fecha y cargador, paginadas por grupo |
| `GET /windows/daily/report` | T | **Nueva.** Informe PDF o Excel del conjunto completo ([reports.md](reports.md)) |
| `GET /windows/{id}` | T | Campo aditivo `dailySlices` en la respuesta |
| `GET /windows` | T | **Sin cambios.** La usan `open-windows-facade` y `review-facade` |
| `GET /summary` | T | Se retira `official.pointDays` ([dashboard.md](dashboard.md)) |

## `GET /windows/daily`

### Parámetros

| Parámetro | Tipo | Regla |
|-----------|------|-------|
| `from` | `LocalDate`, opcional | Primer día incluido. Omitido: sin límite inferior |
| `to` | `LocalDate`, opcional | Día exclusivo. Omitido: el día siguiente al del corte (incluye hoy). Si `from >= to`, 422 `PERIOD_INVALID` |
| `equipmentIds` | `UUID[]`, opcional, hasta 200 | Vacío: todos los puntos KIA |
| `states` | `WindowState[]`, opcional | Solo para E. Vacío: todos los estados que E puede ver. Para otros roles se ignora y se usa `CONFIRMED` |
| `page` | entero ≥ 0, defecto 0 | Página de grupos |
| `size` | entero 1 a 100, defecto 20 | Grupos por página. La vista ofrece 10, 20 y 50 |

La zona es siempre `America/Guayaquil`. La zona no es un parámetro.

### Respuesta 200 — `WindowDayPageResponse`

```json
{
  "rows": [
    {
      "day": "2026-11-25",
      "equipmentId": "00000000-0000-4000-8000-000000000001",
      "code": "000001",
      "name": "Punto de prueba A",
      "comments": [{ "pair": null, "text": "Intermitencia" }],
      "confirmedMinutes": 10,
      "confirmedText": "0:10",
      "slices": [
        {
          "pair": 1,
          "windowId": "00000000-0000-4000-8000-0000000000a1",
          "state": "CONFIRMED",
          "startTime": "23:50",
          "endTime": "24:00",
          "minutes": 10,
          "provisional": false,
          "continuesFromPreviousDay": false,
          "continuesIntoNextDay": true,
          "pendingClose": false
        }
      ]
    }
  ],
  "pairCount": 1,
  "page": 0,
  "size": 20,
  "totalGroups": 2,
  "totalPages": 1,
  "cutOff": "2026-11-29T09:23:00-05:00",
  "from": "2026-11-25",
  "to": "2026-11-27",
  "appliedStates": ["CONFIRMED"],
  "timeZone": "America/Guayaquil"
}
```

Los identificadores y nombres del ejemplo son ficticios.

### Reglas

- `rows` es la página de grupos; **un grupo nunca se parte entre páginas** y `totalGroups` cuenta grupos, no ventanas (FR-007).
- `pairCount` es el máximo de tramos de las filas **de esta página**; el cliente genera las columnas de pares con él. No hay tope de cinco (FR-003).
- `slices[].startTime` y `endTime` son texto `HH:mm` de 00:00 a 24:00. `endTime` es `null` solo en el último tramo de una ventana abierta (`pendingClose: true`). Un tramo de ventana abierta lleva `provisional: true` y sus `minutes` no entran en `confirmedMinutes`.
- `slices[].pair` es la posición dentro de la fila, desde 1.
- `confirmedMinutes` y `confirmedText` (h:mm, horas acumuladas) suman solo tramos `CONFIRMED`.
- `comments`: si todas las ventanas visibles de la fila tienen el mismo comentario (una ventana sin comentario no coincide con una que lo tiene), un elemento con `pair: null`; si no, un elemento por cada par que tenga comentario, con `pair` y `text`, y los pares sin comentario no aportan elemento. Si ninguna tiene comentario, la lista va vacía. El texto va completo. Nunca incluye comentarios de estados que el actor no puede ver (spec Q1).
- `pendingClose` solo va en el tramo del día del corte de una ventana `OPEN`. Si el filtro termina antes de ese día, el último tramo visible lleva `continuesIntoNextDay: true` y `provisional: true`, sin `pendingClose`.
- Orden: día ascendente, nombre sin distinguir mayúsculas ni tildes, código (los `null` al final), id del punto. Dentro de la fila: inicio de la ventana, fin (abierta al final), id (FR-005).
- `cutOff` es el instante de la lectura. Con él se calculan las ventanas abiertas.
- No se exponen `reviewReasons`, justificaciones, revisiones ni procedencia de lote.

### Permisos y errores

| Situación | Resultado |
|-----------|-----------|
| T sin rol E | Solo tramos `CONFIRMED`, pida lo que pida en `states` (sin error) |
| E | Todos los estados pedidos |
| Sin sesión | 401 |
| `from >= to` o fecha inválida | 422 `PERIOD_INVALID` |
| Filtro que abarca más de 50.000 ventanas distintas | 422 `WINDOWS_RANGE_TOO_LARGE`: «El filtro abarca más de 50000 ventanas; acote el período o elija menos puntos». La vista agrupa el conjunto en memoria, así que aplica el mismo tope que los informes (FR-028) en vez de cargar toda la historia |
| Más de 200 `equipmentIds` | 400 |
| Rol retirado entre dos peticiones | La siguiente ya aplica el permiso nuevo (008 FR-007) |

## `GET /windows/{id}` (cambio aditivo)

`WindowDetailResponse` gana `dailySlices`: la lista de tramos de esa ventana (`day`, `startTime`, `endTime`, `minutes`, `continuesFromPreviousDay`, `continuesIntoNextDay`, `pendingClose`, `provisional`), calculada con el mismo cálculo que `/windows/daily`, hasta el corte. El detalle sigue mostrando `startAt` y `endAt` reales. Los permisos no cambian: un no editor recibe 404 para ventanas no confirmadas y `revisions` es `null`.

Un tramo abre su detalle con `windowId`; desde cualquiera de los tramos de una ventana de varios días se llega al mismo evento.

## Efecto en OpenAPI y tipos Angular

1. Backend: `./mvnw.cmd test "-Dtest=OpenApiContractTest" "-Dopenapi.update=true"` regenera `docs/api/openapi.json` con las tres altas y la baja de `pointDays`.
2. Frontend: `npm run api:types` regenera `src/app/core/api/generated`. Aparecen los tipos `WindowDayPageResponse`, `WindowDayRowResponse`, `WindowDaySliceResponse` y `WindowCommentResponse`, y desaparece `pointDays` de `OfficialIndicators`.
3. Compatibilidad: ningún consumidor existente usa las rutas nuevas; el único cambio no aditivo es `pointDays` ([dashboard.md](dashboard.md)).

## Trazabilidad

| FR | Dónde se cubre |
|----|----------------|
| FR-001, FR-002, FR-005 | Forma y orden de `rows` |
| FR-003, FR-004 | `pairCount`, `slices[].pair`, `state` |
| FR-006 | Parámetros `from`, `to`, `equipmentIds`, `states` |
| FR-007 | Paginación por grupo |
| FR-009, FR-013 a FR-017 | `slices`, `dailySlices`, marcas |
| FR-010 | `cutOff` |
| FR-018 | `confirmedMinutes` |
| FR-029 a FR-032 | Tabla de permisos |
