# Evidencia US4: reconocer como oficiales los informes semanales ya registrados

**Fecha**: 2026-12-01 · **Tareas**: T068 a T081 · **Quickstart**: §B2 a §B4

## Qué se entregó

- **Backend** (`modules/uptime`): política semanal con casos de revisión (`WeeklyOfficialPolicy.reviewCases`), `WeeklyReviewService` (decisión individual y en lote por vía, con la justificación en cada decisión y `decisionBatchId`), `WeeklyRecognitionService` (simulación, aplicación idempotente por `Idempotency-Key`, `retry`, `revoke`, ejecución vigente), libro por lectura (`upt_weekly_recognition_entry`), recuperación al arrancar (`RUNNING` pasa a `INTERRUPTED`) y los endpoints de `/weekly-cases` y `/weekly-official/recognition` (solo Administrador para el reconocimiento).
- **Frontend** (`features/uptime`): sección «Casos semanales» (chips por motivo con conteo, «Mismo porcentaje», lote por vía, «Elegir esta», «Aceptar como oficial», «Mantener provisional», «Asignar semana») y panel «Reconocimiento del histórico» (solo Administrador) en Revisión.
- **Decisión del responsable (2026-12-01)**: la captura que termina 60 s antes del fin de la semana la decide el analista. FR-120.6 no cambia; una decisión `CHOOSE` sobre un caso fuera de margen la acepta como oficial sin cambiar la lectura.

## Verificación

| Comprobación | Resultado |
|--------------|-----------|
| Suite completa del backend | 1.532 pruebas, 0 fallos (Testcontainers, PostgreSQL 18) |
| Pruebas dirigidas tras los últimos cambios (reconocimiento, interrupción, revisión, seguridad Uptime, contrato OpenAPI, ArchUnit) | verdes |
| Suite completa del frontend | 941 pruebas, 0 fallos; lint limpio; bundle inicial 348,72 kB |
| Ensayo sobre copia restaurada (B2, T080) | [`reconocimiento/ensayo-2026-12-01.md`](reconocimiento/ensayo-2026-12-01.md): migraciones sin tocar datos, interrupción y `retry` sin duplicar filas, huellas iguales antes y después, revertir y reaplicar con las mismas cifras, caso `CHECKSUM_CHANGED` |
| Margen de 7 días (B3) | [`reconocimiento/margen.md`](reconocimiento/margen.md): 0 de 259 capturas fuera por el lado posterior; 1 captura 60 s antes del fin, decidida por el analista |
| Revisión de duplicados (B4) | `WeeklyReviewApiTest` (10): lote con una sola justificación y el mismo `decisionBatchId` en cada par; la vía que deja dos candidatas sigue en revisión; comparación a dos decimales; decisión que se invalida si cambia la candidata; aceptar una lectura fuera de margen |
| Ningún caso pendiente entra en la cifra oficial | `WeeklyOfficialSummaryApiTest` y `WeeklyReviewApiTest` (resumen con `inReview` y pares) |
| Permisos | `UptimeSecurityTest` (39): casos y decisiones solo para editores; reconocimiento solo Administrador; 401 y CSRF |

## Revisión de código (`code-review`, nivel medio, acotada a US4)

Siete hallazgos: tres importantes corregidos (aceptar una lectura fuera de margen no la hacía oficial; aplicar en paralelo daba 500 en vez de 409; la lista de casos se truncaba a 100 sin aviso), uno de interfaz corregido (tabla ilegible a 360 px) y tres que se dejan documentados:

- dos decisiones simultáneas sobre el mismo caso se sobrescriben (gana la última);
- asignar semana y elegir comparten la única ranura por conector y semana;
- el sondeo del avance no se pausa con la pestaña oculta (inocuo: la aplicación es síncrona).

## Revisión de migraciones (`migration`, V023 y V024)

- **Aditivas**: V024 solo agrega `states_reported` (`NOT NULL DEFAULT TRUE`, sin reescribir la tabla) con su restricción y cuatro tablas nuevas; no modifica valores de `upt_measurement*`, `upt_import_row` ni `report_issued` (ensayo: huellas md5 iguales).
- **Compatibles hacia atrás**: la versión anterior de la aplicación ignora las columnas y tablas nuevas y puede insertar (el valor por defecto cubre la columna nueva).
- **Reversión funcional**: sin migración «down»; el camino es `revoke` (la vista vuelve a la presentación de 006 sin tocar lecturas) o restaurar la copia previa. Las tablas nuevas pueden quedar vacías sin efecto.
- **Procedimiento repetible**: simulación → aplicar con clave → `retry` o `revoke`; ensayado completo en una copia de producción (T080).
- **Pendiente de coordinación**: la Feature 014 (rama `codex/014-consumo-instancias-enerlink`) ya trae `V023__consumo_enerlink_instancias.sql`. Quien publique segundo debe renumerar sus migraciones (las de 012 no están publicadas, así que se pueden renombrar) y repetir el ensayo de migración.

## Crítica de diseño (`impeccable`, solo código)

Detector sin hallazgos. Correcciones: filas apiladas bajo 600 px, sección compacta sin casos ni filtro, estilos de alerta reutilizados de `shared/ui`, tablas con `caption` sin `aria-label` duplicado. Sin servidor ni navegador (acordado): falta la verificación visual a 360/768/1440 px en tema claro y oscuro, que queda para la pasada de US8 (T103 en adelante).

## Desviaciones registradas

La aplicación del reconocimiento es síncrona (responde 202 al terminar) y el avance se muestra como «procesadas N de M lecturas»; las reglas de negocio responden 422; la decisión `ASSIGN_WEEK` se guarda como decisión (no por `temporal-classification`); los candidatos no traen `validatedAt/By` ni lote de importación.
