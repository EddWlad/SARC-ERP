# ADR 0015: Ventanas por día y punto

- Estado: aceptada (Feature 011, 2026-11-29)
- Contexto: `specs/011-ventanas-informes-intermitencias/` (spec, plan, research R1 a R11)

## Decisión

1. **Proyección en memoria, sin esquema nuevo.** Los tramos diarios, las filas por fecha y punto y la cuadrícula
   (`WindowDayGrid`) se calculan al leer desde `itm_window`. No hay migración (principio III) ni índices nuevos.
2. **Una sola función de reparto, agrupación y orden** (`PeriodSlicer.partsByDay` y `WindowDayGridBuilder`, puras y en
   `domain`). La vista, el PDF y el Excel leen el mismo `WindowDayGridService`, así que no pueden diferir. Las
   proyecciones viven en `domain/model/window` porque ArchUnit impide que `domain` dependa de `application`.
3. **Paginación por grupos completos**, en memoria sobre la cuadrícula ordenada. El informe toma el conjunto completo
   en el servidor y nunca recorre páginas.
4. **Tipo de informe propio** `INTERMITTENCY_WINDOWS`, restringible. El perfil es `WITH_OPERATIONS` si hay algún tramo
   no confirmado y `OFFICIAL_ONLY` en otro caso; la clave de criterio `windowStates` guarda los estados.
5. **Tope y rechazo antes de generar:** `countInRange` cuenta ventanas distintas (50.000) y un conjunto sin filas se
   rechaza con `REPORT_NO_DATA`; en ambos casos no se genera ni se archiva nada.
6. **Se retira `official.pointDays` («Días-equipo») del contrato** de `/summary`, de la pantalla y de las emisiones
   nuevas. Los informes ya archivados no se tocan. `CoverageBlocks.pointDays` es otro concepto y se conserva.
7. **`GET /windows` no cambia** (lo usan las facades de ventanas abiertas y de revisión).

## Consecuencias

- Ventana abierta antigua: un tramo por día hasta el corte, acotado por el rango pedido.
- Los tramos heredan el estado de su ventana: una corrección o un cambio de estado se refleja en la siguiente lectura;
  un informe emitido no cambia nunca.
- Alternativas descartadas: persistir tramos (duplica el dato y exige sincronizarlo) y paginar eventos (parte los
  grupos entre páginas).
