# Comparación aislada de actualización

**Estado: acreditada en aislado con datos sintéticos (2026-12-01); se repite en la publicación con la cohorte real.** Ver la sección «Paridad de lectura por tablero e informe».

- Comando: `cd sarc-bakend && .\mvnw.cmd -B test '-Dtest=EnerlinkMigrationTest,EnerlinkImportContractTest'`.
- Entorno: PostgreSQL 18 desechable mediante Testcontainers; Flyway actualizó desde V022 a V023.
- Cohorte V022: seis sesiones Enerlink de instancia vacía: dos oficiales con 20 y 30 kWh en equipos distintos, una oficial sin dato de energía, una sesión de prueba, una baja lógica y una pendiente de vínculo. Día declarado de las lecturas vinculadas: 2026-10-21. No se usaron datos de producción.
- Comparación SQL de solo lectura: las instantáneas completas de sesiones, lote, fila histórica, revisión de sesión y decisión energética fueron idénticas antes y después, exceptuando la nueva columna nullable de la fila. La agrupación oficial por equipo (`state = 'VALIDATED'` y sin baja) fue idéntica. Equipo A: 2 sesiones, 20 kWh; equipo B: 1 sesión, 30 kWh; global: 3 sesiones, 50 kWh. Diferencia: 0 sesiones y 0 kWh en cada equipo y el global.
- El mismo comando verificó mediante el endpoint de dashboard el ejemplo 8362 en 2026 y 2027, por archivo y pegado: A 1/20, B 1/30, global 2/50, sin cambio tras reimportar ambos archivos. En 2027 también comprobó 2 sesiones y 50 kWh en el Excel y la emisión del PDF aislados.

La prueba de migración aún no acredita la paridad completa de informes archivados ni el rendimiento de procesamiento con volumen representativo. No es evidencia de una publicación ni de una comparación de datos reales.

## Actualización con 33.324 sesiones sintéticas

La misma clase de prueba generó una cohorte adicional de 33.324 sesiones históricas de ámbito vacío y comparó cantidad, suma y huella de UUID antes y después de V023. El resultado fue idéntico: **33.324 sesiones y 497.865,000 kWh**. El índice parcial de candidatas quedó presente. Una ejecución aislada de la llamada Flyway V022→V023 tardó **288 ms**, en PostgreSQL 18 local sin carga; es una observación única, no una medición de rendimiento de importación ni un límite para producción. Falta la comparación de procesamiento y contención requerida por T045.

## Paridad de lectura por tablero e informe (2026-12-01)

- Prueba: `EnerlinkHistoricalParityTest` (5 pruebas, PostgreSQL 18 desechable con Testcontainers; `cd sarc-bakend && .\mvnw.cmd -B test '-Dtest=EnerlinkHistoricalParityTest'`).
- Cohorte: 2.000 sesiones Enerlink de instancia vacía, en tres equipos, del 20 de junio al 3 de diciembre de 2026 (dentro y fuera del período protegido), con todos los estados (validadas, de prueba, por aprobar, pendientes de vínculo), con y sin energía y con bajas lógicas.
- Oráculo independiente: consulta SQL de lo que ya contaba la versión publicada (`state = 'VALIDATED'`, sin baja y con equipo), con el límite superior de cada ventana excluido, como lo trata el tablero.
- Comparación: 4 ventanas (antes del período protegido, el período protegido completo, el borde del 1 y 2 de diciembre, y todo el rango) por 4 alcances (global y cada equipo) = **16 comparaciones con diferencia de cero sesiones y cero kWh**. La ventana del período protegido incluye más de 500 sesiones oficiales.
- Informe Excel (mismo filtro): «Sesiones», «Energía conocida (kWh)» y «Sesiones sin energía informada» coinciden con el oráculo (D10 y D11: la energía ausente no se cuenta como cero). Respuesta del informe con `Cache-Control: no-store, private`.
- Pendientes de vínculo y por aprobar: se informan aparte y aportan cero a las cifras oficiales; solo las ven administradores y analistas.
- Permisos: los cinco roles consultan tablero y sesiones; solo administradores y analistas ven importaciones y revisiones físicas o vinculan pendientes (los demás reciben 403).
- Privacidad: ni la creación, ni el detalle, ni el historial de un lote exponen la referencia privada al original.
- Límite de esta evidencia: es una comparación contra un oráculo con datos sintéticos, no contra el binario publicado sobre datos reales. El procedimiento de publicación repite la misma comparación de solo lectura con los mismos filtros y corte, antes y después de activar la versión.
