# Contrato: reportes de Incidencias y Uptime

**Spec**: FR-116 a FR-118, FR-129 a FR-135, FR-141 | **Base**: renderizadores vigentes `ManagementReportPdfRenderer`, `ManagementReportExcelRenderer`, `UptimePdfRenderer`, `UptimeExcelRenderer` con `CorporatePdf` y `CorporateWorkbook`

Regla común: tablero, PDF y Excel leen el mismo objeto de datos (`ManagementData` o `UptimeView`) calculado una vez con el mismo `cutOff` y los mismos filtros. Los informes emitidos y archivados en `ReportArchive` no se regeneran ni cambian (005 FR-040, SC-107).

---

## 1. Reporte de gestión de Incidencias

`GET /api/v1/incidents/reports/management?format=pdf|xlsx&from=&to=&network=&elementClass=&incidentType=&priority=` (vigente)

### 1.1 Bloque «Incidencias sin ticket»

| Campo | Tablero (`GET /summary`) | PDF | Excel |
|-------|--------------------------|-----|-------|
| Total | `ticketless.total` | «Incidencias sin ticket: N» | hoja «Resumen», fila nueva |
| Resueltas | `ticketless.resolved` | «Resueltas: N» | igual |
| Sin acción requerida | `ticketless.noActionRequired` | «Sin acción requerida: N» | igual |
| Por tipo | `ticketless.byType[]` | tabla corta | hoja «Resumen», una fila por tipo |
| Nota | `ticketless.note` | «Las incidencias sin ticket no forman parte de los indicadores de tiempo de tickets.» | misma nota en «Resumen» |

En el PDF es la sección «7. Incidencias sin ticket», después de «6. Visitas técnicas»; las siguientes se renumeran (8 a 10).

Con filtro de prioridad: valores 0 y nota «Las incidencias sin ticket no tienen prioridad».

### 1.2 Hoja «Sin ticket» del Excel [FR-118]

| Columna | Contenido |
|---------|-----------|
| Fecha y hora del aviso | `reported_at`, zona `America/Guayaquil`, formato `dd/MM/yyyy HH:mm` |
| Elemento | `ElementLabelComposer` (mismo texto que el Registro) |
| Red | |
| Tipo | rótulo en español |
| Origen | rótulo + detalle |
| Resultado | «Resuelta» o «Sin acción requerida» |
| Acción realizada | |
| Confirmación / Motivo | confirmación si Resuelta, motivo si Sin acción requerida |
| Hora de la solución | vacía con texto «No aplica» si Sin acción requerida |
| Registrado por | nombre visible del autor |

Las filas suman exactamente `ticketless.total`; una prueba compara el número de filas con el total del PDF y del tablero.

### 1.3 Lo que no cambia

Tickets únicos, episodios, promedios T0–T4, denominadores, prioridades, referencias de tiempo, visitas y el reporte de control (`/reports/control`) mantienen su contenido. Las pruebas de 010 de esas cifras se ejecutan sin modificar sus valores esperados [FR-115, FR-117, SC-104].

### 1.4 Huella

La emisión archivada guarda, además de `rowsSha256` (sin cambios), `ticketlessCount` y `ticketlessSha256`: la huella del bloque `ticketless` y de la hoja «Sin ticket» (hora del aviso, tipo, resultado y hora de la solución). Se reconstruye con el mismo corte. Un informe emitido antes de 012 conserva su huella; uno nuevo con el mismo período y sin incidencias sin ticket muestra el bloque con 0.

---

## 2. Reporte de Uptime

`GET /api/v1/uptime/report?format=pdf|xlsx&…filtros` (vigente)

### 2.1 Secciones

| Situación | Sección del PDF | Hoja del Excel |
|-----------|-----------------|----------------|
| Informe semanal oficial habilitado y con datos | «Informe semanal oficial · Porcentaje informado por Enerlink» (reemplaza «PROVISIONAL · …» e «Informe sin horario real · …» para lecturas reconocidas) | «Informe semanal oficial» (reemplaza la hoja «Provisionales» para lecturas reconocidas) |
| Semana exacta | «Uptime calculado con minutos de la semana calendario exacta» (vigente) | hoja vigente |
| 7 días no reconocidas, 24 h, 30 días | «PROVISIONAL · …» (vigente) | «Provisionales» (vigente, solo no reconocidas) |
| Reconocimiento no habilitado | igual que 006 | igual que 006 |

### 2.2 Hoja «Informe semanal oficial»

| Columna | Contenido |
|---------|-----------|
| Semana | «23 nov – 29 nov 2026» |
| Conector, equipo, red | |
| Uptime | número con formato `0.00 %`; texto «Sin medición» o «En revisión» cuando no hay valor |
| Procedencia | «Porcentaje informado por Enerlink» o «Calculado con los cuatro estados entregados por Enerlink» |
| Vía | «Excel semanal» o «Captura» |
| Horario real | Desde y Hasta con segundos, o «Horario real no informado» |
| Disponible, Ocupado, Falla, Fuera de línea | minutos, o «No informado» |
| Método | «Informe semanal oficial» |

Fila final por semana y fila final del rango con la media de pares (FR-131). Un 0 % es el número 0; nunca una celda vacía [FR-141].

### 2.3 Tendencia en el PDF

Una tabla por método con las mismas semanas y estados que la gráfica del tablero: «0,00 %», «Sin medición», «En revisión». No se dibuja una gráfica combinada.

### 2.4 Coherencia comprobable

Para un mismo conjunto (quickstart §B6), una prueba de integración extrae del PDF (texto) y del Excel (celdas) las cifras, rótulos, método, semanas, horas de Enerlink, cobertura y estados, y los compara con `GET /summary` [FR-135, SC-108, SC-109].
