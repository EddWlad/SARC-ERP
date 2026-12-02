# Ensayo de restauración posterior a la publicación

El 2 de diciembre de 2026 se restauró una copia cifrada de la versión `2026.12.02-58-da3d402`. La copia se generó después de aplicar V023. La tarea oficial la descargó y verificó en el computador autorizado. [Publicación #9](https://github.com/EddWlad/SARC-ERP/actions/runs/46896131318).

| Comprobación | Resultado |
| --- | --- |
| Aislamiento | PostgreSQL 18 desechable sin red ni puertos publicados. |
| Restauración | El flujo de `age` llegó directamente a `pg_restore`, en una sola transacción y con un rol sin privilegios de superusuario. |
| Historial de migraciones | Flyway registraba V023 aplicada una sola vez y con éxito. |
| Conteos | El conjunto de 56 tablas y sus conteos coincidieron con los metadatos de la copia. |
| Historiales | Se comprobaron la auditoría, los historiales de Consumo, Inventario, Uptime e Intermitencias y las estructuras de la Feature 014. |
| Consulta | Se ejecutó la agregación de Consumo con el rol de ensayo en una transacción de solo lectura. |
| Limpieza | Se eliminaron el contenedor y su volumen. |

**Resultado: 7 de 7 comprobaciones requeridas aprobadas.** El punto de recuperación fue `2026-12-02T14:00:22Z` y el ensayo duró 9,1 segundos. El contraste opcional de referencias quedó pendiente por falta de índice local de exportación. [Issue #26 cerrado con la etiqueta aprobado](https://github.com/EddWlad/SARC-ERP/issues/26).
