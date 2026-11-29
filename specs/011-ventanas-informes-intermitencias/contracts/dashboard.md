# Contrato: Tablero de Intermitencias (retiro de «Días-equipo» y tarjetas legibles)

**Feature**: `011-ventanas-informes-intermitencias` | **Requisitos**: FR-033 a FR-039, SC-007, SC-008 | **Base**: `specs/008-intermitencias-kia/contracts/intermittency-api.md`, `contracts/reports.md`

## 1. API

`GET /api/v1/intermittency/summary` conserva todos sus parámetros y campos **salvo** `official.pointDays`, que se retira.

`OfficialIndicators` pasa a:

| Campo | Significado | Cambia |
|-------|-------------|--------|
| `minutes` | Tiempo confirmado fuera de línea | No |
| `affectedPoints` | Cargadores afectados | No |
| `windows` | Ventanas completas | No |
| `recurrentPoints` | Equipos recurrentes (3 o más días) | No |
| `averageMinutes` | Promedio por ventana | No |
| ~~`pointDays`~~ | ~~Días-equipo~~ | **Retirado** |

Compatibilidad: el único consumidor es la SPA del repositorio, que se publica junto al backend (Feature 007). El campo se retira del contrato (no se conserva en silencio) porque la spec exige retirar el indicador para todos los roles y un campo conservado lo seguiría entregando por acceso directo (research R11). `OpenApiContractTest` y `npm run api:types` reflejan el cambio. Lo que **no** cambia: `byPoint[].days` («Días afectados»), `top[].days`, `recurrence` y el porcentaje de días del período.

## 2. Informes emitidos desde el Tablero

Aplica a los informes `INTERMITTENCY` (PDF y Excel) que se emitan a partir de esta feature.

| Elemento | Antes | Ahora |
|----------|-------|-------|
| PDF, tarjetas de «Indicadores oficiales» | 6 tarjetas, entre ellas «Días-equipo» | 5 tarjetas: tiempo confirmado, cargadores afectados, ventanas completas, equipos recurrentes y promedio por ventana (filas de 3 y 2) |
| PDF, resumen ejecutivo | «… cargadores afectados en N días-equipo, con M ventanas completas y H …» | «Durante el período se registraron N cargadores afectados, con M ventanas completas y H de tiempo fuera de línea confirmado. …». Sin la cláusula de días-equipo y sin frases incompletas |
| PDF, tablas y notas de metodología | Sin mención del indicador (verificado) | Sin cambios |
| Excel, hoja «Resumen» | Fila «Días-equipo» | Fila retirada |
| Tablas por cargador y Top 10 | «Días afectados» | Sin cambios |

Verificación de ausencia: ningún texto extraído del PDF ni ninguna celda de ningún Excel emitido a partir de la feature contiene `Días-equipo`, `días-equipo` ni `día-equipo` (comprobación insensible a mayúsculas y tildes, Q12).

**Informes ya emitidos**: no se regeneran ni se editan. `IssuedReportService.download` entrega la copia archivada tras comparar su huella, así que un informe emitido antes con «Días-equipo» se descarga idéntico (Q13).

## 3. Presentación de las cinco tarjetas

Alcance: solo `sarc-frontend/src/app/features/intermittency/presentation/dashboard-page`. **No** se modifica `shared/ui/_dashboard.scss`, que usan Consumo, Inventario, Uptime e Incidencias.

| Aspecto | Regla |
|---------|-------|
| Cuadrícula | Modificador `kpi-grid--readable`: columnas `repeat(auto-fit, minmax(min(100%, 11.5rem), 1fr))`; se redistribuye por el ancho disponible; sin desbordamiento horizontal |
| Cifra y unidad | Un único elemento con `white-space: nowrap` contiene la cifra y su unidad («h», «min»); nunca se separan |
| Etiquetas | Completas, sin puntos suspensivos ni cortes de palabra (`overflow-wrap: normal`, `hyphens: manual`, `text-wrap: balance`) |
| Estilo | Se conserva `.kpi-tile` (fondo `--mat-sys-primary-container`, tipografía del sistema) |
| Temas | Claro y oscuro con tokens `--mat-sys-*`; contraste de texto 4,5:1 |
| Anchos | 360, 390, 768, 1024 y 1440 px |
| Estado vacío | Conserva el comportamiento de la 008 con los cinco indicadores |

La tarjeta «Días-equipo» y su condición de lectura desaparecen del HTML y de las pruebas.

## 4. Regresión

- `git diff` no toca `_dashboard.scss`.
- Pasan las pruebas de Consumo, Uptime, Inventario e Incidencias.
- Revisión visual de esos cuatro tableros a 360 y 1440 px en ambos temas: sin diferencias respecto de antes (Q15).
- Cifras de los cinco indicadores iguales antes y después para el mismo período y corte (Q14).

## Trazabilidad

| FR | Dónde |
|----|-------|
| FR-033 | §1 y §3 |
| FR-034 | §2 |
| FR-035 | §1 (lo que no cambia) |
| FR-036 | §2 (informes ya emitidos) |
| FR-037 | §3 |
| FR-038 | §4 |
| FR-039 | §3 y §4 |
