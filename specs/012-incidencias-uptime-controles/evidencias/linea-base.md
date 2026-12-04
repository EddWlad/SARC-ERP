# Línea base antes de implementar la Feature 012

Fecha: 2026-12-01. Rama `012-incidencias-uptime-controles` creada desde `main` (b1400a2). Sin datos reales ni secretos.

## Backend (`sarc-bakend/`)

| Comprobación | Resultado |
|--------------|-----------|
| `./mvnw.cmd test` | éxito: 1360 pruebas, 0 fallos, 0 errores, 0 omitidas (162 clases) |

## Frontend (`sarc-frontend/`)

| Comprobación | Resultado |
|--------------|-----------|
| `npm test -- --watch=false` | 825 pruebas en 129 archivos, todas verdes (con el rótulo `PRIOR_HANDLING` de T013 ya agregado) |
| `npm run lint` | éxito |
| `npm run format:check` | éxito |
| `npm run build` | éxito; bundle inicial 348,30 kB sin comprimir y 96,73 kB transferido |

El frontend se midió después de T013, que solo agrega un rótulo; el bundle inicial no cambia de forma apreciable. T117 compara contra estas cifras.
