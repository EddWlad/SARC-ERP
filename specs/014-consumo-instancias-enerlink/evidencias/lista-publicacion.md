# Lista de comprobaciones para publicar la Feature 014

**Estado al 2026-12-02.** Feature 014 publicada en producción con V023. La comparación histórica y el ensayo de restauración posterior pasaron. Las escrituras de Consumo están habilitadas. Quedan pendientes el cotejo de asociaciones y los primeros lotes reales. [Publicar #9](https://github.com/EddWlad/SARC-ERP/actions/runs/46896131318) · [Publicación](../../../docs/operacion/publicar.md) · [Recuperación](../../../docs/operacion/recuperar.md) · [Quickstart](../quickstart.md).

**Qué publica**: importación de Consumo por instancia de Enerlink (Autoeastern, JAC Ecuador y KIA Ecuador), asociaciones verificadas por portal, protección del período [2026-07-01, 2026-12-02), revisión de coincidencia física entre portales, pausa independiente de escrituras de Consumo y la migración aditiva **V023**. Wallbox y todas las cifras y el historial de Consumo se conservan.

## A. Antes de pedir la publicación

| # | Comprobación | Responsable | Estado |
|---|--------------|-------------|--------|
| A1 | Abrir y revisar el PR de `codex/014-consumo-instancias-enerlink` contra `main`. La fusión requiere autorización aparte. | Responsable técnico | Fusión autorizada y completada en `da3d402`. [PR #25](https://github.com/EddWlad/SARC-ERP/pull/25). |
| A2 | CI verde en backend, frontend, migraciones inmutables, dependencias, secretos y scripts de despliegue. | CI | Las seis comprobaciones pasaron en el [CI #57 del PR](https://github.com/EddWlad/SARC-ERP/actions/runs/46891139150) y el [CI #58 de main](https://github.com/EddWlad/SARC-ERP/actions/runs/46893689090). |
| A3 | Registrar el identificador que genere `version-candidata.yml`. | CI | Se verificaron el manifiesto y las tres sumas SHA-256 de [2026.12.02-58-da3d402](https://github.com/EddWlad/SARC-ERP/releases/tag/2026.12.02-58-da3d402). |
| A4 | Revisar la [aceptación aislada](aceptacion-aislada.md), la [paridad](paridad-aislada.md), el [rendimiento](rendimiento-aislado.md), la [recuperación](ensayo-recuperacion.md) y la [revisión de código y seguridad](revision-codigo-seguridad.md). | Responsable del producto | Evidencia revisada. El responsable autorizó la publicación en el chat y la aprobación se registró en `production`. |
| A5 | Ensayar V023 sobre una copia de producción restaurada en PostgreSQL 18 desechable. Publicar el puerto solo en `127.0.0.1`, usar un rol sin superusuario y mantener el entorno aislado de servicios externos. Comparar conteos y huellas, registrar el tiempo y las tablas nuevas, y eliminar el entorno. | Responsable técnico | **Completado.** V023 aplicada en 260 ms, con conteos y huellas iguales en las 48 tablas previas y ocho tablas nuevas vacías. Entorno eliminado. [Evidencia A5](ensayo-v023-copia-produccion.md). |
| A6 | Requisitos de `publicar.md`: prueba de recepción de avisos vigente, copia verificada de hace menos de 24 h, certificado con al menos 72 h, entorno `production` con revisores y secretos. | Responsable técnico | Avisos, copia local y certificado verificados. GitHub exigió la aprobación de `production`. El flujo completó la copia previa y las comprobaciones posteriores. |
| A7 | Acordar una ventana fuera del horario de captura y avisar a los analistas. Mantener la pausa de escrituras de Consumo durante la publicación. | Responsable del producto | Ventana y aviso a analistas confirmados por el responsable. La pausa se mantuvo desde la captura previa hasta verificar la paridad. |
| A8 | Cotejar los pares ACTIVO–CARGADOR por portal con el equipo físico y la fuente autorizada, para verificarlos en D2. | Analista de Monitoreo | Producción tiene cero asociaciones verificadas en los tres portales. Pendiente de recibir los originales y sus referencias de Inventario. [Registro de primeros lotes](primeros-lotes.md). |
| A9 | Publicar primero la 014. Después, renumerar V023 y V024 de la 012 a las siguientes libres y repetir su ensayo. | Responsable técnico | Feature 014 publicada. La renumeración y el ensayo de la 012 quedan pendientes en su propio trabajo. |

La revisión local partió de un árbol limpio con las 45 tareas marcadas. `git fetch origin` confirmó `origin/main` en `b1400a2` y la rama de la 014 en `84a531b`, a 13 commits de la base. Maven reportó 1.437 pruebas, 0 fallos, 0 errores y 2 omitidas del benchmark opcional. Angular pasó 833 pruebas, lint, Prettier y compilación, con un paquete inicial de 348,30 kB y cuatro avisos de presupuesto de estilos en archivos ajenos al cambio. Los tipos regenerados coinciden con los versionados. El script de migraciones inmutables pasó contra `origin/main` y V023 fue la única migración añadida.

El [CI #56](https://github.com/EddWlad/SARC-ERP/actions/runs/46875585134) identificó dos bloqueos.

- **Dependencias.** Pasó la revisión de dependencias nuevas del PR. OSV detectó dos vulnerabilidades ya presentes en `main`, `cross-spawn` 7.0.6 con CVSS 9,2 (GHSA-ghv9-86vm-4v8m) y `minimatch` 11.0.5 con CVSS 8,7 (GHSA-cf2h-pxjq-68xw). Se actualizaron a 7.1.0 y 11.0.8, respectivamente. El parche 11.0.8 también corrige los avisos medios GHSA-c859-jr93-m5j4 y GHSA-hqmv-qgp3-jx75. Se confirmó que la alerta de Dependabot n.º 12 corresponde a GHSA-cf2h-pxjq-68xw. [Resultado de Dependencias](https://github.com/EddWlad/SARC-ERP/actions/runs/46875585134/job/143440769062).
- **Secretos.** Gitleaks marcó nueve coincidencias `generic-api-key` en los commits del PR. Se verificó que cada valor se usaba como contraseña ficticia de MockMvc con Testcontainers. Las nueve pruebas generan sus contraseñas al ejecutarse. `.gitleaksignore` registra las nueve huellas con commit, archivo, regla y línea. Las comprobaciones del historial y del árbol siguen activas. [Resultado de Secretos](https://github.com/EddWlad/SARC-ERP/actions/runs/46875585134/job/143440769209).

## B. Publicación (con la pausa de Consumo activa)

Sigue «Publicación de la Feature 014 de Consumo» de [publicar.md](../../../docs/operacion/publicar.md):

1. Validar la configuración de ingreso con `sudo nginx -t` y activar la pausa: `sudo touch /var/lib/sarc/energy-write-pause.flag`. Debe seguir presente durante reinicios y la publicación. Si no se puede acreditar el bloqueo, mantener el mantenimiento general.
2. Esperar a que terminen o se interrumpan de forma registrada los trabajos en curso; comprobar con una cuenta autorizada que confirmación, reintento, vinculación y decisión responden 503 y que las consultas funcionan.
3. Registrar la **captura histórica de solo lectura** (corte, permisos, filtros; sesiones, kWh y lecturas conocidas por equipo y global) según el [quickstart](../quickstart.md#comparación-de-solo-lectura-antes-y-después).
4. **Actions → Publicar → Run workflow** con la versión candidata y modo `normal`; la aprobación en `production` es manual y vale una sola ejecución.
5. Resultado esperado `COMPLETADA`; V023 se aplica al arrancar. Se abre solo un *issue* `ensayo-restauracion` (cambio crítico con migraciones): cerrarlo con un ensayo aprobado dentro de 7 días.

## C. Después de publicar (la pausa sigue activa)

| # | Comprobación | Resultado exigido |
|---|--------------|-------------------|
| C1 | Repetir la captura de solo lectura con el mismo corte, permisos y filtros | **0 sesiones, 0 kWh y 0 lecturas conocidas** de diferencia, por equipo y global |
| C2 | Informes archivados | Sin cambios; no emitir informes nuevos como sonda |
| C3 | Disponibilidad, base de datos y versión (comprobaciones del flujo) | Correctas |
| C4 | Una diferencia cualquiera | Mantener la pausa e investigar; seguir [recuperar.md](../../../docs/operacion/recuperar.md#pausa-y-recuperación-de-consumo-feature-014) |

### Resultado observado en producción

- Nginx pasó la validación antes de activar el ingreso con pausa. Los trabajos de Consumo terminaron y las cuatro rutas directas de confirmación, reintento, vinculación y decisión devolvieron HTTP 503 ante solicitudes vacías. Las consultas del tablero respondieron HTTP 200 con la cuenta técnica.
- La candidata `2026.12.02-58-da3d402` quedó `COMPLETADA`. El registro del servidor confirmó la copia previa, V023 como única migración aplicada y diez comprobaciones posteriores aprobadas, incluida la descarga del informe archivado de verificación. [Publicar #9](https://github.com/EddWlad/SARC-ERP/actions/runs/46896131318).
- Con corte `2026-12-02T13:51:01Z`, se compararon 431 agregados SQL históricos por equipo, plataforma y global, en transacciones con rol de solo lectura. Las huellas de sesiones y revisiones coincidieron. En el tablero se usó la misma cuenta y el intervalo `[2026-01-01, 2026-12-03)` para los alcances global, Enerlink y Wallbox. El resultado fue **0 sesiones, 0 kWh y 0 lecturas conocidas de diferencia**.
- Se retiró la pausa tras verificar la paridad. Las cuatro rutas volvieron a exigir autenticación o autorización y la comprobación externa por HTTPS respondió `UP`. Se eliminaron las capturas temporales del servidor.
- La [restauración posterior en aislado](ensayo-restauracion-posterior.md) pasó 7 de 7 comprobaciones requeridas y verificó 56 tablas. El [issue #26](https://github.com/EddWlad/SARC-ERP/issues/26) se cerró con la etiqueta `aprobado`.

## D. Puesta en marcha con datos reales

1. Retirar la pausa solo tras registrar la autorización operativa y C1 a C3: `sudo rm /var/lib/sarc/energy-write-pause.flag`.
2. Verificar en Inventario, por portal, cada asociación ACTIVO–CARGADOR cotejada en A8; resolver candidatos ambiguos y revisar las ausentes.
3. Procesar el primer lote auténtico de **Autoeastern, JAC Ecuador y KIA Ecuador en serie**: revisar portal, fechas, equipo, conteos y posibles coincidencias antes de confirmar; detener el piloto ante fechas protegidas o asociaciones pendientes inesperadas. Registrar UUID, responsable, corte, decisiones y delta por equipo y global en [primeros lotes](primeros-lotes.md).
4. Actualizar el estado en `spec.md`, `documents/control-cambios-prd.md` y `docs/operacion/` con la fecha y la versión publicadas.

## E. Qué hacer si algo falla

Mantener la pausa, preservar la base y las cargas válidas y seguir [recuperar.md](../../../docs/operacion/recuperar.md): se corrige hacia adelante con una candidata compatible; no se edita V001 a V023 ni se restaura una copia anterior como atajo. Un retorno de binario solo se contempla si el procedimiento lo autoriza y la compatibilidad está probada.

## Límites conocidos que conviene tener presentes

- Una edición individual que deja el mismo equipo, conector e instante que una sesión de otro portal se rechaza con un mensaje explicativo; no se envía a la cola (decisión del 2026-12-02).
- El período protegido está fijo en código, como lo pide la especificación.
- No se recorrió en navegador la pantalla de revisión física ni la ficha de asociaciones por portal (las cubren pruebas de Angular y de contrato).
- Con dos confirmaciones simultáneas de portales distintos, el procesamiento tarda unos 2,5 a 3,2 s en lugar de 0,5 a 0,8 s (ver [rendimiento](rendimiento-aislado.md)).
