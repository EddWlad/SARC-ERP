# Lista de comprobaciones para publicar la Feature 014

**Estado**: preparada el 2026-12-02; **nada de esto se ha ejecutado**. La publicación la solicita el responsable técnico y la aprueba el responsable del producto o su suplente en el entorno `production` ([publicar.md](../../../docs/operacion/publicar.md)). Esta lista solo ordena lo que ya está en esa guía, en [recuperar.md](../../../docs/operacion/recuperar.md) y en el [quickstart](../quickstart.md).

**Qué publica**: importación de Consumo por instancia de Enerlink (Autoeastern, JAC Ecuador y KIA Ecuador), asociaciones verificadas por portal, protección del período [2026-07-01, 2026-12-02), revisión de coincidencia física entre portales, pausa independiente de escrituras de Consumo y la migración aditiva **V023**. Wallbox y todas las cifras y el historial de Consumo se conservan.

## A. Antes de pedir la publicación

| # | Comprobación | Responsable | Estado |
|---|--------------|-------------|--------|
| A1 | El PR de la rama `codex/014-consumo-instancias-enerlink` está revisado y se fusiona en `main` | Responsable técnico | Pendiente |
| A2 | CI verde: backend, frontend, migraciones inmutables, dependencias, secretos y scripts de despliegue | CI | Pendiente |
| A3 | `version-candidata.yml` genera la versión candidata (anotar su identificador) | CI | Pendiente |
| A4 | Aceptación aislada y evidencias revisadas: [aceptación](aceptacion-aislada.md), [paridad](paridad-aislada.md), [rendimiento](rendimiento-aislado.md), [recuperación](ensayo-recuperacion.md), [revisión](revision-codigo-seguridad.md) | Responsable del producto | Pendiente |
| A5 | **Ensayo de V023 sobre una copia restaurada de producción** en un PostgreSQL 18 desechable (sin red ni puertos, rol sin superusuario), como se hizo con V021: conteos y columnas de las tablas existentes intactos, tablas nuevas creadas, tiempo de aplicación. Usa la copia cifrada y la clave locales sin imprimirlas | Responsable técnico (requiere su autorización) | Pendiente |
| A6 | Requisitos de `publicar.md`: prueba de recepción de avisos vigente, copia verificada de hace menos de 24 h, certificado con al menos 72 h, entorno `production` con revisores y secretos | Responsable técnico | Pendiente |
| A7 | Ventana fuera del horario de captura y aviso a los analistas: durante la publicación las escrituras de Consumo están en pausa | Responsable del producto | Pendiente |
| A8 | Lista de pares ACTIVO–CARGADOR por portal cotejada con el equipo físico y la fuente autorizada, lista para verificar (paso D2); sin ella las cargas nuevas quedan pendientes y aportan cero | Analista de Monitoreo | Pendiente |
| A9 | Coordinación con la Feature 012: 014 se publica primero; 012 renumera V023 y V024 a las siguientes libres y repite su ensayo de migración | Responsable técnico | Pendiente |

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
