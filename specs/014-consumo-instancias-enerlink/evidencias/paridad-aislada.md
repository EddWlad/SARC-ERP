# Comparación aislada de actualización

**Estado: parcial.** Ensayo sintético de la migración; falta repetir la comparación de los endpoints de dashboard e informes con los filtros, permisos y corte definidos en el quickstart.

- Comando: `cd sarc-bakend && .\mvnw.cmd -B test '-Dtest=EnerlinkMigrationTest,EnerlinkImportContractTest'`.
- Entorno: PostgreSQL 18 desechable mediante Testcontainers; Flyway actualizó desde V022 a V023.
- Cohorte V022: seis sesiones Enerlink de instancia vacía: dos oficiales con 20 y 30 kWh en equipos distintos, una oficial sin dato de energía, una sesión de prueba, una baja lógica y una pendiente de vínculo. Día declarado de las lecturas vinculadas: 2026-10-21. No se usaron datos de producción.
- Comparación SQL de solo lectura: las instantáneas completas de sesiones, lote, fila histórica, revisión de sesión y decisión energética fueron idénticas antes y después, exceptuando la nueva columna nullable de la fila. La agrupación oficial por equipo (`state = 'VALIDATED'` y sin baja) fue idéntica. Equipo A: 2 sesiones, 20 kWh; equipo B: 1 sesión, 30 kWh; global: 3 sesiones, 50 kWh. Diferencia: 0 sesiones y 0 kWh en cada equipo y el global.
- El mismo comando verificó mediante el endpoint de dashboard el ejemplo 8362 en 2026 y 2027, por archivo y pegado: A 1/20, B 1/30, global 2/50, sin cambio tras reimportar ambos archivos. En 2027 también comprobó 2 sesiones y 50 kWh en el Excel y la emisión del PDF aislados.

La prueba de migración aún no acredita la paridad completa de informes archivados ni el rendimiento de procesamiento con volumen representativo. No es evidencia de una publicación ni de una comparación de datos reales.

## Actualización con 33.324 sesiones sintéticas

La misma clase de prueba generó una cohorte adicional de 33.324 sesiones históricas de ámbito vacío y comparó cantidad, suma y huella de UUID antes y después de V023. El resultado fue idéntico: **33.324 sesiones y 497.865,000 kWh**. El índice parcial de candidatas quedó presente. Una ejecución aislada de la llamada Flyway V022→V023 tardó **288 ms**, en PostgreSQL 18 local sin carga; es una observación única, no una medición de rendimiento de importación ni un límite para producción. Falta la comparación de procesamiento y contención requerida por T045.
