# Línea base aislada — Feature 014

Fecha de ejecución: 2026-12-01.

- Rama: `codex/014-consumo-instancias-enerlink`.
- Base: `b1400a2d652a929f96d064c45d2aaaa530e4ec45`.
- Referencia publicada: `2026.11.29-53-8deb205`. Los árboles `sarc-bakend` y `sarc-frontend` coinciden con la base de esta rama.
- Alcance funcional: RF-003 registrado en `documents/control-cambios-prd.md`, entrada CC-PRD-014-20261201.
- Última migración integrada: `V022__incidencias_rotulo_protocolo.sql`. Flyway validó y aplicó 22 migraciones en PostgreSQL 18.6 desechable.
- Entorno: Java 25, Maven Wrapper y Testcontainers con datos sintéticos. La ejecución se realizó en el worktree de la Feature 014.

Comando ejecutado desde `sarc-bakend`:

```powershell
.\mvnw.cmd -B test '-Dtest=SessionParsersTest,ConsumptionCalculatorTest,ConsumptionApiTest,ConsumptionSessionActionsApiTest'
```

Resultado: **71 pruebas, 0 fallos, 0 errores, 0 omitidas**. Esta línea base describe el comportamiento previo a la implementación de la Feature 014.
