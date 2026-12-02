# Ensayo aislado de pausa y recuperación

**Estado: acreditado en aislado con datos sintéticos (2026-12-02).** Sin producción, sin VPS y sin Cloudinary. El cambio de versión real, el manifiesto de publicación y la aprobación manual se ejecutan solo en la publicación (ver [publicar.md](../../../docs/operacion/publicar.md) y [recuperar.md](../../../docs/operacion/recuperar.md)).

## Pausa con estado parcial y recuperación

`EnerlinkRecoveryRehearsalTest` (1 prueba, PostgreSQL 18 desechable):

1. Cohorte histórica de 600 sesiones (1.200 kWh) y un lote de 1.200 filas nuevas (tres tramos de 500). Lectura previa: histórico 600 sesiones y 1.200 kWh; cargas nuevas 0.
2. La pausa llega cuando el segundo tramo empieza a aplicarse. El primer tramo ya estaba confirmado y se conserva; el interrumpido se revierte y el lote queda `FAILED`, recuperable. Cada fila del tramo confirmado tiene su resultado terminal y las demás siguen sin resultado.
3. Con la pausa activa: las lecturas siguen disponibles, el histórico es idéntico (600 sesiones, 1.200 kWh), las cargas nuevas visibles son solo las confirmadas, y el reintento y la vinculación de pendientes responden 503 `ENERGY_WRITES_PAUSED`. No aparecen escrituras adicionales.
4. Al retirar la pausa, el reintento aplica solo lo que falta: 1.200 filas nuevas, sin claves externas duplicadas y con `applied_rows = 1.200`.
5. Comparación de lecturas tras recuperar: histórico **idéntico** (0 sesiones y 0 kWh de diferencia) y las 1.200 cargas válidas presentes (1.200 sesiones y 1.200 kWh); 1.800 sesiones validadas en total.

Observación: en un lote fallido el contador `applied_rows` no se recalcula (se fija al completar), comportamiento anterior a la Feature 014; el avance real se ve en los resultados por fila.

## Pausa en el ingreso (Nginx)

- `EnerlinkWritePauseTest` (2 pruebas): escrituras directas pausadas con 503 y lecturas disponibles; una pausa durante un tramo revierte el tramo y el reintento revalida antes de escribir.
- `deploy/tests/nginx-energy-pause.ps1` con un contenedor Nginx desechable: lectura 200, confirmación, reintento, vinculación y revisión 503, otra ruta de la API 200 y pausa conservada tras reiniciar el contenedor (`Pausa Nginx verificada: lectura=200, confirmacion=503, reintento=503, vinculacion=503, revision=503, otra-api=200, tras-reinicio=503`). Se corrigió el script para Windows PowerShell 5.1, que trataba como error el avance que openssl escribe en stderr.
- `bats deploy/tests/nginx-config.bats`: 12 de 12 (Bats 1.14.0 de la imagen oficial ejecutado con Git Bash; la prueba de la pausa de Consumo incluida).
- `bats deploy/tests/check-migrations.bats`: pasa; confirma que una migración nueva con número menor o igual al último falla y que renombrar una existente falla.
- `bats deploy/tests/build-manifest.bats` no se pudo ejecutar en este equipo Windows (las herramientas del ensayo no están disponibles, código 127); el archivo no cambió en esta feature y su ejecución queda a cargo del CI de Linux.

## Migración y comparación

La migración V023 sobre 33.324 sesiones y la comparación de lecturas por tablero e informe están en [paridad aislada](paridad-aislada.md); el costo, en [rendimiento aislado](rendimiento-aislado.md).

## Pendiente para la publicación

- Seguir el manifiesto de publicación con `migrationsApplied` y el corte, y la aprobación manual del entorno `production`.
- Registrar la captura de solo lectura antes y después con el mismo corte, permisos y filtros (diferencia exigida: 0 sesiones, 0 kWh y 0 lecturas conocidas).
- Verificar las asociaciones por portal y procesar los primeros lotes reales en serie ([primeros lotes](primeros-lotes.md), que sigue pendiente por diseño).

En una reversión real, mantener la pausa mientras la versión anterior carezca de las protecciones de la Feature 014; preservar la base y las cargas válidas, y seguir [recuperar.md](../../../docs/operacion/recuperar.md). No se ejecutó ninguna reversión de producción.
