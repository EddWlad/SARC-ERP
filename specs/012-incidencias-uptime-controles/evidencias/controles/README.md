# Evidencia US8: controles, filtros e inputs (FR-160 a FR-167)

**Fecha de inicio**: 2026-12-04 · **Tareas**: T101 a T111 · **Contrato**: [ui-controls §9 a §11](../../contracts/ui-controls.md)

## 1. Inventario confirmado (T101)

Conteo leído del código el 2026-12-04, contando aperturas de cada etiqueta:
- Campos: `<mat-form-field>`.
- Fecha nativa: `type="date"` o `datetime-local`.
- Datepicker: `mat-datepicker` o `mat-date-range-picker`.
- Opciones: chips, casillas, radios o interruptores.
- Semanas: `<sarc-week-select>`.

Las diferencias con el inventario del contrato vienen de las historias US1 a US7.

| Módulo | Archivo (`sarc-frontend/src/app/…`) | Campos | Fecha nativa | Datepicker | Opciones | Semanas | Nota |
|--------|-------------------------------------|:-:|:-:|:-:|:-:|:-:|------|
| Autenticación | `features/auth/presentation/login-page/login-page.html` | 2 | – | – | – | – | |
| | `features/auth/presentation/change-password-page/change-password-page.html` | 3 | – | – | – | – | |
| Usuarios | `features/users/presentation/users-page/users-page.html` | 3 | – | – | – | – | |
| | `features/users/presentation/user-form-dialog/user-form-dialog.html` | 4 | – | – | – | – | |
| Inventario | `features/inventory/presentation/inventory-page/inventory-page.html` | 6 | – | – | – | – | |
| | `features/inventory/presentation/equipment-form-dialog/equipment-form-dialog.html` | 13 | – | – | – | – | |
| | `features/inventory/presentation/schedule-dialog/schedule-dialog.html` | 9 | 1 | – | – | – | |
| | `features/inventory/presentation/connector-type-dialog/connector-type-dialog.ts` | 2 | – | – | – | – | |
| | `features/inventory/presentation/external-identity-dialog/external-identity-dialog.ts` | 4 | – | – | – | – | |
| | `features/inventory/presentation/enerlink-portal-identities/enerlink-portal-identities.html` | 5 | – | – | – | – | Feature 014, nuevo en el inventario |
| | `features/inventory/presentation/equipment-import-batch-page/equipment-import-batch-page.html` | – | – | – | 1 | – | |
| Consumo | `features/consumption/presentation/consumption-filter-bar/consumption-filter-bar.ts` | 3 | – | – | – | – | |
| | `features/consumption/presentation/sessions-page/sessions-page.html` | 3 | – | – | – | – | |
| | `features/consumption/presentation/equipment-filter/equipment-filter.ts` | 1 | – | – | – | – | |
| | `features/consumption/presentation/energy-review-dialog/energy-review-dialog.html` | 2 | – | – | – | – | |
| | `features/consumption/presentation/session-action-dialog/session-action-dialog.html` | 5 | 2 | – | – | – | |
| | `features/consumption/presentation/import-batch-page/import-batch-page.html` | 3 | – | – | 3 | – | |
| | `features/consumption/presentation/physical-reviews-page/physical-reviews-page.html` | 2 | – | – | 2 | – | Feature 014, nuevo en el inventario |
| Intermitencias | `features/intermittency/presentation/intermittency-filter-bar/intermittency-filter-bar.ts` | 3 | 2 | – | 2 | – | |
| | `features/intermittency/presentation/capture-page/capture-page.ts` | 5 | 2 | – | 2 | – | |
| | `features/intermittency/presentation/correction-form/correction-form.ts` | 6 | 2 | – | – | – | |
| | `features/intermittency/presentation/import-row-editor/import-row-editor.ts` | 7 | 5 | – | 3 | – | |
| | `features/intermittency/presentation/windows-page/windows-page.ts` | 3 | 2 | – | – | – | |
| | `features/intermittency/presentation/open-windows-panel/close-window-dialog.ts` | 2 | 1 | – | – | – | |
| | `features/intermittency/presentation/point-test-dialog/point-test-dialog.ts` | 3 | 2 | – | 3 | – | |
| | `features/intermittency/presentation/points-filter/points-filter.ts` | 1 | – | – | 2 | – | |
| | `features/intermittency/presentation/point-picker/point-picker.ts` | 1 | – | – | – | – | |
| | `features/intermittency/presentation/reviewed-days-panel/reviewed-days-panel.ts` | 1 | – | – | – | – | |
| | `features/intermittency/presentation/row-decision-panel/row-decision-panel.ts` | 3 | – | – | 5 | – | |
| | `features/intermittency/presentation/justification-dialog/justification-dialog.ts` | 1 | – | – | – | – | |
| Uptime | `features/uptime/presentation/uptime-filter-bar/uptime-filter-bar.ts` | 4 | – | 1 | 2 | 3 | US7: campo de fecha retirado, selector de semanas |
| | `features/uptime/presentation/capture-page/capture-page.ts` | 3 | 2 | – | 1 | 1 | |
| | `features/uptime/presentation/measurement-form/measurement-form.ts` | 11 | 4 | – | 1 | – | US5: «Estados no informados» |
| | `features/uptime/presentation/correction-form/correction-form.ts` | 6 | – | – | 1 | – | |
| | `features/uptime/presentation/justification-dialog/justification-dialog.ts` | 6 | 3 | – | – | – | |
| | `features/uptime/presentation/connector-filter/connector-filter.ts` | 2 | – | – | – | – | |
| | `features/uptime/presentation/pending-links-page/pending-links-page.ts` | 3 | – | – | 2 | – | |
| | `features/uptime/presentation/review-page/review-page.ts` | – | – | – | 6 | – | |
| | `features/uptime/presentation/weekly-cases-section/weekly-cases-section.ts` | – | – | – | 8 | – | Nueva: «Casos semanales» |
| | `features/uptime/presentation/weekly-decision-dialog/weekly-decision-dialog.ts` | 3 | 1 | – | – | – | Nueva: decisiones de casos semanales |
| | `features/uptime/presentation/recognition-panel/` | – | – | – | – | – | Nueva: «Reconocimiento del histórico», solo botones y diálogos de confirmación |
| | `features/uptime/presentation/import-batch-page/import-batch-page.ts` | – | – | – | 2 | – | |
| Incidencias | `features/incidents/presentation/tickets-page/tickets-page.ts` | 6 | – | – | – | – | US2: Registro unificado |
| | `features/incidents/presentation/ticket-create-dialog/ticket-create-dialog.ts` | 15 | 3 | – | 4 | – | US1: elección explícita y campos sin ticket |
| | `features/incidents/presentation/ticketless-detail-page/ticketless-detail-page.ts` | – | – | – | – | – | Nueva: detalle sin ticket |
| | `features/incidents/presentation/ticketless-correction-dialog/ticketless-correction-dialog.ts` | 8 | 2 | – | – | – | Nueva |
| | `features/incidents/presentation/open-ticket-dialog/open-ticket-dialog.ts` | 5 | 1 | – | – | – | Nueva: «Abrir ticket» |
| | `features/incidents/presentation/dashboard-page/dashboard-page.ts` | 4 | – | – | – | – | US6: bloque sin ticket |
| | `features/incidents/presentation/control-page/control-page.ts` | 2 | – | – | – | – | |
| | `features/incidents/presentation/element-picker/element-picker.ts` | 1 | – | – | – | – | |
| | `features/incidents/presentation/site-element-fields/site-element-fields.ts` | 5 | – | – | – | – | |
| | `features/incidents/presentation/asset-search/asset-search.ts` | 1 | – | – | 2 | – | |
| | `features/incidents/presentation/close-dialog/close-dialog.ts` | 11 | 1 | – | – | – | |
| | `features/incidents/presentation/communication-dialog/communication-dialog.ts` | 5 | 1 | – | – | – | |
| | `features/incidents/presentation/event-dialog/event-dialog.ts` | 5 | 1 | – | – | – | |
| | `features/incidents/presentation/handover-dialog/handover-dialog.ts` | 5 | 1 | – | – | – | |
| | `features/incidents/presentation/milestone-dialog/milestone-dialog.ts` | 4 | 1 | – | 1 | – | |
| | `features/incidents/presentation/reopen-dialog/reopen-dialog.ts` | 3 | 1 | – | – | – | |
| | `features/incidents/presentation/visit-dialog/visit-dialog.ts` | 7 | 1 | – | – | – | |
| | `features/incidents/presentation/correction-dialog/correction-dialog.ts` | 4 | – | – | – | – | |
| | `features/incidents/presentation/annul-dialog/annul-dialog.ts` | 1 | – | – | – | – | Reutilizado para sin ticket |
| | `features/incidents/presentation/priority-dialog/priority-dialog.ts` | 2 | – | – | – | – | |
| | `features/incidents/presentation/reclassify-dialog/reclassify-dialog.ts` | 2 | – | – | – | – | |
| | `features/incidents/presentation/evidence-panel/evidence-panel.ts` | 1 | – | – | – | – | |
| | `features/incidents/presentation/message-dialog/message-dialog.ts` | 1 | – | – | 2 | – | |
| | `features/incidents/presentation/numbering-page/numbering-page.ts` | 3 | – | – | – | – | |
| Informes | `features/reports/presentation/issued-reports-page/issued-reports-page.html` | 1 | – | – | – | – | |
| | `features/reports/presentation/managerial-report-dialog/managerial-report-dialog.html` | 7 | 2 | – | – | – | |
| Compartido | `shared/ui/period/period-filter/period-filter.ts` | 1 | – | 2 | 2 | – | Referencia de chips |
| | `shared/ui/week-select/week-select.ts` | 1 | – | 1 | – | – | Nuevo (US7) |
| | `shared/imports/import-dialog/import-dialog.html` | 4 | – | – | – | – | |
| | `shared/imports/import-classification-filter.ts` | – | – | – | 3 | – | |

## 2. Resultado por pantalla y criterio

Criterios de [ui-controls §11](../../contracts/ui-controls.md):
- **Al**: altura y alineación.
- **Et**: etiqueta y nombre accesible.
- **Ay**: ayuda en `mat-hint`.
- **Er**: errores junto al campo.
- **Fo**: foco visible.
- **Te**: teclado.
- **Re**: responsivo, sin desplazamiento horizontal y con objetivos de al menos 24 px.
- **Co**: contraste.
- **Zo**: zoom 200 %.

Leyenda:
- ✓: cumple.
- ✗ (n): hallazgo n de la sección 3.
- ✓ tras corregir: el hallazgo n ya está corregido.
- «pend.»: sin verificar todavía.

| Pantalla | Al | Et | Ay | Er | Fo | Te | Re | Co | Zo |
|----------|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| Autenticación: ingreso | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Autenticación: cambio de contraseña | ✓ | ✓ | ✓ | ✓ | pend. | pend. | pend. | pend. | pend. |
| Usuarios: listado y diálogo | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Inventario: listado, detalle, «Nuevo equipo», «Editar», «Horario», «Nueva identidad externa» | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Consumo: tablero, sesiones, coincidencias, importaciones | ✓ | ✓ tras corregir (11) | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Consumo: diálogos de sesión y de revisión de energía | sin datos | | | | | | | | |
| Intermitencias: tablero, registrar, ventanas, revisión, días revisados, importaciones | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Intermitencias: diálogos de ventanas y prueba de punto | sin datos | | | | | | | | |
| Uptime: Tablero, barra de filtros (US7) y tabla semanal | ✓ | ✓ | ✓ (12) | ✓ | ✓ | ✓ tras corregir (9) | ✓ | ✓ | ✓ |
| Uptime: Captura y «Registrar medición» | ✓ | ✓ | ✓ | ✓ tras corregir (1, 4) | ✓ tras corregir (1) | ✓ | ✓ | ✓ | ✓ |
| Uptime: Corrección | ✓ | ✓ | ✓ | ✓ tras corregir (1, 5) | ✓ | ✓ | ✓ | ✓ | ✓ |
| Uptime: Revisión, «Casos semanales» y su diálogo, «Reconocimiento del histórico» | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Incidencias: Registro y «Registrar incidencia» | ✓ | ✓ | ✓ (6) | ✓ | ✓ tras corregir (3) | ✓ tras corregir (3) | ✓ tras corregir (2) | ✓ | ✓ |
| Incidencias: detalle de ticket y sus diálogos | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ tras corregir (7) | ✓ | ✓ |
| Incidencias: detalle sin ticket, «Corregir datos», «Anular», «Abrir ticket» | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ tras corregir (7) | ✓ | ✓ |
| Incidencias: Tablero, Control, Numeración | ✓ | ✓ tras corregir (11) | ✓ | ✓ | ✓ | ✓ tras corregir (10) | ✓ (8) | ✓ | ✓ |
| Informes: emitidos | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Informes: «Informe gerencial» | sin datos | | | | | | | | |

«sin datos»: el sandbox no tiene registros que abran ese diálogo. Se revisó el código: cada campo requerido tiene su `mat-error`, y la prueba de componente del diálogo ya existe. «Cambio de contraseña» solo se abre cuando la cuenta debe cambiarla; se revisó en código.

### Cómo se verificó

- **Entorno**: sandbox de navegador de la Feature 012 sobre una base desechable (Testcontainers), en el puerto 4208, con los roles analista y administrador. La incidencia sin ticket y el ticket de prueba se crearon solo en esa base.
- **Rutas**: barrido automático de 28 rutas a 360, 587, 1024 y 1440 px, y a 720 × 450 px, que equivale al zoom 200 % sobre 1440 × 900. Por ruta comprueba:
  - Altura de 56 px y `floatLabel="always"`.
  - Etiqueta y nombre accesible.
  - Ayuda escrita en el `placeholder`.
  - Objetivos menores de 24 × 24 px.
  - Textos cortados y desplazamiento horizontal.
- **Contraste**: barrido del texto visible a 1440 px, en tema claro y oscuro.
- **Diálogos**: se abre cada uno con el foco en su botón y se audita igual. Después se envía vacío y se comprueba que cada `mat-error` visible esté en el `aria-describedby` de su control. Al final se cierra con Esc y se comprueba que el foco vuelve al botón de origen.
- **Teclado real**: en «Registrar incidencia», Enter abre el diálogo y el foco cae en la primera opción. Las flechas eligen «Sin ticket» y Tab avanza con un anillo de foco visible. Esc pide confirmar si hay cambios.
- **axe-core 4.14.1** (dependencia de desarrollo; reglas WCAG 2.0, 2.1 y 2.2 A y AA):
  - **Navegador**: las 28 rutas a 1440 px en tema claro y oscuro, y a 360 px.
  - **Diálogos en el navegador**, en tema oscuro y una muestra en claro: cada uno al abrir y tras un envío vacío.
    - Incidencias: «Registrar incidencia» con y sin «Sin ticket», los diálogos del detalle sin ticket y los del ticket.
    - Uptime: «Registrar medición» y el diálogo de «Casos semanales».
    - Inventario y Usuarios: sus diálogos de alta y edición.
    - Las cuatro «Nueva importación».
  - **Ingreso**: limpio con y sin errores.
  - **Resultado**: tres violaciones `scrollable-region-focusable`, hallazgos 9 y 10, ya corregidas. Al repetir, 0 violaciones.
  - **Pruebas de componente**: el ayudante `shared/testing/axe.ts` corre en jsdom, sin la regla de contraste, que se mide en el navegador.
    - Lo usan los 12 diálogos de ticket, «Registrar incidencia», el detalle sin ticket, «Registrar medición» y Corrección de uptime.
    - También «Casos semanales», su diálogo, «Reconocimiento del histórico», la barra de filtros de Uptime, `week-select` y `period-filter`.
    - `axe.spec.ts` comprueba que el ayudante sí detecta un botón sin nombre y un campo sin etiqueta.
- **Revisión de diseño**: la crítica de `impeccable` se hizo antes en esta historia sobre «Casos semanales», su diálogo y «Reconocimiento del histórico».
  - Sus correcciones están en esos componentes.
  - La revisión de accesibilidad se hizo con axe y las comprobaciones manuales de esta sección.
- **Capturas** (una por pantalla principal de la feature, en anchos y temas que se alternan):
  - `registrar-incidencia-sin-ticket-390-oscuro.jpg`
  - `captura-medicion-errores-1440-oscuro.jpg`
  - `uptime-revision-casos-semanales-1440-oscuro.jpg`
  - `ticket-detalle-1440-oscuro.jpg`
  - `incidencias-tablero-360-claro.jpg`
  - `uptime-tablero-360-claro.jpg`

### Decisiones

- **Anillo de foco**: se mantiene el del sistema de diseño (`outline` de 2 px en `--mat-sys-primary`, 3 px en algunos controles de Material). FR-163 pide foco visible, no un grosor fijo.
- **«Guardar» deshabilitado**: en Intermitencias › Registrar y en «Corregir datos», «Guardar» sigue deshabilitado hasta que el formulario es válido o cambia. Es el comportamiento existente y no se altera (FR-167).
- **MatInput y `aria-invalid`**: MatInput no pone `aria-invalid` en un requerido vacío, pero asocia el error con `aria-describedby`. Eso basta para que el lector de pantalla lo anuncie.

## 3. Hallazgos

| n | Pantalla | Criterio | Hallazgo | Corrección |
|---|----------|----------|----------|------------|
| 1 | Uptime: «Registrar medición» y Corrección | Er, Fo | Los minutos vacíos decían solo «Requerido». Al guardar, el foco no iba al primer campo con error. | Cada campo dice qué falta («Ingrese los minutos disponibles»…). Al fallar el guardado se enfoca el primer campo inválido. Prueba en `measurement-form.spec.ts`. |
| 2 | Incidencias: «Registrar incidencia» | Re | En la columna flexible del diálogo, el botón «Más datos» se encogía a 20 px de alto. | `.more-toggle { align-self: flex-start; flex: none; }` |
| 3 | Todos los diálogos con `guardUnsavedChanges` | Fo, Te | La confirmación «Descartar cambios» abría con el foco en «Descartar». Esc seguido de Enter borraba lo digitado. | `focusCancel: true`: el foco inicial queda en «Cancelar». Prueba en `unsaved-changes.spec.ts`. |
| 4 | Uptime: «Registrar medición», períodos con fechas | Er | Con «Desde (fecha)» o «Hasta (fecha)» vacíos, el campo quedaba en rojo sin decir por qué. El foco iba ahí sin ningún mensaje. | `mat-error` en ambos campos: «Indique la fecha Desde» y «Indique la fecha Hasta». Prueba en `measurement-form.spec.ts`. |
| 5 | Uptime: Corrección | Er | Con «Justificación» vacía, el campo quedaba en rojo sin mensaje. | `mat-error`: «Escriba la justificación de la corrección». Prueba en `correction-form.spec.ts`. |
| 6 | Incidencias: «Registrar incidencia», «Equipo afectado» | Ay | El `placeholder` «Nombre o código del equipo» es un ejemplo y el campo tiene etiqueta, así que se acepta. En tema oscuro, el color de Material M3 para el `placeholder` (`on-surface-variant`) casi no se distingue del valor (`on-surface`). Es un estilo global, fuera del alcance de US8. | Sin cambio. Queda como observación para Polish. |
| 7 | Detalle de ticket y detalle sin ticket | Re | Los enlaces de vuelta «Tickets» y «Registro» medían 21 px de alto. | `min-height: 24px`. Prueba en `ticket-detail-page.spec.ts` y `ticketless-detail-page.spec.ts`. |
| 8 | Tablero, Registro y Control de incidencias | Re | Tres enlaces miden menos de 24 px de alto: «Ver el listado» (19 px) y los códigos de ticket de las tablas (21 px). | Sin cambio. «Ver el listado» está dentro de una frase. Los códigos tienen uno por celda en filas de 48 px o más. Ambos caen en las excepciones de WCAG 2.5.8 (en línea y espaciado). |
| 9 | Uptime: Tablero, tabla «Informe semanal oficial · conectores» | Te | axe (`scrollable-region-focusable`): la tabla se desplaza a lo ancho, pero no se alcanzaba con el teclado. | `tabindex="0"`, `role="region"` y `aria-labelledby` con el título de la sección. Prueba en `dashboard-page.spec.ts` (Uptime). |
| 10 | Incidencias: Tablero, «Indicadores de tiempo» y «Referencias operativas» | Te | axe a 360 px: las dos tablas se desplazan a lo ancho sin alcanzarse con el teclado. | Mismo patrón que el hallazgo 9. Prueba en `dashboard-page.spec.ts` (Incidencias). |
| 11 | Selector de período compartido (Consumo, Tablero y Control de incidencias) | Et | El chip activo no tenía `aria-selected="true"`: el lector de pantalla no anunciaba el período elegido. Es el mismo defecto que US7 corrigió en Uptime. | El chip sigue seleccionable y, si se pulsa otra vez, la lista lo vuelve a marcar. El período no cambia. Pruebas en `period-filter.spec.ts`. |
| 12 | Uptime: Tablero a 360 px, filtro «Equipo» | Ay | El `placeholder` «Nombre o código del equipo» se corta en la columna angosta; la etiqueta se lee completa. | Sin cambio: es una ayuda de ejemplo y la etiqueta nombra el campo. Queda como observación para Polish. |
