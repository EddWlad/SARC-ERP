# Ensayo A5 de V023 sobre una copia restaurada

El 2 de diciembre de 2026 se ensayó el commit `84a531b` del [PR #25](https://github.com/EddWlad/SARC-ERP/pull/25) con autorización explícita en el chat. Se usó la copia nocturna cifrada más reciente, cuyos metadatos indican el 2 de diciembre de 2026 a las 07:00:10 UTC y la migración V022.

| Comprobación | Resultado observado |
| --- | --- |
| Restauración | `age --decrypt --identity` entregó el volcado por streaming a `pg_restore --no-owner --no-privileges --role --exit-on-error --single-transaction`. Ambos procesos terminaron correctamente en 3.394 ms. |
| Aislamiento | PostgreSQL 18.6 desechable, puerto publicado solo en `127.0.0.1:55432`. El rol propietario de la base carecía de privilegios de superusuario, creación de bases y creación de roles. |
| Estado inicial | Flyway informó V022. Coincidieron los 48 conteos de la base restaurada con sus metadatos. |
| Aplicación de V023 | El JAR verificado de `84a531b` arrancó con perfil `dev`, Docker Compose desactivado, sin `.env` y con un entorno de proceso sin variables de producción ni de Cloudinary. Flyway registró **260 ms** para V023 y la candidata devolvió HTTP 200 en `/actuator/health/readiness` por loopback. |
| Conservación de históricos | **48 de 48 tablas** conservaron sus conteos y huellas SHA-256 de las columnas existentes. Se incluyeron los registros de Flyway anteriores a V023. `energy_import_row.declared_start_date` quedó nula en todas las filas históricas. |
| Estructuras nuevas | Las ocho tablas previstas se crearon vacías. Flyway registró una aplicación exitosa de V023. |
| Limpieza | Se eliminaron el contenedor, su volumen, los procesos del ensayo y los temporales. El inventario de los demás contenedores coincidió con el inicial. |

Las dos capturas usaron transacciones de solo lectura con aislamiento `REPEATABLE READ` y zona UTC. PostgreSQL calculó SHA-256 sobre la representación JSON de las columnas previas de cada fila y volvió a calcular SHA-256 sobre las huellas ordenadas de cada tabla. En `flyway_schema_history` se compararon las filas hasta el último rango de V022. Se desactivó el barrido programado de sesiones HTTP en el proceso de ensayo para fijar la cohorte entre capturas.

Se crearon `asset_enerlink_portal_identity`, `energy_import_protection`, `energy_import_protected_row`, `energy_import_succession`, `energy_physical_review`, `energy_physical_review_candidate`, `energy_physical_review_candidate_history` y `energy_physical_review_occurrence`.

El intento inicial se detuvo durante la preparación del contenedor por un problema al capturar la salida de PowerShell. Se eliminó ese contenedor antes de restaurar la copia en un entorno nuevo. El ensayo completo pasó con V023 tal como está en el PR. La comparación con filtros, permisos y corte de la publicación corresponde a C1. [Lista de publicación](lista-publicacion.md).
