# Rendimiento aislado: medición pendiente

**T045 no acreditada.** Aún no se ha comparado el procesamiento de la versión publicada con la candidata, ni se han medido relectura, aplicación por tramos, consultas de candidatas y espera de bloqueos con y sin contención. No hay base para concluir si la Feature 014 cambia el tiempo de procesamiento.

Como comprobación parcial de actualización de esquema, `EnerlinkMigrationTest` generó 33.324 sesiones sintéticas en PostgreSQL 18 local y midió una sola aplicación Flyway de V023: 288 ms, sin carga concurrente. Se conservaron 33.324 sesiones, 497.865,000 kWh y la huella de los UUID. Este número no mide una importación ni constituye un límite de rendimiento.

Para completar la medición se debe seguir el procedimiento de [quickstart](../quickstart.md): copias equivalentes, mismos recursos y originales, repeticiones registradas, una corrida sin contención y otra con operaciones sincronizadas; reconciliar sesiones y kWh antes de comparar los tiempos.
