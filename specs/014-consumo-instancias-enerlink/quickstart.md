# Quickstart — Validación y publicación de Feature 014

## Preparación del entorno aislado

Ejecutar después de implementar, con Java 25, Maven Wrapper, Docker activo con PostgreSQL 18 de Testcontainers, Node 24 y npm. Usar datos sintéticos o una copia autorizada aislada y almacenamiento en memoria/local con lectura de bytes exactos. Deshabilitar credenciales y destinos de producción. Anotar commit, migraciones, perfiles, cortes, filtros, roles, huellas de originales y evidencias. Preparar Administrador, Analista y usuario de consulta mediante la fixture.

Desde la raíz, en PowerShell (en Linux usar `./mvnw`), ejecutar tras agregar los escenarios a las suites existentes:

```powershell
Push-Location sarc-bakend
.\mvnw.cmd -B test '-Dtest=SessionParsersTest,TabularReaderTest,EnergySessionSchemaTest,ConsumptionApiTest,ConsumptionSessionActionsApiTest,ConsumptionCalculatorTest,ConsumptionReadAccessTest'
.\mvnw.cmd -B test '-Dtest=EnerlinkImportContractTest,EnerlinkPortalIdentityContractTest,EnerlinkMigrationTest,EnerlinkWritePauseTest,AdvisoryLocksTest,EnerlinkBatchOriginalTest,ImportBatchRepositoryAdapterTest'
.\mvnw.cmd -B verify
Pop-Location

Push-Location sarc-frontend
npm ci
npm run api:types
git diff --exit-code -- src/app/core/api/generated
npm run lint
npm run format:check
npm test -- --watch=false
npm run build
Pop-Location
```

El primer comando selectivo ejecuta las suites existentes. El segundo selecciona las pruebas actuales de contrato, concurrencia, migración y pausa de la 014; los escenarios restantes siguen señalados en `tasks.md`. `verify` ejecuta la comprobación completa de CI, incluido el contrato OpenAPI. Ejecutar además los ensayos de Nginx en Linux con Bats (`bats deploy/tests/nginx-config.bats`). En Windows puede ejecutarse también `./deploy/tests/nginx-energy-pause.ps1` para el ensayo aislado con Docker. [CI](../../.github/workflows/ci.yml)

Para el recorrido de navegador, prever una fixture `Feature014BrowserSandbox` siguiendo la de Feature 011, con original en memoria, backend en loopback, base de prueba y proxy generado. Estos comandos dependen de la fixture que se incorporará en implementación. Arrancar en dos terminales desde la raíz.

```powershell
Set-Location sarc-bakend
.\mvnw.cmd -B test '-Dtest=Feature014BrowserSandbox' '-Dsarc.qa.browser014=true'
```

```powershell
Set-Location sarc-frontend
npm ci
npm start -- --host 127.0.0.1 --port 4201 --proxy-config ../sarc-bakend/target/feature014-browser-proxy.json
```

Abrir [127.0.0.1:4201](http://127.0.0.1:4201) una vez generado el proxy. Al terminar, crear `sarc-bakend/target/feature014-browser.done` para que la prueba finalice y cerrar el servidor Angular. La fixture usa el patrón de limpieza y aislamiento existente. [Fixture Feature 014](../../sarc-bakend/src/test/java/com/tidsec/sarc_bakend/Feature014BrowserSandbox.java)

## Datos representativos y recorrido 8362

Crear dos equipos A y B con conectores, y verificar en inventario el par `Plaza QA` / `Cargador QA` para A en Autoeastern y para B en JAC Ecuador. Preparar por separado una asociación verificada de KIA Ecuador para ensayar archivo y pegado. Elegir el portal en SARC. El portal queda fuera del archivo. Usar encabezado TSV y una fila por archivo.

```text
ID	INICIO (UTC+00:00)	TERMINO (UTC+00:00)	ACTIVO	CARGADOR	CONECTOR	ENERGIA CARGADA
```

| Original de ensayo | Fila de ejemplo (campos del encabezado anterior) |
| --- | --- |
| Autoeastern | 8362 · 15-06-2026 10:00:00 · 15-06-2026 11:00:00 · Plaza QA · Cargador QA · A - PUESTO 1 - CCS1 · 20 |
| JAC Ecuador | 8362 · 15-06-2026 10:00:00 · 15-06-2026 11:00:00 · Plaza QA · Cargador QA · A - PUESTO 1 - CCS1 · 30 |

Confirmar los dos lotes. Filtrar el día declarado y los equipos por separado. A debe mostrar **1 sesión y 20 kWh** y B **1 sesión y 30 kWh**. En el conjunto aislado de dos cargas, el global sin filtro de equipo ni plataforma debe mostrar **2 sesiones y 50 kWh**. El mismo resultado se obtiene al filtrar por Enerlink. Reimportar ambos originales en sus mismos portales. Deben sumar **0 sesiones y 0 kWh**, con los totales previos intactos. Consultar dashboard y emitir PDF/Excel en aislado con mismos filtros, permisos y corte. Repetir la matriz con fechas del **15-01-2027** en un conjunto de prueba reiniciado para conservar el ID de ensayo 8362. Al reutilizar el mismo ID dentro de una instancia en un conjunto existente, probar el flujo de corrección.

Para el otro portal en la prueba de coincidencia, verificar otro par para el **mismo equipo A**. Enviar una fila en KIA Ecuador con el mismo conector e instante e ID diferente de 8362. El caso debe quedar en revisión con el original visible al revisor y mantener A en 1 sesión y 20 kWh y el global en 2 sesiones y 50 kWh. Probar `UTC-05:00` a las 05:00 frente a `UTC+00:00` a las 10:00 para el mismo instante. La misma hora textual con distintos desplazamientos expresa instantes diferentes. Incluir variantes con término ausente y kWh 0 versus ausente.

## Matriz de aceptación

`USn.m` indica la historia y el número de escenario de [spec.md](spec.md). Reiniciar o aislar datos cuando un resultado dependa de una cifra inicial. Los casos no se acreditan hasta registrar el resultado observado.

| Escenario | Requisitos | Ejecución y resultado esperado |
| --- | --- | --- |
| US1.1 | FR-001–002, SC-001 | Seis combinaciones portal × archivo/pegado. Intento sin portal o código inválido resulta en cero filas. Vista previa, confirmación e historial coinciden. Reiniciar el formulario y cambiar portal antes de confirmar. Solo la vista previa nueva se aplica y sus decisiones se revisan nuevamente. |
| US1.2 | FR-003–004, FR-006, FR-012, SC-002 | Ejecutar 8362 de junio 2026 y enero 2027 con los resultados indicados. Reimportaciones dejan los mismos UUID por portal y deltas cero. |
| US1.3 | FR-002 | Libro con una fila admisible en primera hoja y otra protegida en segunda. Se lee solo la primera y recibe el portal seleccionado. |
| US2.1 | FR-009, SC-003 | Lotes independientes con INICIO a las 00:05 declaradas en UTC el 30-06, 01-07, 30-11 y 01-12 de 2026. Permitir 30-06 y 01-12. Bloquear 01-07 y 30-11. Probar término en otro período y volver a importar un original del 01-12 cuyo lote anterior se descartó. |
| US2.2 | FR-010, SC-003 | Original mixto con una fila legible en período protegido y kWh no numéricos, más filas permitidas. Repetir con un ID duplicado o identidad pendiente. Identificar las filas protegidas, mostrar el rango, bloquear antes del primer tramo y contabilizar cero. Preparar luego un lote corregido de fechas admisibles. |
| US2.3 | FR-011, SC-003 | Sembrar lote previo con ámbito vacío. Bloquear confirmación y reintento si incluye fechas protegidas, aunque falte portal. Si es admisible, exigir selección y nueva vista previa. Alterar o retirar el original y comprobar bloqueo por evidencia. Una corrección de portal en un lote ya confirmado con instancia debe rechazarse. |
| US2.4 | FR-002, FR-011–012, SC-003 | Fallo simulado antes de un tramo posterior con resultados anteriores persistidos. En lote admisible se preservan original, huella, números de fila, UUID, estados y procedencia. El sucesor aplica solo filas faltantes. Con fecha protegida en cualquier fila del original, aplicar cero adicionales, incluso si esa fila ya tenía resultado previo. Simular un fallo antes de tener la vista previa del sucesor y repetir la petición `portal-preview` aceptada desde dos clientes. Debe quedar el mismo sucesor, una sola preparación encolada y cero escrituras adicionales hasta confirmar una vista previa revisada. Probar que la petición obsoleta con otro portal recibe conflicto. |
| US3.1 | FR-004 | Repetir ID en lote y reimportar una sesión idéntica. Total una sesión. Dar de baja y reimportar dentro del mismo portal. Preservar baja y cero de aporte oficial. |
| US3.2 | FR-005, SC-004 | Cambiar kWh en mismo cargador e ID. Probar sin y con aprobación y verificar revisión. En otro cargador, mostrar «Cambian de cargador» y conservar vínculo hasta reasignación explícita. Probar rechazo por versión obsoleta. |
| US3.3 | FR-006, FR-012, SC-004 | Único par solo global, par verificado solo en otro portal o dos candidatos activos en el mismo portal. Todos quedan pendientes y aportan cero. Probar retiro auditado, verificación por portal y vinculación posterior. Retirar o modificar una asociación entre vista previa y aplicación; comprobar revalidación. |
| US3.4 | FR-007–008, SC-004 | Misma evidencia física en otro portal con otro ID y con ID compartido en corridas independientes. Estado pendiente y cero de aporte. Comparar término faltante/discrepante y nulo frente a cero kWh. En ensayos separados, confirmar duplicado, confirmar cargas distintas con evidencia, y mantener pendiente si es insuficiente. |
| US3.5 | FR-003, FR-007, FR-012 | Sembrar sesión de ámbito vacío. Reutilizar su ID para carga distinta y admitirla. Reutilizar su equipo, conector e instante con ID distinto y retener para revisión. Comprobar que la sesión histórica conserva su ámbito. |
| US3.6 | FR-006–008, FR-012 | Primero importar sin identidad verificada, luego vincular. La coincidencia surge antes de promover la sesión. Simular dos confirmaciones de portales distintos y otra prueba con el mismo ámbito/ID en conexiones PostgreSQL independientes. Sincronizar ambas antes de adquirir bloqueo. Esperar como máximo un ingreso oficial para la coincidencia física y una sola sesión por clave externa. Repetir con una pendiente heredada sin instancia: si una carga con instancia cuenta primero, queda retenida la propuesta de vínculo histórica. Si se vincula primero la histórica, se retiene la carga con instancia. Probar la carrera entre ambas y verificar que confirmar el duplicado conserva UUID, instancia y estado existentes. Sembrar más sesiones pendientes que el tamaño de un tramo y sincronizar la confirmación concurrente al terminar el primero. Comprobar que la otra conexión puede adquirir un bloqueo del primer tramo antes de que finalice la vinculación masiva. Forzar un conflicto transitorio en un tramo posterior y verificar que su reintento conserva los resultados del primero, sin duplicar conteos ni kWh. |
| US3.7 | FR-006, SC-004 | El mismo par normalizado en dos portales identifica dos equipos. Usar diferencias de tildes, mayúsculas y espacios, comprobar las dos vinculaciones y la procedencia. |
| US3.8 | FR-008, FR-012, SC-004 | Original fuera de totales por aprobación pendiente o baja. Confirmar duplicado con motivo y actor. Repetir petición adjudicada y reimportar idéntico. Mantener la original y cero deltas. Probar decisión conflictiva con versión antigua y rechazo desde cuenta de consulta. |
| US4.1 | FR-012, SC-005 | Migrar copia de base anterior con históricos de ámbito vacío, fechas protegidas, valores conocidos y ausentes, aprobaciones y bajas. Capturar atributos y cifras, comparar antes y después con mismo corte, permisos y filtros. Cero diferencias y mismos identificadores. |
| US4.2 | FR-012 | Incluir validadas, en vinculación y en revisión física. Comparar dashboard e informes aislados. Solo validadas elegibles suman una vez. Aprobaciones de fuente, energía superior a 1.000 kWh y redondeo por lectura siguen vigentes. |
| US4.3 | FR-013, SC-005 | CSV o pegado Wallbox del 01-07 o 30-11 de 2026 con equipo verificado por serie. Confirmar y reimportar. Conservar fecha Ecuador, una sola sesión y flujo habitual sin portal. |

Añadir pruebas de contrato con permiso insuficiente, ausencia de motivo, versión de lote obsoleta, pausa sobre un trabajo encolado, decisión de distinción con evidencia cambiada y vuelta del servicio preservando las sesiones aceptadas. Probar los controles de revisión y selección por teclado. Comprobar informes archivados sin reemisión y tiempo de actualización de esquema en copia de escala representativa. [Contrato de Consumo](contracts/consumo.md) · [Contrato de Inventario](contracts/inventario.md)

## Medición comparativa del procesamiento en aislado

Usar una base sintética de escala equivalente a las 33.324 sesiones de referencia. Ejecutar la base publicada y la candidata sobre copias equivalentes, con el mismo equipo, recursos de PostgreSQL, tamaños de tramo, originales y número registrado de repeticiones. Restablecer la fixture entre corridas. Usar un lote válido común para comparar la ruta ordinaria y lotes con coincidencias y relectura de un original para observar los caminos nuevos.

Registrar filas por lote y por tramo, tiempo de preparar la vista previa, de releer y cotejar el original, de aplicar los tramos, de consultar candidatas y de esperar por el bloqueo. Incluir una corrida sin contención y otra con las dos operaciones concurrentes sincronizadas. Comparar las rutas comunes y marcar como no aplicables en la base las operaciones exclusivas de la 014. Registrar también conteos y kWh para verificar que la medición preservó los resultados. Guardar las mediciones y su comparación en `evidencias/rendimiento-aislado.md`. Los tiempos documentan el comportamiento observado, sin introducir un SLA nuevo.

## Comparación de solo lectura antes y después

1. Antes de publicar, constatar que terminaron o se interrumpieron de forma controlada los trabajos de Consumo. Congelar las escrituras relevantes para el conjunto comparado entre las dos capturas. Registrar instante de corte ISO 8601, rango `[desde, hasta)` por fecha de origen, filtros y alcance autorizado de equipos. Incluir un conjunto de todos los equipos y conjuntos filtrados por plataforma para el histórico, incluidos Enerlink de ámbito vacío y Wallbox. Usar los mismos filtros, permisos y corte en las dos capturas. El corte por creación fija la cohorte; la pausa evita cambios de revisiones o elegibilidad entre muestras.
2. Ejecutar en una sesión `psql` con credenciales de solo lectura y el alcance autorizado. Definir `desde`, `hasta`, `corte`, `fuente`, `red`, `tipo` y `equipo` con `-v` o `\set`. Usar `*` para filtros opcionales sin selección. La consulta completa supone un principal autorizado sobre el conjunto de equipos evaluado. Para permisos restringidos, aplicar en ambas pasadas la misma lista autorizada de UUID antes de agregar. Exportar solo agregados y cotejar atributos por UUID con huellas internas de solo lectura.

```sql
BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY;
SELECT GROUPING(equipment_id) AS es_global, equipment_id,
       count(*) AS sesiones, count(energy_kwh) AS lecturas_conocidas,
       coalesce(sum(energy_kwh), 0) AS kwh_conocidos
FROM energy_session
WHERE deleted_at IS NULL AND state = 'VALIDATED'
  AND start_date >= :'desde'::date AND start_date < :'hasta'::date
  AND created_at <= :'corte'::timestamptz
  AND (:'fuente' = '*' OR source = :'fuente')
  AND (:'red' = '*' OR network = :'red')
  AND (:'tipo' = '*' OR infrastructure_type = :'tipo')
  AND (:'equipo' = '*' OR equipment_id::text = :'equipo')
GROUP BY GROUPING SETS ((equipment_id), ())
ORDER BY es_global, equipment_id;
COMMIT;
```

3. Tras instalar la candidata, repetir antes de abrir confirmaciones y antes del primer lote real. Comparar la unión de UUID de cargadores y el global. Resultado exigido: **0 sesiones, 0 kWh y 0 lecturas conocidas de diferencia**. El conteo de lecturas distingue cero conocido de ausencia de dato. Comprobar que UUID, instancia, equipo, fechas, estado, baja, kWh y revisiones coinciden en la cohorte. Para el tablero, corroborar la consulta oficial de lectura con la misma cuenta, rango y filtros de equipo/plataforma. La prueba de emisión de informes se hace en aislado porque emitir un PDF/Excel archiva una copia. En producción se usan las cifras de solo lectura y se comprueba el acceso a informes archivados según permiso. Una diferencia mantiene la pausa y abre investigación antes de confirmar lotes.

## Publicación manual y primer lote real

1. Validar resultados aislados, prueba de actualización de V022 y recuperación, manifiesto de migraciones y CI verde de candidata. Revisar disponibilidad de asociaciones y activación de la pausa. Verificar recepción vigente de avisos, copia local verificada de menos de 24 h y certificado con al menos 72 h. Registrar responsable y suplente. [Versión candidata](../../docs/operacion/version-candidata.md) · [Publicar](../../docs/operacion/publicar.md)
2. Preparar la pausa de escrituras que sobreviva al reinicio y capturar el histórico. Solicitar manualmente **Actions → Publicar → Run workflow**, con versión candidata y modo `normal`. Aprobación explícita de responsable o suplente en `production`. Conservar resultado `COMPLETADA`, checks, versión, `migrationsApplied` y `preDeployBackup`. Ejecutar la segunda captura del histórico y comparar antes de habilitar escrituras.
3. Conseguir de cada operación su primer archivo **real** y origen confirmado. Cotejar todos sus pares con el equipo físico, registrar evidencia y verificar cada asociación para su portal con los editores vigentes. Revisar ausentes y ambiguos. Cuando todos los pares esperados para contabilizar estén resueltos, habilitar el piloto y procesar **un lote por portal, en serie**. Verificar en cada vista previa etiqueta, período, conteos, equipos, incidencias físicas y kWh elegibles. Si hay asociaciones pendientes que debían contabilizarse o fechas protegidas, detener la confirmación y corregir. Documentar por separado las pendientes legítimas, que aportan cero.
4. Tras cada confirmación, comparar resultados del lote y delta por equipo y global, separando aprobaciones, pendientes y duplicados. Guardar UUID del lote, portal, corte, sumas y decisión del responsable de liberar el siguiente. Los archivos de prueba se usan exclusivamente en el entorno aislado.

## Reversión y pausa de confirmaciones

- Ensayar antes de publicar una pausa de escrituras de Consumo independiente del indicador de mantenimiento que administra `sarc-deploy`. La candidata 014 debe respetarla en confirmación/reintento, trabajador antes de cada tramo, vinculación y resolución de casos. Preparar una protección temporal en el ingreso que también funcione con el binario anterior, con validación de Nginx (`sudo nginx -t`) y prueba en aislado. La protección de ingreso debe rechazar métodos de escritura en `/api/v1/energy/imports` y sus subrutas, incluidas confirmación y reintento, y en `/api/v1/energy/sessions` y sus subrutas, incluida la vinculación de pendientes. En la 014, aplicar la misma pausa a la resolución de coincidencias. Verificar rutas directas además de la interfaz. En una versión sin distinción fiable por plataforma en las rutas compartidas, bloquear temporalmente todas esas escrituras de Consumo, incluido Wallbox, hasta recuperar la protección. Mantener consultas disponibles cuando la compatibilidad lo permita. Si la protección de ingreso no está validada, mantener el servicio en mantenimiento global.
- Ante incidente, activar la pausa antes de mover versiones. Detener nuevos trabajos y drenar o interrumpir de forma registrada los que estaban en curso. Cotejar los tramos efectivos y huellas de sesiones conservadas. Probar que confirmación, reintento y vinculación directa reciben bloqueo de servidor y cero escrituras, incluso con pantalla anterior o job encolado. La trayectoria de recuperación se decide con el responsable según `migrationsApplied` y los datos aceptados.
- Si se aplicó la migración 014, conservar esquema, historial Flyway y cargas válidas. Publicar hacia adelante una candidata compatible por el procedimiento manual, manteniendo la pausa hasta recuperar las protecciones. El manifiesto de una versión anterior sin la migración es incompatible. En el caso de retorno de binario que sí autorice el procedimiento (sin migraciones nuevas aplicadas y compatibilidad ensayada), conservar la base existente y mantener la pausa externa antes de retirar mantenimiento. Si ya se aceptaron cargas nuevas, cualquier reversión exige decisión registrada del responsable y evidencia de preservación de esas cargas.
- Revalidar versión, readiness, conteos, kWh, lotes parciales, revisión retenida y protección de la 014 antes de levantar la pausa. Mantener la restauración del respaldo previo como último recurso del procedimiento de SARC, con autorización explícita y evaluación de datos posteriores. La recuperación prevista preserva todas las cargas válidas incorporadas. [Recuperar](../../docs/operacion/recuperar.md) · [Restaurar](../../docs/operacion/restaurar.md)
