# Validación de la Feature 011 (2026-11-29)

Datos sintéticos y reloj fijo. Los escenarios del [quickstart](../quickstart.md) se cubren con pruebas automáticas que usan los mismos puntos y horas (los puntos de `Feature008Fixtures` hacen de P1 a P68 en las pruebas de API) y con una revisión en navegador sobre una base desechable (`Feature011BrowserSandbox`).

| Escenario | Evidencia | Resultado |
|-----------|-----------|-----------|
| Q1 Grupos de 1, 7 y 12 | `WindowDayGridApiTest` (7 y 12 pares), `WindowDayGridBuilderTest`, `WindowDaysExcelRendererTest` (12 pares) | Pasa |
| Q2 Medianoche | `WindowDayMidnightApiTest`, `PeriodSlicerTest`, `WindowHistoryReadTest` (detalle con tramos) | Pasa |
| Q3 Límites exactos, varios días, abierta | `WindowDayMidnightApiTest`, `PeriodSlicerTest` | Pasa |
| Q4 Estados mixtos | `WindowDayGridApiTest`, `WindowDaysReportApiTest` | Pasa |
| Q5 Más de tres páginas | `WindowDayGridApiTest.paginatesWholeGroups…` (25 grupos, tamaño 10), `WindowDaysReportApiTest.theReportHasTheWholeSet…` | Pasa |
| Q6 Matriz de permisos | `WindowDayGridApiTest`, `WindowDaysReportApiTest`, `IssuedReportAccessApiTest` (roles y combinaciones) | Pasa |
| Q7 PDF en bloques | `WindowDaysPdfRendererTest` (12 pares, 7 pt, piso de 6 pt, continuación, total una sola vez) | Pasa |
| Q8 Excel numérico y fijo | `WindowDaysExcelRendererTest`, `CorporateWorkbookTest` (24:00 = 1, congelado de 3 columnas) | Pasa |
| Q9 y Q10 Paridad y cambios entre lectura y emisión | `WindowDaysReportApiTest.viewAndExcelShowTheSameSlices…` | Pasa |
| Q11 Tope de 50.000 y conjunto vacío | `WindowDaysReportServiceTest`, `WindowDaysReportApiTest.rejectsWithoutRows…`, `Feature011PerformanceBench` (50.001 ventanas) | Pasa |
| Q12 Sin «Días-equipo» | `IntermittencyReportConsistencyTest`, `IntermittencyPdfRendererTest`, `IntermittencyExcelRendererTest`, `WindowDays*RendererTest`, specs del Tablero; `git grep` sin restos | Pasa |
| Q13 Archivados intactos | `IssuedReportAccessApiTest` (copia anterior con «Días-equipo», bytes y huella iguales) | Pasa |
| Q14 Cinco indicadores iguales | `IntermittencyCalculatorTest`, `IntermittencySummaryApiTest` | Pasa |
| Q15 Tarjetas del Tablero | Navegador: 360, 390, 768, 1024 y 1440 px, claro y oscuro, sin desbordes y sin «Días-equipo»; `_dashboard.scss` sin cambios | Pasa; los otros tableros no cambian por construcción (archivo compartido intacto) |
| Q16 Vista Ventanas | Navegador: columnas fijas, comentario completo, tarjetas a 360/390/768; specs de tabla, tarjetas, diálogo y página | Pasa |
| Q17 Publicación | [prepublicacion.md](prepublicacion.md) | Preparada; la ejecuta el responsable |

## Rendimiento (`Feature011PerformanceBench`)

- Vista con 6.000 ventanas, página de 20 grupos: 339 ms (mediana de 9).
- Informe Excel de 50.000 ventanas: 6,4 s. PDF: de 6,3 a 10,8 s. Meta: menos de 30 s.
- Con 50.001 ventanas el informe y la vista se rechazan antes de leer, generar o archivar.

## Regresión

- Backend: `./mvnw.cmd test`, 1.360 pruebas en verde (incluye ArchUnit y `OpenApiContractTest`).
- Frontend: 824 pruebas, `lint`, `format:check` y `build` en verde (bundle inicial 348 kB).

## Pendiente de la persona (SC-005)

Revisión humana: diez filas con más de cinco pares, desplazamiento horizontal, medir si se identifica la fecha y el cargador de una hora en menos de 5 s sin errores. Anotar aquí el resultado cuando se haga.
