# Contrato de interfaz: selector de semanas, pantallas nuevas e inventario de controles

**Spec**: FR-101, FR-102, FR-108 a FR-111, FR-123 a FR-126, FR-127, FR-141, FR-146, FR-150 a FR-153, FR-160 a FR-167 | **Base**: `sarc-frontend/DESIGN.md`, `shared/ui/*`, Angular Material 3

---

## 1. `sarc-week-select` (nuevo, `shared/ui/week-select/`)

| Entrada / salida | Tipo | Uso |
|------------------|------|-----|
| `weeks` | `input.required<WeekOption[]>()` | Opciones de `GET /api/v1/uptime/weeks` |
| `value` | `model<string \| null>()` | Lunes `yyyy-MM-dd` |
| `label` | `input<string>('Semana')` | Etiqueta visible |
| `allowOther` | `input<boolean>(false)` | Agrega «Otra semana…» (solo Captura) |
| `hint` | `input<string \| null>()` | Ayuda bajo el campo |
| `loading` | `input<boolean>(false)` | Deshabilita y anuncia «Cargando semanas» |

Comportamiento:

- `mat-form-field appearance="outline" floatLabel="always" subscriptSizing="dynamic"` con `mat-select`; ancho mínimo 220 px, máximo 280 px; en `injectIsHandset()` ocupa la fila completa.
- Opción: «23 nov – 29 nov 2026» y, si `hasReadings = false`, una segunda línea «Sin lecturas»; si `officialStatus = IN_REVIEW`, «En revisión». El estado va en texto, no solo en color.
- Sin opciones: campo deshabilitado con la ayuda «No hay semanas con datos para estos filtros» [US7-5].
- «Otra semana…» abre un `mat-datepicker` que solo habilita lunes de semanas cerradas (`matDatepickerFilter`); al elegir, la semana se agrega a la lista y queda seleccionada. Cerrar el calendario devuelve el foco al selector.
- Teclado: `Enter`/`Espacio` abre, flechas recorren, letras saltan, `Esc` cierra y devuelve el foco [FR-163]. Cambiar de semana desde el tablero: 2 acciones (abrir, elegir) [SC-112].

Uso:

| Pantalla | Fuente | `allowOther` | Reemplaza |
|----------|--------|--------------|-----------|
| `uptime-filter-bar` con «Últimos 7 días» | `purpose=DASHBOARD` + filtros activos | no | `input type="date"` «Semana de referencia (lunes)» [FR-150] |
| `capture-page` de Uptime, tipos «Últimos 7 días» e «Informe semanal oficial» | `purpose=CAPTURE` (+ `connectorId`): 12 últimas semanas cerradas más «Otra semana…» [FR-151] | sí | `input type="date"` «Semana de referencia del informe» [FR-127, FR-151] |

Al elegir «Últimos 7 días», el selector toma `defaultWeek` (la semana más reciente con datos para los filtros) [FR-151]. La apertura del tablero con «Más reciente» no usa esta lista: sigue FR-134. Cuando cambian los filtros del tablero y la semana elegida ya no está en la lista, se selecciona la más reciente y se anuncia en la región `aria-live` existente del tablero.

## 2. Barra de filtros de Uptime

- Chips vigentes («Más reciente», «Semanas oficiales», «Últimas 24 horas», «Últimos 7 días», «Últimos 30 días», «Personalizado») como `mat-chip-listbox` de selección única con `aria-label="Período"`; el chip activo tiene `aria-selected="true"`, marca visible y el texto del período aplicado debajo («Semana 23 nov – 29 nov 2026») [FR-153].
- `mat-date-range-input` solo con «Personalizado», límite 366 días vigente [FR-152].
- «Semanas oficiales»: muestra «Desde la semana» y «Hasta la semana» con dos `sarc-week-select`; vacíos = desde el primer informe semanal oficial hasta la última semana cerrada (R12).

## 3. Tablero de Uptime

- Bloque «Informe semanal oficial» con KPI, cobertura, «En revisión: N» y método. Sin la etiqueta PROVISIONAL [FR-129].
- Dos gráficas `sarc-chart-view`, una por método, cada una con su título y método; `values: (number | null)[]`; `null` se rotula «Sin medición» o «En revisión» en tooltip y en la tabla accesible que acompaña a cada gráfica. Un solo punto: radio 3, etiqueta de valor visible [FR-133, SC-110].
- Tabla de conectores: columna «Procedencia» y «Vía».

## 4. Captura de Uptime

- Nuevo tipo «Informe semanal oficial» en el selector de tipo de captura.
- «Horario real (opcional)»: Desde y Hasta `datetime-local` con `step="1"` (segundos); vacío = «Horario real no informado».
- Casilla «Enerlink solo informó el porcentaje» (`statesReported = false`): oculta los cuatro estados y muestra «No informado» [FR-145].
- Acción «Semana completa fuera de línea» (botón de texto): rellena 0, 0, 0, 10.080 y 0 % solo si el tipo es semanal y la semana elegida está cerrada. Los valores quedan editables y la lectura se guarda con el mismo origen de ingreso manual que los valores digitados, sin marca de cálculo automático; la auditoría del registro conserva los valores enviados [FR-142].
- Observaciones: `mat-error` bajo cada campo con «se digitó X; debería ser Y», resumen en `.form-alert role="alert"` arriba del formulario, foco al primer campo con error. El formulario nunca se reinicia ante un error [FR-146, FR-164].

## 5. Registro de Incidencias

- Pestaña «Registro» (antes «Tickets»); ruta nueva `registro`, con redirección desde `tickets` para enlaces guardados [FR-101].
- Botón «Registrar incidencia» (icono `plus`) [FR-101].
- Barra de filtros con `--sarc-filter-columns`: «Registro» (`mat-button-toggle-group`: Todas / Con ticket / Sin ticket), estado, red, tipo, clase, búsqueda; prioridad y responsable siguen y muestran la ayuda «Solo tickets» [FR-108].
- Columna número: `TICKET-NNN` o la insignia de texto «Sin ticket»; columna estado con insignias de `_badges.scss` y texto [FR-109].
- Detalle de incidencia sin ticket: ruta `registro/sin-ticket/:id`, mismas secciones que el detalle de ticket (datos, evidencias, historia), acciones «Abrir ticket», «Corregir», «Anular», «Agregar evidencia».

## 6. Diálogo «Registrar incidencia»

- Título «Registrar incidencia», ancho `WIDE_DIALOG` (760 px), `guardUnsavedChanges`.
- Primer grupo: `mat-radio-group` obligatorio con «Abrir ticket» (ayuda: «Para revisión técnica, visita o seguimiento formal») y «Sin ticket» (ayuda: «La incidencia ya se resolvió o no requiere acción»). Sin opción marcada. «Guardar» deshabilitado hasta elegir; si se intenta enviar, `mat-error` «Elija si abre un ticket o la registra sin ticket» [FR-102].
- Campos comunes (elemento, tipo, descripción, origen, evidencia) en el mismo orden actual.
- «Sin ticket»: hora del aviso (`datetime-local`), resultado (`mat-radio-group` «Resuelta» / «Sin acción requerida», sin valor inicial), y según el resultado: acción realizada, cómo se confirmó y hora de la solución (propuesta: ahora) o motivo [FR-104].
- «Abrir ticket»: campos actuales de 010 sin cambios [FR-103].

## 7. Diálogo «Abrir ticket» desde el registro

Resumen del registro de solo lectura, T0 propuesto (= hora del aviso) editable con motivo si cambia, prioridad propuesta con motivo si cambia, aviso de ticket abierto si aplica. Botón «Abrir ticket». Ante 409 `TICKETLESS_ALREADY_CONVERTED`, mensaje «Esta incidencia ya tiene el ticket TICKET-NNN» con enlace.

## 8. Revisión de casos semanales (Uptime › Revisión)

Nueva sección «Casos semanales» con chips por motivo y conteo, filtro «Mismo porcentaje», tabla de casos con candidatas expandibles, selección múltiple solo en duplicados con mismo porcentaje, acción «Resolver en lote» (diálogo con vía y justificación) y acción individual por caso. Tras un lote, resumen «Aplicados N · Siguen en revisión M» con la lista de los que siguen [FR-123, FR-124].

La sección está disponible antes y después de aplicar el reconocimiento: el analista puede dejar resueltos los duplicados antes de habilitar la vista oficial. El tablero y los reportes siguen sujetos a `weeklyOfficial.enabled` (research R9). Visible para Administrador y Analista; Gerente, Supervisor y Asistente no la ven [FR-137].

### 8.1 Panel «Reconocimiento del histórico» (solo Administrador)

Panel en la misma pantalla de Revisión, debajo de «Casos semanales», con el patrón de tarjeta de `shared/ui` y sin controles nuevos. Para los demás roles no se renderiza, y la API responde 403 [FR-126, contrato de Uptime §5].

| Elemento | Contenido |
|----------|-----------|
| Encabezado | Título, estado actual en texto («Sin aplicar», «En curso», «Interrumpido», «Falló», «Aplicado», «Revertido») y versión de política `012-WEEKLY-1`. Al abrir la pantalla, el estado y el `runId` salen de `GET …/recognition/current` (204 = «Sin aplicar») |
| Resumen | Tras «Ver resumen» (`GET …/recognition/preview`): tabla por semana (reconocidas, en revisión, no aplican) y totales por motivo; histograma del margen (`0-1`, `1-3`, `3-7`, `7-10`, `>10` días) como tabla accesible; sensibilidad del margen (3, 7 y 10 días). Indica la fecha y hora de la simulación |
| Carga del resumen | La simulación puede tardar hasta 30 s. Mientras calcula, «Ver resumen» y «Aplicar reconocimiento» quedan deshabilitados, el botón muestra un indicador de progreso indeterminado y la región `aria-live="polite"` anuncia «Calculando resumen…». La tabla anterior, si la hay, sigue visible con la nota «Resumen anterior del {fecha y hora}» hasta recibir la nueva. Si falla o se agota el tiempo, `.form-alert role="alert"` con «No se pudo calcular el resumen. Intente de nuevo.»; el resumen anterior no habilita «Aplicar» |
| Avance | Con `RUNNING`: lotes procesados y total en una barra con `aria-valuenow`, y el texto «Procesando lote X de Y» en la región `aria-live="polite"`. Se actualiza consultando `GET …/recognition/{runId}` cada 5 s mientras la pestaña está visible |
| Resultado | Con `COMPLETED`: fecha, autor, huella antes y después («coinciden»), y los mismos totales del resumen. Con `FAILED`: el motivo en texto según `failureReason` |
| Aviso de horario | Siempre visible antes de aplicar: «Ejecute el reconocimiento fuera del horario de captura y avise a los analistas: si alguien valida, corrige, excluye o importa lecturas mientras corre, habrá que revertirlo y volver a aplicarlo.» |

Acciones según el estado, como botones con etiqueta de texto:

| Estado | Acciones |
|--------|----------|
| Sin ejecución o última `REVOKED` | «Ver resumen»; «Aplicar reconocimiento», habilitado solo después de ver el resumen en esta sesión |
| `QUEUED` o `RUNNING` | ninguna (solo el avance) |
| `INTERRUPTED` | «Continuar» (`retry`) y «Revertir» |
| `FAILED` con `failureReason = ERROR` | «Continuar» (`retry`) y «Revertir» |
| `FAILED` con `failureReason = CHECKSUM_CHANGED` | solo «Revertir», con el texto «Las mediciones cambiaron durante la ejecución. Revierta y vuelva a aplicar fuera del horario de captura.» |
| `COMPLETED` | «Ver resumen» y «Revertir» |

Confirmaciones:

- **Aplicar**: diálogo de confirmación con los totales del resumen visto y el aviso de horario; botón «Aplicar», y foco inicial en «Cancelar». Envía una `Idempotency-Key` nueva generada en el cliente y la conserva para reintentos de red.
- **Revertir**: diálogo con motivo obligatorio (reutiliza `justification-dialog` de Uptime, máximo 500 caracteres, `mat-error` si está vacío) y el texto «La vista volverá a la presentación anterior; ninguna lectura cambia.»
- **Errores 409**: `UPTIME_RECOGNITION_ALREADY_ACTIVE` y `UPTIME_RECOGNITION_RETRY_NOT_ALLOWED` se muestran en `.form-alert role="alert"` con el estado vigente recargado.

Teclado y foco: al cerrar un diálogo, el foco vuelve al botón que lo abrió; el orden de tabulación sigue el orden visual [FR-163].

---

## 9. Inventario de FR-160

Columnas: campos (`mat-form-field`), fecha nativa (`date`/`datetime-local`), selector de fecha Material, chips/casillas/radios/toggles. «Cambio 012» indica si la pantalla cambia funcionalmente; las demás solo se verifican y se corrigen si fallan.

| Módulo | Archivo (`sarc-frontend/src/app/…`) | Campos | Fecha nativa | Datepicker | Chips etc. | Cambio 012 |
|--------|-------------------------------------|:-:|:-:|:-:|:-:|---|
| Autenticación | `features/auth/presentation/login-page/login-page.html` | 2 | – | – | – | – |
| | `features/auth/presentation/change-password-page/change-password-page.html` | 3 | – | – | – | – |
| Usuarios | `features/users/presentation/users-page/users-page.html` | 3 | – | – | – | – |
| | `features/users/presentation/user-form-dialog/user-form-dialog.html` | 4 | – | – | – | – |
| Inventario | `features/inventory/presentation/inventory-page/inventory-page.html` | 6 | – | – | – | – |
| | `features/inventory/presentation/equipment-form-dialog/equipment-form-dialog.html` | 13 | – | – | – | – |
| | `features/inventory/presentation/schedule-dialog/schedule-dialog.html` | 9 | sí | – | – | – |
| | `features/inventory/presentation/connector-type-dialog/connector-type-dialog.ts` | 2 | – | – | – | – |
| | `features/inventory/presentation/external-identity-dialog/external-identity-dialog.ts` | 4 | – | – | – | – |
| | `features/inventory/presentation/equipment-import-batch-page/equipment-import-batch-page.html` | – | – | – | sí | – |
| Consumo | `features/consumption/presentation/consumption-filter-bar/consumption-filter-bar.ts` | 3 | – | – | – | – |
| | `features/consumption/presentation/sessions-page/sessions-page.html` | 3 | – | – | – | – |
| | `features/consumption/presentation/equipment-filter/equipment-filter.ts` | 1 | – | – | – | – |
| | `features/consumption/presentation/energy-review-dialog/energy-review-dialog.html` | 2 | – | – | – | – |
| | `features/consumption/presentation/session-action-dialog/session-action-dialog.html` | 5 | sí | – | – | – |
| | `features/consumption/presentation/import-batch-page/import-batch-page.html` | 1 | – | – | sí | – |
| Intermitencias | `features/intermittency/presentation/intermittency-filter-bar/intermittency-filter-bar.ts` | 3 | sí | – | sí | – |
| | `features/intermittency/presentation/capture-page/capture-page.ts` | 5 | sí | – | sí | – |
| | `features/intermittency/presentation/correction-form/correction-form.ts` | 6 | sí | – | – | – |
| | `features/intermittency/presentation/import-row-editor/import-row-editor.ts` | 7 | sí | – | sí | – |
| | `features/intermittency/presentation/windows-page/windows-page.ts` | 3 | sí | – | – | – |
| | `features/intermittency/presentation/open-windows-panel/close-window-dialog.ts` | 2 | sí | – | – | – |
| | `features/intermittency/presentation/point-test-dialog/point-test-dialog.ts` | 3 | sí | – | sí | – |
| | `features/intermittency/presentation/points-filter/points-filter.ts` | 1 | – | – | sí | – |
| | `features/intermittency/presentation/point-picker/point-picker.ts` | 1 | – | – | – | – |
| | `features/intermittency/presentation/reviewed-days-panel/reviewed-days-panel.ts` | 1 | – | – | – | – |
| | `features/intermittency/presentation/row-decision-panel/row-decision-panel.ts` | 3 | – | – | sí | – |
| | `features/intermittency/presentation/justification-dialog/justification-dialog.ts` | 1 | – | – | – | – |
| Uptime | `features/uptime/presentation/uptime-filter-bar/uptime-filter-bar.ts` | 5 | sí | sí | sí | selector de semanas, chips anunciados |
| | `features/uptime/presentation/capture-page/capture-page.ts` | 4 | sí | – | sí | tipo semanal, selector de semanas |
| | `features/uptime/presentation/measurement-form/measurement-form.ts` | 9 | sí | – | – | estados no informados, errores por campo, semana completa |
| | `features/uptime/presentation/correction-form/correction-form.ts` | 6 | – | – | sí | errores por campo |
| | `features/uptime/presentation/justification-dialog/justification-dialog.ts` | 6 | sí | – | – | – |
| | `features/uptime/presentation/connector-filter/connector-filter.ts` | 2 | – | – | – | – |
| | `features/uptime/presentation/pending-links-page/pending-links-page.ts` | 3 | – | – | sí | – |
| | `features/uptime/presentation/review-page/review-page.ts` | – | – | – | sí | casos semanales |
| | `features/uptime/presentation/import-batch-page/import-batch-page.ts` | – | – | – | sí | – |
| Incidencias | `features/incidents/presentation/tickets-page/tickets-page.ts` | 6 | – | – | – | Registro unificado |
| | `features/incidents/presentation/ticket-create-dialog/ticket-create-dialog.ts` | 9 | sí | – | sí | elección explícita y campos sin ticket |
| | `features/incidents/presentation/dashboard-page/dashboard-page.ts` | 4 | – | – | – | bloque sin ticket |
| | `features/incidents/presentation/control-page/control-page.ts` | 2 | – | – | – | – |
| | `features/incidents/presentation/element-picker/element-picker.ts` | 1 | – | – | sí | – |
| | `features/incidents/presentation/site-element-fields/site-element-fields.ts` | 5 | – | – | sí | – |
| | `features/incidents/presentation/asset-search/asset-search.ts` | 1 | – | – | sí | – |
| | `features/incidents/presentation/close-dialog/close-dialog.ts` | 11 | sí | – | – | – |
| | `features/incidents/presentation/communication-dialog/communication-dialog.ts` | 5 | sí | – | – | – |
| | `features/incidents/presentation/event-dialog/event-dialog.ts` | 5 | sí | – | – | – |
| | `features/incidents/presentation/handover-dialog/handover-dialog.ts` | 5 | sí | – | – | – |
| | `features/incidents/presentation/milestone-dialog/milestone-dialog.ts` | 4 | sí | – | sí | – |
| | `features/incidents/presentation/reopen-dialog/reopen-dialog.ts` | 3 | sí | – | – | – |
| | `features/incidents/presentation/visit-dialog/visit-dialog.ts` | 7 | sí | – | – | – |
| | `features/incidents/presentation/correction-dialog/correction-dialog.ts` | 4 | – | – | – | reutilizado para sin ticket |
| | `features/incidents/presentation/annul-dialog/annul-dialog.ts` | 1 | – | – | – | reutilizado para sin ticket |
| | `features/incidents/presentation/priority-dialog/priority-dialog.ts` | 2 | – | – | – | – |
| | `features/incidents/presentation/reclassify-dialog/reclassify-dialog.ts` | 2 | – | – | – | – |
| | `features/incidents/presentation/evidence-panel/evidence-panel.ts` | 1 | – | – | – | – |
| | `features/incidents/presentation/message-dialog/message-dialog.ts` | 1 | – | – | sí | – |
| | `features/incidents/presentation/numbering-page/numbering-page.ts` | 3 | – | – | – | – |
| Informes | `features/reports/presentation/issued-reports-page/issued-reports-page.html` | 1 | – | – | – | – |
| | `features/reports/presentation/managerial-report-dialog/managerial-report-dialog.html` | 7 | sí | – | – | – |
| Compartido | `shared/ui/period/period-filter/period-filter.ts` | 1 | – | sí | sí | referencia de chips |
| | `shared/imports/import-dialog/import-dialog.html` | 3 | – | – | sí | – |
| | `shared/imports/import-classification-filter.ts` | – | – | – | sí | – |

Nuevas pantallas que entran al inventario: `shared/ui/week-select`, detalle de incidencia sin ticket, diálogo «Abrir ticket» y «Casos semanales».

El número de campos es aproximado (cuenta de aperturas y cierres de `mat-form-field` dividida entre dos); la etapa de tareas lo confirma pantalla por pantalla.

## 10. Patrones reutilizables del sistema de diseño

| Patrón | Dónde vive | Se usa para |
|--------|------------|-------------|
| Campo outline de 56 px, `floatLabel="always"`, `subscriptSizing="dynamic"` | `styles/_base.scss`, `DESIGN.md` | todos los campos |
| Rejilla de filtros `--sarc-filter-columns` | `shared/ui/_list-page.scss` | Registro y barras de filtros |
| Chips de período | `shared/ui/period/period-filter` | modelo de los chips de Uptime e Intermitencias |
| Insignias de estado con texto | `shared/ui/_badges.scss` | estados del Registro y de la revisión |
| Diálogos y anchos | `shared/ui/_dialog-form.scss`, `dialog-sizes.ts` | diálogos nuevos |
| Errores de servidor | `.form-alert role="alert"` | captura y diálogos |
| Pestañas | `shared/ui/_section-tabs.scss` | «Registro», «Casos semanales» |
| Diseño móvil | `injectIsHandset()` | selector de semanas y filtros a 360/390 px |
| Cambios sin guardar | `unsaved-changes.ts` | diálogos nuevos |

## 11. Matriz de verificación

Por pantalla del inventario, en 1440, 1024, 768, 390 y 360 px, tema claro y oscuro:

| Criterio | Cómo se comprueba | Requisito |
|----------|-------------------|-----------|
| Altura y alineación | Todos los controles de una fila con la misma altura de contorno (56 px) y la misma línea base; medición con `getBoundingClientRect` en el navegador del sandbox | FR-161 |
| Etiqueta | Cada control con etiqueta visible y nombre accesible igual (`read_page`) | FR-162 |
| Ayuda | Texto de ayuda en `mat-hint`, no en el marcador de posición | FR-162 |
| Error | Envío vacío o inválido: `mat-error` en español junto al campo, `aria-describedby`, `aria-invalid`, lo digitado se conserva | FR-164 |
| Foco | Recorrido con `Tab` en orden visual; anillo de foco visible (3 px, contraste ≥ 3:1) en ambos temas | FR-163, FR-166 |
| Teclado | Abrir, recorrer, elegir y cerrar selectores, chips, radios y calendarios; foco vuelve al control | FR-163 |
| Responsivo | Sin desplazamiento horizontal de la página (`scrollWidth ≤ clientWidth`), sin textos cortados ni superposiciones, objetivos ≥ 24 × 24 px | FR-165 |
| Contraste | Texto ≥ 4,5:1, bordes y foco ≥ 3:1 (auditoría `impeccable` y `design:accessibility-review`) | FR-166 |
| Zoom | 200 % en 1440 px sin pérdida de contenido | FR-165 |
| Reglas | Pruebas de cada módulo sin cambios en valores esperados | FR-167, SC-114 |

Evidencia: una captura por pantalla, ancho y tema guardada en `specs/012-incidencias-uptime-controles/evidencias/controles/` y una tabla de resultado en `evidencias/controles/README.md`.
