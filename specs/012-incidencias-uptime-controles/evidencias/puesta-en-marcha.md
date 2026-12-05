# Puesta en marcha de la Feature 012 (T119, preparada; ensayo T012 hecho)

Este procedimiento está preparado y no se ha ejecutado. Publicar y operar en producción requiere la autorización explícita del responsable. Cada paso marcado con «Autorización» espera su visto bueno.

## 0. Estado de partida

- Rama `012-incidencias-uptime-controles`, solo local, sin publicar en `origin`. Ya integra `origin/main`, con la V023 de Enerlink.
- Migraciones nuevas: `V024__incidencias_sin_ticket.sql`, `V025__uptime_informe_semanal_oficial.sql`, `V026__incidencias_sin_ticket_con_hitos.sql` y `V027__retirar_tablas_sin_ticket_v024.sql`. No escriben en `upt_measurement*` ni en filas existentes de `inc_ticket*` (V026 solo quita el `NOT NULL` del número y agrega una columna nula). V027 retira las tablas `inc_ticketless_*` y la columna `inc_ticket.source_ticketless_id` que creó V024: en producción nacen y se retiran en el mismo despliegue, sin datos.
- Puertas locales en verde (T117) y rendimiento dentro de las metas (T113, ver `rendimiento.md`). El tablero con 52 semanas oficiales va justo.
- Ensayo sobre una copia restaurada de producción (T012) hecho el 2026-12-05: ver [`ensayo-migraciones.md`](ensayo-migraciones.md). El paso 1 queda cumplido.
- Sesión cronometrada (T120) hecha el 2026-12-05: ver [`sesion-cronometrada.md`](sesion-cronometrada.md). SC-101 y SC-108 cumplen; el cronómetro con un analista queda para el primer uso real. Solo falta la autorización del responsable para publicar.

## 1. Ensayo previo sobre copia (B2 del quickstart) — Autorización

1. Restaurar la copia cifrada más reciente en un PostgreSQL 18 desechable, sin red, sin puertos publicados y con un rol sin superusuario. Se sigue el mismo procedimiento del ensayo de V021, y la clave y la copia se usan desde su ubicación local, sin imprimirlas.
2. Arrancar la versión candidata contra esa base. Flyway aplica V024 a V027.
3. Antes de aplicar, guardar:
   - los conteos por tabla;
   - `measurementsChecksum` de `GET /api/v1/uptime/weekly-official/recognition/preview`;
   - las huellas de los informes archivados de Uptime.
4. Guardar la vista previa completa (`byWeek`, `byReason`, `marginHistogram` y `marginSensitivity`) en `evidencias/reconocimiento/preview-<fecha>.json`.
5. Aplicar con una `Idempotency-Key`. Interrumpir la aplicación a mitad y reintentar con `retry`.
6. Comprobar:
   - la ejecución termina en `COMPLETED`;
   - `afterChecksum` es igual a `beforeChecksum`;
   - los conteos de `upt_measurement*` y las huellas de los informes archivados no cambian;
   - el libro no tiene filas duplicadas.
7. Revocar: el tablero vuelve a la presentación de 006. Volver a aplicar con una clave nueva: las cifras salen iguales.
8. Medir aquí, sobre el hardware real, el tablero con el rango de semanas oficiales completo (meta: p95 < 1,5 s; ver `rendimiento.md`, observación 1).
9. Destruir el entorno y registrar la evidencia, sin datos personales.

## 2. Revisión humana — Responsable

- Revisar el resumen del reconocimiento por semana y motivo (FR-126) y el efecto del margen de 7 días (B3, `reconocimiento/margen.md`).
- Confirmar el resultado de la sesión cronometrada (T120, [`sesion-cronometrada.md`](sesion-cronometrada.md)): SC-101 y SC-108, y decidir la observación 2 (aviso de semana en revisión en «Más reciente»).

## 3. Publicación — Autorización

1. Abrir un PR de la rama contra `main`. CI ejecuta `ci.yml`, incluida `check-migrations-immutable.sh`.
2. Generar la versión candidata (`version-candidata.yml`).
3. Publicar con `publicar.yml`, con la aprobación del entorno `production`.
4. Después de publicar: smoke de salud. Comprobar:
   - Flyway en V027 y sin tablas `inc_ticketless_*`;
   - el tablero de Uptime muestra el «Informe semanal oficial» con las lecturas semanales ya validadas, sin esperar el reconocimiento (corrección del 2026-12-05).

## 4. Reconocimiento del histórico en producción — Administrador, con autorización

1. **Aviso previo** a los analistas, con hora de inicio y duración estimada (unos 30 s con 20.000 lecturas, según `rendimiento.md`): mientras corre, nadie valida, corrige, excluye ni importa lecturas de Uptime.
2. Elegir un momento fuera del horario de captura.
3. Revisar la vista previa: `GET /api/v1/uptime/weekly-official/recognition/preview`.
4. Aplicar: `POST /api/v1/uptime/weekly-official/recognition` con una `Idempotency-Key` nueva. Esperar `COMPLETED`.
5. Si termina en otro estado:
   - **`FAILED` con `CHECKSUM_CHANGED`** (alguien cambió mediciones durante la ejecución): revocar (`POST …/{runId}/revoke`) y volver a aplicar con una clave nueva. `retry` no aplica en este caso y devuelve 409 `UPTIME_RECOGNITION_RETRY_NOT_ALLOWED`.
   - **`INTERRUPTED` o `FAILED` por `ERROR`:** usar `retry` con la misma ejecución.
6. Revisar el resumen y resolver los casos semanales («Uptime › Revisión › Casos semanales»):
   - los pares con el mismo porcentaje, en lote con una justificación;
   - los pares con porcentajes distintos, uno por uno.
7. Avisar a los analistas de que ya pueden seguir trabajando.

## 5. Cierre

- Cerrar el *issue* `ensayo-restauracion` del cambio con migración dentro de 7 días.
- Actualizar CC-PRD-012 a «publicada» con la versión y la fecha, y actualizar la memoria de estado de features.
- Cerrar los puertos 8080, 4200 y 5432 si quedaron abiertos tras las pruebas.

## Vuelta atrás

- **El reconocimiento sale mal:** revocar. Las cifras no cambian: el reconocimiento solo escribe el libro, no `upt_measurement*`.
- **La versión falla antes de que alguien registre una incidencia sin ticket:** volver a la versión anterior con el flujo vigente. El ensayo T012 lo comprobó: la versión publicada arranca sobre la base en V027 e ignora las tablas y columnas nuevas ([`ensayo-migraciones.md`](ensayo-migraciones.md)).
- **La versión falla después de registrar incidencias sin ticket:** **no volver atrás**, corregir hacia adelante. Con un número nulo, el listado y el detalle de tickets de la versión anterior dan HTTP 500. Asignar número devuelve el listado a 200, pero el detalle de esos casos sigue en 500 por el evento `TICKET_NUMBER_ASSIGNED`. Para saber si ya ocurrió: `SELECT count(*) FROM inc_ticket WHERE ticket_number IS NULL OR number_assigned_at IS NOT NULL;` debe dar 0 para volver atrás.
- No se editan ni se borran migraciones aplicadas.
