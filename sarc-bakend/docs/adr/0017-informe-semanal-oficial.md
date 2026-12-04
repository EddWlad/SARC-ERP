# ADR 0017: Informe semanal oficial de Uptime

- Estado: aceptada (Feature 012, 2026-12-01)
- Contexto: `specs/012-incidencias-uptime-controles/` (spec FR-120 a FR-146, research R8 a R15, data-model §2)

## Decisión

1. **«Oficial» se deriva, no se reescribe.** La política pura `WeeklyOfficialPolicy` (sin Spring) clasifica cada par
   conector-semana en `OFFICIAL`, `IN_REVIEW` (`DUPLICATE`, `NO_REFERENCE_WEEK`, `INCOHERENT_WEEK`) o
   `NO_MEASUREMENT`. Ninguna tarea escribe en `upt_measurement`, `upt_measurement_revision`,
   `upt_measurement_exclusion` ni `upt_import_row` existentes; los informes archivados no se regeneran. Por eso la
   reversión es volver a la versión anterior o revocar la ejecución, sin datos que deshacer.
2. **Libro auditado** `upt_weekly_recognition_entry` (una fila por lectura y versión en cada ejecución) y ejecuciones
   `upt_weekly_recognition_run`, una sola no revocada por `policy_version` (`012-WEEKLY-1`).
3. **Simulación y ejecución repetible.** `GET …/recognition/preview` no escribe; la aplicación usa `Idempotency-Key`,
   lotes de 500 mediciones en transacciones propias y `retry` idempotente por la restricción única del libro. El
   procedimiento se ensaya primero sobre una copia aislada.
4. **Huella y uso concurrente.** La huella cubre todas las mediciones; si cambian durante la ejecución, queda `FAILED`
   con `CHECKSUM_CHANGED` y no admite `retry`: se revoca y se vuelve a aplicar, fuera del horario de captura. No se
   bloquean las escrituras de los analistas.
5. **Habilitación y reversión.** La presentación oficial se activa cuando existe una ejecución `COMPLETED`;
   `revoke` devuelve el tablero a la presentación de 006 sin tocar mediciones. Todo el reconocimiento es solo para
   el Administrador.
6. **Revisión de casos** con `upt_weekly_review_decision` e instantánea de candidatas por la revisión validada vigente
   (`validatedRevisionId`): una corrección pendiente no invalida la decisión; una validada, sí. El lote de duplicados
   exige porcentajes iguales a dos decimales y una vía que deje exactamente una candidata.
7. **Cifra.** Valor por conector y semana: porcentaje informado si existe; si no, los cuatro estados con
   `UptimeFormula`. Varias semanas: media de todos los pares incluidos, redondeada al final (100, 90 y 50 dan
   80,00). Método explícito en cada cifra: `ENERLINK_WEEKLY_REPORT` o `EXACT_CALENDAR_WEEK`; nunca se combinan.
8. **0 %** es una medición válida y se distingue de «Sin medición» (reglas nuevas en `MeasurementRules`).

## Consecuencias

- Las lecturas nuevas validadas quedan oficiales sin pasos extra; una corrección, exclusión o duplicado las saca de lo
  oficial sola.
- Descartado: cambiar `period_type` o `period_precision` (viola FR-122 y confunde los dos métodos), una columna
  `official` mantenida por servicios (seis caminos cambian una medición) y usar `upt_measurement_temporal_change` para
  el libro (semántica temporal distinta).
