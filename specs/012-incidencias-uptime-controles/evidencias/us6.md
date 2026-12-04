# Evidencia US6: incidencias sin ticket en el Tablero y el reporte de gestión

**Fecha**: 2026-12-04 · **Tareas**: T090 a T096 · **Quickstart**: A16

## Qué se entregó

- **Backend** (`modules/incident`):
  - `IncidentManagementQuery` calcula el bloque `ManagementData.Ticketless` con el mismo corte que el resto del reporte (research R6).
    - Cuenta las incidencias con la hora del aviso en `[from, to)` que existían al corte y que entonces no estaban anuladas ni convertidas.
    - Aplica los filtros de red, clase y tipo.
    - Con filtro de prioridad vale 0 y lleva la nota «Las incidencias sin ticket no tienen prioridad».
  - `GET /summary` agrega `ticketless` (`total`, `resolved`, `noActionRequired`, `byType[]`, `note`).
  - PDF: nueva sección «7. Incidencias sin ticket», con los tres conteos, el reparto por tipo y la nota. Las secciones siguientes pasan a 8, 9 y 10.
  - Excel:
    - La hoja «Resumen» suma las filas «Incidencias sin ticket», «Resueltas», «Sin acción requerida» y una fila por tipo.
    - La hoja nueva «Sin ticket» lleva las columnas de contracts/reports.md §1.2. Si no hubo acción, la hora de la solución dice «No aplica».
  - Huella: la emisión guarda `ticketlessCount` y `ticketlessSha256`, aparte de `rowsSha256`. Así no cambia la huella de los informes emitidos antes de 012.
- **Frontend** (`features/incidents`): el Tablero muestra el panel «Incidencias sin ticket» (conteos, reparto por tipo y nota), separado de los indicadores de tiempo.

## Verificación

| Comprobación | Resultado |
|--------------|-----------|
| `TicketlessCountsTest` (3) | 3 que cuentan (2 resueltas y 1 sin acción requerida), más una anulada y una convertida después del corte. Con un corte anterior cuentan las 5; antes de que existieran, 0. Filtros de clase y tipo; prioridad en 0 con su nota; se cumplen `total = resolved + noActionRequired`, `Σ byType = total` y número de filas igual al total |
| `ManagementReportApiTest` (+3) | A16: tablero, PDF y Excel dicen «3 / 2 / 1» y la hoja «Sin ticket» tiene 3 filas. Totales, medidas, validación, repartos, referencias, visitas y abiertos al corte son idénticos antes y después de registrar las incidencias sin ticket. El filtro de prioridad da 0. Un informe emitido antes conserva `rowsSha256` y `ticketlessSha256` al reconstruirlo con su corte |
| Suite completa del backend | 1.647 pruebas, 0 fallos, 2 omitidas (`mvnw verify`) |
| Pruebas de 010 | Las cifras esperadas no cambian. Solo se actualizaron los títulos de sección del PDF (renumerados) y la lista de hojas del Excel (`ManagementReportTest`, escenario 34) |
| Frontend | `dashboard-page.spec` y `dashboard-facade.spec` cubren el bloque propio. 959 pruebas, lint y build limpios |
| Contrato | `openapi.json` y tipos regenerados; [`contracts/reports.md`](../contracts/reports.md) actualizado (sección del PDF y huella) |

## Revisión de código (propia, acotada a US6)

- **Límite documentado**: el estado al corte se reconstruye con `created_at`, `annulled_at` y `converted_at`. El resultado (Resuelta o Sin acción requerida) y el tipo se leen como están hoy. Si se corrigen después de emitir un informe, la reconstrucción con ese corte puede diferir en el reparto, aunque no en el total. Es lo que fija research R6; la historia de correcciones queda en `inc_ticketless_event`.
- La consulta trae las incidencias del período y filtra en memoria. El volumen esperado es bajo (decenas al mes), igual que en el resto del reporte.
- `CommunicationDialogSpec` falló una vez porque el minuto cambió durante la prueba. Es intermitente, ya existía y no tiene relación con US6.
