# Rendimiento aislado: versión base frente a candidata

**Estado: medición acreditada con límites (2026-12-02).** Sintética, en PostgreSQL 18 desechable, sin datos de producción. No hay umbral numérico en la especificación (SC-001 a SC-005): esta medición documenta el costo y confirma que no cambia ninguna cifra.

## Procedimiento

- Mismo archivo de prueba en ambas versiones: `EnerlinkPerformanceBenchmarkTest` (optativa, `-Dsarc.qa.benchmark014=true`). Detecta la candidata por la existencia de `asset_enerlink_portal_identity`.
- **Base**: commit `b1400a2` (código de la versión publicada `2026.11.29-53-8deb205`), en un worktree aparte. **Candidata**: rama `codex/014-consumo-instancias-enerlink`.
- Mismo equipo, mismo Docker y recursos; una versión después de la otra (sin ejecutarlas a la vez) y sin otras cargas pesadas durante la corrida.
- Cohorte equivalente: 33.324 sesiones históricas de Enerlink (497.865 kWh), un equipo, instancia vacía, con la identidad externa heredada verificada.
- Repeticiones: **2 por prueba** (`@RepeatedTest(2)`). Es poco: el primer paso de cada prueba incluye el calentamiento de la JVM y del contenedor, así que se dan los dos valores.

## Procesamiento de un lote de 1.000 filas nuevas

| Medida | Base (rep. 1 / rep. 2) | Candidata (rep. 1 / rep. 2) |
| --- | --- | --- |
| Vista previa lista (ms) | 837 / 548 | 822 / 293 |
| Petición de confirmación (ms) | 65 / 46 | 196 / 72 |
| Confirmación completa, aplicada (ms) | 2.389 / 1.068 | 1.460 / 1.087 |
| Sesiones y kWh finales | 34.324 y 498.865 | 34.324 y 498.865 |

Lectura: sin diferencia apreciable en el procesamiento. La petición de confirmación de la candidata cuesta entre 26 y 130 ms más porque vuelve a evaluar el original íntegro para la protección del período (US2). La confirmación completa y la vista previa quedan dentro del ruido entre repeticiones.

## Dos confirmaciones simultáneas de portales distintos (100 filas cada una, mismos instantes)

| Medida | Base (rep. 1 / rep. 2) | Candidata (rep. 1 / rep. 2) |
| --- | --- | --- |
| Peticiones (ms) | 72 y 81 / 53 y 56 | 137 y 135 / 70 y 71 |
| Total hasta terminar ambas (ms) | 816 / 512 | 3.174 / 2.533 |
| Esperas de bloqueo consultivo (máx. simultáneas) | 0 / 0 | 1 / 1 |
| Sesiones nuevas | 200 | 100 (más 100 revisiones físicas pendientes) |
| kWh global | 498.065 | 497.965 |

Lectura: es **el caso más caro**, con unas 4 a 5 veces el tiempo de la base (2,5 a 3,2 s frente a 0,5 a 0,8 s por 2 × 100 filas). No es una comparación del mismo trabajo: la base crea las 200 sesiones (cuenta dos veces la misma carga física, que es justo lo que corrige la Feature 014), y la candidata crea 100 y abre 100 revisiones con sus candidatas, bajo bloqueos ordenados por clave. La espera máxima fue de un bloqueo y no hubo interbloqueos ni fallos. Las confirmaciones corren en segundo plano, así que el analista no espera ese tiempo en pantalla.

## Reconciliación

Ambas versiones terminaron con las 33.324 sesiones históricas intactas más las nuevas esperadas y con las sumas de kWh de las tablas de arriba (base 498.065 y candidata 497.965 en el caso simultáneo; la diferencia de 100 kWh son las 100 cargas retenidas para revisión, que aportan cero a las cifras oficiales).

## Migración

`EnerlinkMigrationTest` midió una sola aplicación de V023 sobre las 33.324 sesiones: 288 ms, sin carga concurrente, con conteo, suma y huella de UUID idénticos antes y después (ver [paridad aislada](paridad-aislada.md)).

## Límites de esta medición

- Solo se midieron vista previa, petición de confirmación, confirmación completa, total concurrente y esperas de bloqueo máximas. **No se midieron por separado** la relectura del original, la consulta de candidatas ni el tiempo por tramo; la consulta de candidatas usa el índice parcial `ix_energy_session_physical_candidate`, presente tras V023.
- Dos repeticiones y una máquina de desarrollo: sirven para ver el orden de magnitud, no para fijar un umbral.
- Datos sintéticos de un solo equipo. La contención real depende de cuántos lotes lleguen a la vez; el procedimiento de publicación prevé procesar los primeros lotes reales en serie.
