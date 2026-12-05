# Evidencia de US3: informe semanal oficial desde «Captura»

Fecha: 2026-12-01. Sin datos reales: inventario y lecturas sintéticos (`Feature005Fixtures`, `WeeklyOfficialFixture`).

## Verificación automática

| Comprobación | Resultado |
|--------------|-----------|
| Backend `./mvnw test` completo | 1499 pruebas, 0 fallos |
| `WeeklyOfficialPolicyTest` (12) | FR-120.1 a .4 y .6: oficial con una lectura elegible, duplicado en revisión, semana incoherente y margen de 7 días, sin semana, pendiente/observada/excluida nunca oficial, corrección pendiente no invalida, decisión `CHOOSE` válida solo con la misma revisión validada, `KEEP_PROVISIONAL`, 24 h/30 días/semana exacta nunca entran |
| `WeeklyOfficialCalculatorTest` (6) | media de pares (100, 90 y 50 ⇒ 80,00), 0 % participa, redondeo final, cobertura, porcentaje informado o derivado de los cuatro estados |
| `WeeklyReportCaptureApiTest` (10) | `WEEKLY_REPORT` con y sin horario real, semana no lunes / no cerrada, un solo límite, identidad repetida, sin modo igual que antes, captura de 24 h con segundos, libro diario solo con ejecución `COMPLETED` |
| `WeeklyOfficialSummaryApiTest` (10) | bloque `weeklyOfficial` solo con reconocimiento habilitado; rango con 0 % y semana sin medición; 80,00; duplicado en revisión; apertura en la semana más reciente; un solo informe |
| `WeeklyOfficialReportTest` (5) y `Feature012UptimeCoherenceTest` (1) | PDF con la sección oficial, Excel con la hoja y sus columnas (0 % como número, textos «Sin medición», «En revisión», «No informado»); tablero, PDF y Excel coinciden en cifras, rótulos, método, semanas, horarios con segundos, cobertura y estados; un informe archivado antes conserva su huella |
| Frontend `npm test` | 903 pruebas en 135 archivos, todas verdes |
| `npm run lint`, `npm run format:check`, `npm run build` | éxito; bundle inicial 348,72 kB (límite 500 kB) |

## Escenarios del quickstart cubiertos

B5 a B8: informe de una semana para dos conectores con rótulo, gráfica, PDF y Excel; un solo punto; 0 % como caída medida y semana sin medición; la captura de 24 horas sigue funcionando con su intervalo real.

## Verificación en navegador (T067)

Base desechable de Testcontainers (`Feature012BrowserSandbox`) con inventario de 005, cuatro semanas de informes (0 %, captura con horario real, solo porcentaje, duplicado) y el reconocimiento habilitado. Usuario Analista de prueba, tema oscuro.

| Comprobación | Resultado |
|--------------|-----------|
| Tablero, 1280 px | Bloque «Informe semanal oficial» con cifra, «Cobertura · 1 de 17 pares» y «En revisión: 0»; tabla de tendencia con «9 nov – 15 nov 2026 · 97,02 %»; tabla de conectores con Procedencia («Calculado con los cuatro estados entregados por Enerlink»), Vía («Captura»), horario real con segundos y estados |
| Gráficas | Una por método, cada una con su título; el método exacto dice «No hay semanas calendario exactas validadas en esta vista» |
| Tablero, 360 px | Sin desplazamiento horizontal de la página (`scrollWidth` = `clientWidth` = 360); la tabla de conectores se desplaza dentro de su contenedor |
| Captura | Tipo «Informe semanal oficial»; selector de semanas con «En revisión», «Sin lecturas» y «Otra semana…»; formulario con «Horario real: Desde/Hasta (opcional)» (`datetime-local`, `step=1`, «Vacío: Horario real no informado»); guardar sin horario crea la lectura en «Pendiente» |

## Revisión de código (nivel medio)

Un hallazgo importante, corregido: el tablero mostraba las semanas como fecha ISO y el PDF y el Excel como «9 nov – 15 nov 2026»; ahora usa el mismo rótulo. Cinco menores, sin aplicar: una consulta por semana en el bloque oficial (p95 sin medir), alcance de conectores calculado dos veces, filas del libro diario sin detección de duplicados, decisiones de revisión aún inexistentes (US4) y etiqueta del punto único y tooltip de huecos solo en la tabla accesible.

## Pendiente y límites

- Sin la pasada completa de `impeccable` (critique y audit con axe) ni capturas en claro a 1440 px del tablero y de la captura.
- No se probó en el navegador el rango «Semanas oficiales» (el clic no cambió el rango en la pasada manual); lo cubren las pruebas de API y de componente.
- La tabla de conectores a 360 px depende de su desplazamiento interno; no se revisó la lectura táctil.
- El tablero abre en la semana más reciente con cifra oficial (FR-134), que puede diferir de la semana de las secciones provisionales de 006 cuando esa semana tiene un duplicado en revisión.
- Los errores de regla de negocio responden 422, no 400 como decía el contrato (`UPTIME_WEEK_NOT_ALIGNED`, `UPTIME_WEEK_NOT_CLOSED`).
