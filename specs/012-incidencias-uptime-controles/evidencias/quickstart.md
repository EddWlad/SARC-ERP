# Recorrido del quickstart A–E (T116)

- **Fecha:** 2026-12-05.
- **Entorno:** sandbox `Feature012BrowserSandbox`, con PostgreSQL desechable de Testcontainers y datos sintéticos. El frontend de QA corre en el puerto 4208.
- **Sesión:** la abrió el responsable en el panel del navegador.
- **Anchos:** escritorio de 1440 px y 360 px.
- **Datos:** no se usaron datos reales. La numeración de desarrollo del sandbox empieza en 9001.

Los cronómetros de SC-101 y SC-108 quedan para T120. Lo que el quickstart verifica con pruebas automáticas aparece en la columna «Cómo» con la prueba correspondiente.

## A. Incidencias con ticket opcional

| # | Cómo | Resultado |
|---|---|---|
| A5 | Navegador, 1440 px | Al abrir «Registrar incidencia», ninguna opción de «¿Abre un ticket?» está marcada y «Guardar» está deshabilitado. Cumple. |
| A3/A4 | Navegador | «Sin ticket», servicio de chatbot, «Sin acción requerida»: no aparecen campos de acción ni hora de solución; solo se pide «Motivo». Se guardó como «Sin ticket · Sin acción requerida» y abrió su detalle. Cumple. |
| A6 | Navegador | Al enviar sin la hora del aviso ni el motivo, se muestran «Indique la hora del aviso» e «Indique el motivo» bajo cada campo, y la descripción digitada se conserva. Cumple. Los casos de aviso futuro y de solución antes del aviso están en `TicketlessIncidentApiTest`. |
| A9 | Navegador | «Abrir ticket» crea TICKET-9001 con el mismo elemento, tipo, origen y descripción. T0 es 06:30, retroactivo, con el motivo automático «Hora del aviso de la incidencia registrada sin ticket». La cronología empieza con «Gestión previa sin ticket», con su autor y su hora originales. Cumple. |
| A14 | Navegador | Tras la conversión, el Registro muestra una sola fila, TICKET-9001 («1 – 1 de 1»). Cumple. Filtros, búsqueda, orden y páginas en `IncidentRegistryApiTest`. |
| A1, A2, A7, A8, A10–A13, A15–A17 | `TicketlessIncidentApiTest`, `TicketlessConversionApiTest`, `TicketlessConversionConcurrencyTest`, `IncidentRegistryApiTest`, `ManagementReportApiTest`, `TicketlessSecurityTest`, `IncidentSecurityTest` (suite completa en verde, T117) | Cumplen. |

## B. Informe semanal oficial

| # | Cómo | Resultado |
|---|---|---|
| B4 | Navegador, «Uptime › Revisión», 1440 px | «Casos semanales» lista el par duplicado del sandbox (conector 1, semana del 23 al 29 de noviembre, 2 candidatas), con filtros por motivo y «Resolver en lote». Cumple. Las decisiones están en `WeeklyReviewApiTest`. |
| B5 | Navegador, Tablero | El bloque «Informe semanal oficial» muestra «Porcentaje informado por Enerlink» con su semana, separado de «Últimos 7 días». Cumple. Las cifras (80,00 %) están en `WeeklyOfficialCalculatorTest` y `WeeklyOfficialSummaryApiTest`. |
| B1–B3, B6–B8 | `WeeklyRecognitionApiTest`, `WeeklyRecognitionInterruptionTest`, `Feature012UptimeCoherenceTest`, `WeeklyReportCaptureApiTest`, y la evidencia de `reconocimiento/` | Cumplen. B2 sobre una copia de producción queda pendiente (T012, requiere autorización). |

## C. Cero por ciento

`ZeroPercentTraceTest` y `evidencias/us5.md`: las pruebas están en verde. No se repitió en el navegador.

## D. Selectores, filtros y campos

| # | Cómo | Resultado |
|---|---|---|
| D1 | Navegador, 360 px | Con «Últimos 7 días», el selector compacto muestra la semana más reciente (23 al 29 de noviembre de 2026), mide 328 px y no desborda. Cumple. |
| D5 | Navegador | El calendario de rango aparece solo en «Personalizado»; con «Últimos 7 días» aparece el selector de semanas. Cumple. |
| D6 | Navegador | El chip activo queda con `aria-selected="true"` y es el único. Cumple. |
| D2–D4, D7 | `evidencias/us7.md` y `evidencias/controles/` (axe y matriz, T110) | Cumplen. |

Sin desplazamiento horizontal a 360 px en «Incidencias» (Registro, Tablero, Control) ni en «Uptime» (Tablero, Captura, Revisión): `scrollWidth − clientWidth = 0` en las seis rutas.

## E. Regresión, permisos y rendimiento

| Comprobación | Evidencia |
|---|---|
| Regresión de negocio | `Feature012RegressionBaseline` en verde (T112) |
| Seguridad | `evidencias/seguridad.md` (T114) |
| Arquitectura y migraciones | `evidencias/seguridad.md`, sección de T115 |
| Rendimiento | `evidencias/rendimiento.md` (T113) |
| Suite completa | `evidencias/puertas-finales.md` (T117) |

## Observaciones

1. **El panel «Reconocimiento del histórico» del sandbox muestra «Aplicado el · 0 lecturas procesadas · Las lecturas no coinciden antes y después».**
   - **Causa:** el fixture `WeeklyOfficialFixture.enableRecognition` inserta una ejecución `COMPLETED` sin hora de fin, sin conteo y sin huellas. El servicio real nunca deja una ejecución así: al terminar completa los tres datos, como verifican `WeeklyRecognitionApiTest` y `rendimiento.md`.
   - **Efecto:** solo aparece en el sandbox; no es un defecto del producto.
   - **Mejora posible:** que el sandbox aplique el reconocimiento por la API en lugar de insertarlo.

## Corrección del 2026-12-05

Tras este recorrido el responsable corrigió dos puntos (CC-PRD-012, decisiones 11 y 12):

- **A3, A4, A6 y A9 quedan sustituidos.** «Sin ticket» usa el mismo formulario que un ticket y abre el mismo detalle, con T0 a T4; ya no hay resultado, hora del aviso aparte ni «Abrir ticket» con «Gestión previa». El número se asigna después con «Asignar ticket». Lo cubren `TicketlessFlowApiTest`, `IncidentRegistryApiTest` y las pruebas de `ticket-create-dialog`, `ticket-detail-facade` y `tickets-page`.
- **B5 y la observación 1.** El bloque «Informe semanal oficial» ya no depende de una ejecución `COMPLETED` del reconocimiento; el fixture `enableRecognition` se retiró.

