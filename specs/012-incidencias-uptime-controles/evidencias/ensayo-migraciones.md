# Ensayo T012: V024 a V027 sobre una copia restaurada de producción

El 5 de diciembre de 2026 se ensayó la versión candidata del commit `ab96c03` (rama `012-incidencias-uptime-controles`), con la autorización del responsable dada en el chat («Realiza los pendientes»). Se usó la copia nocturna cifrada más reciente: creada el 2026-12-05 a las 07:00:11 UTC, con la migración V023 y 56 tablas. La versión publicada para la vuelta atrás fue `origin/main` en `b27583a`.

## Entorno

- PostgreSQL 18.6 desechable en un contenedor propio, con el puerto publicado solo en `127.0.0.1`. La aplicación corrió en el equipo, en `127.0.0.1:18080`.
- La base pertenecía al rol `sarc_app`, sin superusuario, sin creación de bases y sin creación de roles.
- Sin variables `CLOUDINARY_*` ni `SARC_DB_*` y sin `.env`; el almacenamiento de archivos quedó deshabilitado. Docker Compose desactivado. El barrido programado de sesiones se desactivó para fijar las huellas.
- `age --decrypt` entregó la copia por streaming a `pg_restore --no-owner --no-privileges --role --exit-on-error --single-transaction`. No se imprimieron la clave, la copia ni datos de filas.
- **Solo en la copia desechable** se puso una clave de ensayo aleatoria a un administrador existente, antes de la huella inicial, para entrar a la API. Para «Asignar ticket» se fijó el ambiente de numeración `PRODUCTION`, el mismo de la copia.
- Al terminar se eliminaron el contenedor, su volumen y el directorio de trabajo; los puertos 55433 y 18080 quedaron libres.

Las huellas se tomaron en transacciones de solo lectura con aislamiento `REPEATABLE READ` y zona UTC. Para cada tabla, PostgreSQL calculó SHA-256 sobre el JSON de las columnas que existían en V023, fila por fila, y luego sobre las huellas ordenadas. `flyway_schema_history` se trató aparte.

## Migración

| Comprobación | Resultado |
|---|---|
| Restauración | Sin errores, en unos 3 s. Flyway en V023. Los 56 conteos coinciden con los metadatos de la copia |
| Aplicación | La candidata quedó lista (`/actuator/health/readiness` 200) en unos 22 s. Flyway aplicó **4 migraciones en 0,24 s**: V024 102 ms, V025 70 ms, V026 29 ms y V027 45 ms (valores de la última corrida; tres corridas entre 0,24 y 0,26 s). 0 errores en el registro |
| Conservación | **55 de 55 tablas previas** con el mismo conteo y la misma huella |
| Estructura | Sin tablas `inc_ticketless_*` ni `inc_ticket.source_ticketless_id`. `ticket_number` admite nulos. Los 8 tickets conservan su número y `number_assigned_at` queda nulo. `ck_inc_event_type` admite `TICKET_NUMBER_ASSIGNED`. Las 401 revisiones de Uptime quedan con `states_reported = true` |
| Tablas nuevas | `upt_weekly_recognition_entry`, `upt_weekly_recognition_run` y `upt_weekly_review_decision`, vacías |

## Uptime sobre la copia

| Paso | Resultado |
|---|---|
| Tablero oficial antes del reconocimiento | HTTP 200 con el «Informe semanal oficial» ya visible: 93,97 % con 363 de 405 pares conector-semana. Se confirma la corrección del 2026-12-05: no espera el reconocimiento |
| Vista previa | HTTP 200 en 167 ms. 373 lecturas evaluadas: 363 oficiales, 2 duplicados, 1 `WINDOW_MARGIN`, 3 excluidas y 4 con observaciones. Es **idéntica** a la del ensayo del 2026-12-01, incluida `measurementsChecksum`. Ver [`preview-2026-12-05.json`](reconocimiento/preview-2026-12-05.json) |
| Aplicar | HTTP 202 en unos 1,1 s, `COMPLETED` en el intento 1. `afterChecksum` es igual a `beforeChecksum`. El libro quedó con 363 `OFFICIAL`, 3 `IN_REVIEW` y 7 `NOT_ELIGIBLE`, sin filas duplicadas |
| Mediciones e informes | `upt_measurement*`, `upt_import_row`, `upt_import_batch`, `upt_connector_alias` y `report_issued` con conteos y huellas iguales tras aplicar |
| Revocar y volver a aplicar | Revocar dio `REVOKED` y el tablero oficial siguió visible. Al aplicar de nuevo con otra clave, terminó `COMPLETED` con **el mismo resumen**. Otra clave con una ejecución vigente recibió 409 |
| Al final | 55 tablas previas comparadas. Solo cambiaron `audit_event`, `spring_session` y `spring_session_attributes`, por el login y la auditoría del ensayo |

La interrupción a mitad de la aplicación y `retry` se ensayaron el 2026-12-01 sobre la misma copia lógica, con un retraso por fila solo en la copia ([ensayo del 2026-12-01](reconocimiento/ensayo-2026-12-01.md)). El código del reconocimiento no cambió desde entonces, salvo que ya no gobierna la vista oficial.

## Rendimiento en este equipo

Con 3 llamadas de calentamiento y 20 medidas por consulta:

| Consulta | Mediana | p95 | Meta |
|---|---|---|---|
| Tablero de Uptime, apertura | 114 ms | 158 ms | < 1,5 s |
| Tablero, semanas oficiales (rango completo) | 99 ms | 119 ms | < 1,5 s |
| Registro de incidencias, primera página | 76 ms | 88 ms | < 1,5 s |
| Resumen de gestión de noviembre | 89 ms | 101 ms | < 1,5 s |

Con el volumen real (373 lecturas), el tablero queda muy lejos de la meta. La observación de `rendimiento.md` sobre 52 semanas y 20.000 lecturas sintéticas sigue valiendo como margen para el crecimiento.

## Vuelta atrás a la versión publicada

| Situación | Versión publicada (`b27583a`) sobre la base en V027 |
|---|---|
| Sin usar todavía lo nuevo | Arranca (Flyway ignora las migraciones futuras y la base sigue en V027). Login, listado de tickets, resumen de gestión y tablero de Uptime responden 200, sin errores |
| Con una incidencia sin ticket registrada | Listado y detalle de tickets dan **HTTP 500**: la versión anterior no admite un número nulo |
| Después de «Asignar ticket» a esa incidencia | El listado vuelve a 200. El detalle de **ese** caso sigue en **HTTP 500**: su cronología tiene el evento `TICKET_NUMBER_ASSIGNED`, que la versión anterior no conoce |

Conclusión: volver a la versión anterior es seguro **solo mientras no se haya registrado ninguna incidencia sin ticket**. Después, la salida es corregir hacia adelante. El procedimiento de vuelta atrás de [`puesta-en-marcha.md`](puesta-en-marcha.md) quedó ajustado con este resultado.
