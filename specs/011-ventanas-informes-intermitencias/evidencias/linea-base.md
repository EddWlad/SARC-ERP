# Línea base de pruebas — Feature 011

Registrada el 2026-11-29 antes de cambiar código de la feature.

| Suite | Comando | Resultado |
|-------|---------|-----------|
| Backend | `./mvnw.cmd test` | 1.280 pruebas, 0 fallos, 0 errores, 0 omitidas |
| Frontend | `npm test -- --watch=false` | 126 archivos, 801 pruebas, 0 fallos (incluye `issued-report.spec.ts`, agregado antes de medir) |

Sin datos reales, rutas locales ni secretos.
