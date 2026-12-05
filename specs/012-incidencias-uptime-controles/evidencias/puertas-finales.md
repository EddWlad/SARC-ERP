# Puertas finales de la Feature 012 (T117)

Fecha: 2026-12-05. Rama `012-incidencias-uptime-controles`, ya integrada con `origin/main`. Se compara con `linea-base.md` del 2026-12-01.

| Comprobación | Línea base | Ahora | Resultado |
|---|---|---|---|
| `./mvnw test` (Testcontainers) | 1.360 pruebas, 0 fallos | 1.644 pruebas, 0 fallos, 0 errores, 2 omitidas | Verde |
| `OpenApiContractTest` sin `-Dopenapi.update` | Verde | Verde dentro de la suite; `docs/api/openapi.json` sin cambios pendientes | Verde |
| `npm run api:types` | — | Sin diferencias en `src/app/core/api/generated` | Verde |
| `npm test -- --watch=false` | 825 pruebas en 129 archivos | 1.002 pruebas en 148 archivos | Verde |
| `npm run lint` | Éxito | Éxito | Verde |
| `npm run format:check` | Éxito | Éxito, tras pasar Prettier por 5 archivos de Uptime de la feature (solo formato) | Verde |
| `npm run build`, bundle inicial | 348,30 kB (96,73 kB transferido) | 348,72 kB (96,76 kB transferido) | Verde (≤ 500 kB) |

## Notas

- Las 2 pruebas omitidas son de `EnerlinkPerformanceBenchmarkTest`, de la Feature 014. Se ejecutan solo con su propiedad, igual que `Feature012PerformanceBench` y `Feature012BrowserSandbox`, que no corren en la suite normal.
- **`npm run build` da 5 avisos de presupuesto de estilos por componente (4 kB).** Son avisos, no errores.
  - Afectan a `measurement-page`, el tablero de Incidencias, el tablero de Consumo, `import-batch-page` de Intermitencias y el tablero de Uptime.
  - Dos de esos componentes, los tableros de Incidencias y de Uptime, los toca la 012. Cada uno pasa el límite por unos 450 bytes.
  - El presupuesto del bundle inicial no se ve afectado.
