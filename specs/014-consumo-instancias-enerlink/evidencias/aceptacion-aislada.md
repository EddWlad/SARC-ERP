# Evidencia parcial de aceptación aislada

**Candidata aún no acreditada.** Los resultados siguientes corresponden a datos sintéticos y PostgreSQL 18 desechable. No sustituyen la ejecución íntegra de los 18 escenarios y las comprobaciones pendientes de `tasks.md`.

| Comprobación | Comando o medio | Resultado observado |
| --- | --- | --- |
| Regresión de Consumo | `cd sarc-bakend && .\mvnw.cmd -B test '-Dtest=ConsumptionApiTest'` | 48 pruebas, 0 fallos. |
| Lotes y actualización de esquema | `cd sarc-bakend && .\mvnw.cmd -B test '-Dtest=EnerlinkMigrationTest,EnerlinkImportContractTest'` | 39 pruebas, 0 fallos. Incluye 8362 en 2026 y 2027, reimportaciones, tablero por equipo y global, informes aislados, períodos, parcial, decisiones y confirmaciones concurrentes. Véase [paridad aislada](paridad-aislada.md). |
| Pausa de escritura | `cd sarc-bakend && .\mvnw.cmd -B test '-Dtest=EnerlinkWritePauseTest,EnerlinkImportContractTest'` | 23 pruebas, 0 fallos. Incluye reversión del tramo interrumpido y reintento posterior. |
| Recuperación de preparación | `cd sarc-bakend && .\mvnw.cmd -B test '-Dtest=EnerlinkImportContractTest#concurrentRetriesOfFailedSuccessorReuseOnePreparation'` | Dos peticiones simultáneas devolvieron el mismo sucesor y produjeron una sola preparación adicional, sin crear sesiones. |
| Asociaciones por portal | `cd sarc-bakend && .\mvnw.cmd -B test '-Dtest=EnerlinkPortalIdentityContractTest'` | 2 pruebas HTTP, 0 fallos. |
| Ingreso, lote y asociaciones en Angular | Pruebas dirigidas de diálogo, fachada, cola y ficha de inventario | 14 pruebas, 0 fallos. |
| Ingreso y vista previa en navegador | `Feature014BrowserSandbox` y Angular en `127.0.0.1:4201` | Cuenta sintética de Analista; selector vacío, catálogo de portales, pegado, vista previa y asociación pendiente visibles. Se corrigió y revisó la superposición de ayudas en pantalla estrecha. Fixture cerrada con éxito. |
| Pausa de Nginx | `./deploy/tests/nginx-energy-pause.ps1` | Contenedor local: lecturas 200, escrituras de Consumo 503, otras rutas 200 y pausa conservada tras reiniciar. |
| Nginx completo | Bats 1.14.0 desde la imagen local, con Git Bash: `bats deploy/tests/nginx-config.bats` | 12 pruebas, 0 fallos. Se corrigieron la página de mantenimiento y la gestión de rutas del ensayo en Windows. |
| Contrato y tipos | `OpenApiContractTest` con `-Dopenapi.update=true`, seguido de `npm run api:types` | Contrato actualizado y tipos regenerados. |
| Interfaz | `npm run lint`, `npm run format:check`, `npm run build` | Pasaron. La compilación advierte presupuestos de estilos preexistentes. |
| Suite general de frontend | `npm test -- --watch=false` | 830 pruebas en 131 archivos, 0 fallos; jsdom advierte que no implementa el lienzo utilizado por gráficos. |
| Verificación general de backend | `cd sarc-bakend && .\mvnw.cmd -B verify` | 1.410 pruebas, 0 fallos, 0 errores. Los últimos casos adicionales de informes y preservación de historial pasaron por separado. |

Quedan por acreditar las filas sin prueba completa de la matriz de [quickstart](../quickstart.md), la paridad completa de informes y revisiones, el ensayo completo de recuperación y publicación y el rendimiento comparativo de 33.324 sesiones. La revisión de una edición individual que encuentra una coincidencia rechaza la operación; aún falta un flujo que permita revisar y resolver esa propuesta concreta desde la cola.
