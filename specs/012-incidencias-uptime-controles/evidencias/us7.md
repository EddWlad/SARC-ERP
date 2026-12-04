# Evidencia US7: selector compacto de semanas en el Tablero de Uptime

**Fecha**: 2026-12-04 · **Tareas**: T097 a T100 · **Requisitos**: FR-150 a FR-153 · **Criterios**: SC-112 a SC-114

## Qué se entregó

- **Barra de filtros** (`features/uptime/presentation/uptime-filter-bar`):
  - Los chips del período son un `mat-chip-listbox` de selección única con `aria-label="Período"`. El chip activo conserva `aria-selected="true"`; pulsarlo otra vez no lo deselecciona.
  - «Últimos 7 días» usa `sarc-week-select` («Semana»). El campo de fecha nativo se retiró.
  - «Semanas oficiales» muestra «Desde la semana» y «Hasta la semana», agrupados para que bajen juntos cuando no caben al lado de los chips.
    - Vacíos: todo el histórico oficial.
    - Un extremo vacío toma la primera o la última semana de la lista.
    - El fin se envía como el lunes siguiente (exclusivo).
    - «Desde» posterior a «Hasta» muestra el error en línea (`role="alert"`) y no aplica nada.
    - Los selectores siguen a los filtros aplicados: si la fachada descarta el rango, quedan vacíos.
  - El calendario de rango queda solo para «Personalizado».
  - Debajo de los chips se lee el período aplicado (FR-153).
- **Fachada** (`application/dashboard-facade.ts`):
  - Pide `GET /weeks?purpose=DASHBOARD` con los filtros de alcance (red, tipo, marca, equipo, conector), solo cuando el período usa semanas y el alcance cambió.
  - Si la semana elegida ya no tiene datos con los filtros nuevos, toma la más reciente y lo anuncia en la región `aria-live` del tablero. Con un rango oficial sin datos vuelve a todo el histórico y también lo anuncia.
  - `appliedLabel`: «Semana …», «Semanas del … al …», o «Desde el primer informe semanal oficial hasta la última semana cerrada».
- **Selector compartido** (`shared/ui/week-select`), también lo usa Captura:
  - El campo muestra solo el rango (`mat-select-trigger`). La nota «En revisión» o «Sin lecturas» queda en la lista y el rango ya no se corta.
  - Ancho fijo de 260 px (antes 220 a 280 según el texto de ayuda), así dos selectores en fila quedan alineados. En pantallas de mano ocupa el ancho completo.

## Verificación

| Comprobación | Resultado |
|--------------|-----------|
| `uptime-filter-bar.spec.ts` (6) | Selector en lugar de fecha; chip activo con `aria-selected="true"` y período aplicado; calendario solo con «Personalizado»; «Desde/Hasta» con rango lunes a lunes y error de orden; cambiar de semana en dos acciones; rango descartado vacía los selectores |
| `dashboard-facade.spec.ts` (+4) | Semana por defecto antes de pedir cifras; lista recargada al cambiar filtros con reemplazo y anuncio; misma lista sin nueva petición y lista vacía; rótulos de «Semanas oficiales» |
| Frontend completo | 969 pruebas, lint y build limpios tras los ajustes visuales |
| Navegador (sandbox QA 012, base desechable, rol analista) | «Últimos 7 días» abre con la semana más reciente (23 nov – 29 nov 2026) y cambia a 9 nov – 15 nov en dos acciones, con recarga de cifras. «Semanas oficiales»: «Desde 9 nov» da «Semanas del 9 nov – 15 nov 2026 al 23 nov – 29 nov 2026»; un mismo lunes da «Semana 2 nov – 8 nov 2026»; el orden invertido muestra el error |
| Anchos 360, 390, 768, 1024 y 1440 px, claro y oscuro | Sin desplazamiento horizontal en los tres períodos con semanas o rango. A 360 y 390 px los selectores ocupan el ancho útil (328 y 358 px); desde 768 px miden 260 px y «Desde/Hasta» comparten fila. Captura sin desplazamiento a 360 y 1440 px |

## Revisión de código (propia, acotada a US7)

- Corregido durante la verificación:
  - El texto del selector se cortaba cuando la semana estaba «En revisión».
  - A 360 px los selectores no llenaban la fila.
  - Con ciertos anchos, «Desde» y «Hasta» quedaban en filas distintas.
  - Los selectores oficiales podían quedar con un rango que la fachada ya había descartado.
- Con teclado, `mat-select` cerrado también cambia de semana con las flechas: es el comportamiento estándar de Material y no se alteró.
- El mismo defecto de `aria-selected` puede existir en `shared/ui/period/period-filter` (chips de Intermitencias). Queda para US8, que cubre esa pantalla.
