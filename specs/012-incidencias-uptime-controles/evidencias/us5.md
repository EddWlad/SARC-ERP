# Evidencia US5: 0 %, semanas sin medición y estados no informados

**Fecha**: 2026-12-04 · **Tareas**: T082 a T089 · **Quickstart**: §C

## Qué se entregó

- **Backend** (`modules/uptime`):
  - Dos observaciones nuevas, ambas no validables.
    - `ZERO_PERCENT_WITH_UPTIME_STATES`: con 0 % informado, Disponible u Ocupado deberían ser 0.
    - `FULL_OFFLINE_WITH_PERCENT`: si toda la semana está fuera de línea, el porcentaje debería ser 0 %.
    - Solo se disparan cuando el porcentaje informado difiere del calculado en más de 0,01. Las diferencias de redondeo no las activan.
  - `states_reported` en la revisión (por defecto `true`) y en la fila de importación.
    - Una fila del Excel semanal con porcentaje y sin estados se importa con `states_reported = false`.
    - `POST /measurements` acepta `statesReported = false` solo en un informe semanal sin horario real; en otro caso devuelve 400 `UPTIME_STATES_NOT_REPORTED_INVALID`.
    - Una corrección sin el campo conserva el valor de la revisión vigente.
  - Respuestas: `observations[]` mantiene los códigos sin cambios. Se agregan `statesReported` y `observationDetails[]`, que llevan `field`, `entered`, `expected` y `message` en es-EC y horas. Ejemplo: «Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h».
- **Frontend** (`features/uptime`):
  - En Captura (informe semanal):
    - Casilla «Enerlink solo informó el porcentaje»: oculta los estados, los muestra «No informado» y exige el porcentaje.
    - Acción «Semana completa fuera de línea»: rellena 0, 0, 0, 10.080 y 0 %. Los valores quedan editables y la lectura se guarda como ingreso manual.
  - Si lo guardado queda observado sin poder validarse:
    - El formulario no se reinicia y conserva lo digitado.
    - Cada campo muestra su `mat-error`.
    - El resumen aparece en `.form-alert role="alert"` y el foco va al primer campo señalado.
    - Lo siguiente se guarda como corrección de la misma medición.
    - El error deja de bloquear en cuanto cambia cualquier tiempo o el porcentaje.
  - En Corrección (Revisión): una lectura sin estados muestra «No informado» y corrige sin enviar minutos. Lo que impide validar se señala bajo cada campo.
  - Rótulos de las dos observaciones nuevas en `OBSERVATION_LABELS`.

## Verificación

| Comprobación | Resultado |
|--------------|-----------|
| `MeasurementRulesTest`, `ObservationDetailsTest` | 0 % con 10.080 min fuera de línea es validable; semanas consecutivas al 0 %; semana parcial; solo porcentaje sin `DURATION_INVALID`; las dos observaciones con campo, esperado y mensaje; el redondeo no las dispara |
| `ZeroPercentTraceTest` (6) | Semanas 98, 0, 0, sin medición y 95 recorren resumen, PDF y Excel: 0,00 % como número 0 y «Sin medición» como texto. También cubre el 0 % solo porcentaje con estados «No informado», los 400 y los detalles por campo |
| `UptimeImportApiTest` | Una fila semanal con solo el porcentaje se importa con `statesReported = false` |
| `UptimeLabelsParityTest` | Rótulos iguales en backend y frontend |
| Suite de Uptime del backend | 428 o más pruebas, 0 fallos |
| Frontend | 958 pruebas, 0 fallos (`measurement-form.spec`, `correction-form.spec` nuevo y `observation-fields.spec`); lint limpio; build sin errores (los avisos de presupuesto de estilos ya existían, en archivos que no se tocaron) |
| Contrato | `openapi.json` y tipos regenerados; [`contracts/uptime-weekly-official-api.md`](../contracts/uptime-weekly-official-api.md) actualizado |

## Revisión de código (propia, acotada a US5)

- **Corregido**: el error por campo bloqueaba el guardado aunque se corrigiera otro campo. Ejemplo: con 0 % y Disponible 720, cambiar el porcentaje a 98 no habilitaba guardar. Ahora el error solo vale mientras la lectura siga igual a la observada (`readingKey`); hay una prueba de regresión.
- **Riesgo documentado**: algunas lecturas reales de Enerlink traen 0 % con tiempo disponible. Al importarlas o registrarlas ahora quedan observadas y no validables. Es lo que pide FR-143, pero conviene avisar a los analistas al publicar.

## Crítica de diseño (`impeccable`, solo código)

- `.weekly-options` usa `flex-wrap`, así que a 360 px la casilla y la acción pasan a dos líneas. Las etiquetas se ven completas.
- Los colores salen solo de `--mat-sys-*`: el texto «No informado» usa `on-surface-variant` y el resumen reutiliza `.form-alert`, igual que en claro y oscuro.
- Pendiente: falta una captura visual con la aplicación en marcha. Se hará en la verificación responsiva de Polish (T116 y siguientes).
