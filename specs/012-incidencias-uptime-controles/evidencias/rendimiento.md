# Rendimiento de la Feature 012 (T113)

Medición de las metas de «Performance Goals» del plan con `Feature012PerformanceBench` (opt-in), sobre PostgreSQL 18 desechable de Testcontainers y datos sintéticos. No se usa la base de desarrollo ni datos reales.

```powershell
cd sarc-bakend; ./mvnw.cmd test "-Dtest=Feature012PerformanceBench" "-Dsarc.qa.performance012=true" "-Dsurefire.failIfNoSpecifiedTests=false"
```

El resultado queda en `sarc-bakend/target/performance012.txt`. La prueba falla si una meta no se cumple.

- **Método:** se hace una llamada de calentamiento y luego se toma el p95 de 20 repeticiones. En la vista previa del histórico cuenta la peor de 3 ejecuciones.
- **Equipo:** el portátil de desarrollo (Windows 11, Docker Desktop).
- **Fecha:** 2026-12-04.
- **Rama:** `012-incidencias-uptime-controles`.

## Datos sintéticos

| Bloque | Volumen |
|---|---|
| Registro unificado | 5.000 tickets de la 010 ya cerrados, sembrados por SQL con episodio e hitos T0 a T4. 5.000 incidencias sin ticket, copiadas de una registrada por la API. |
| Apertura de ticket | 21 incidencias sin ticket del chatbot. Desde la segunda ya hay un ticket abierto del mismo elemento, así que la apertura lleva su motivo. |
| Informe semanal oficial | 300 conectores con 52 semanas del Excel validado (15.600 lecturas). En 85 de ellos hay además capturas de «Últimos 7 días» con semana de referencia (4.420 lecturas), la mitad con el mismo porcentaje. Total: 20.020 lecturas validadas. |

## Resultados (segunda ejecución; la primera dio cifras equivalentes)

| Operación | Meta | Medido | Resultado |
|---|---|---|---|
| Registro, apertura (todos, primera página) | p95 < 1 s | p95 250 ms | Cumple |
| Registro, búsqueda por texto | p95 < 1 s | p95 165 ms | Cumple |
| Registro, solo sin ticket | p95 < 1 s | p95 130 ms | Cumple |
| Registro, última página (400 de 25) | p95 < 1 s | p95 206 ms | Cumple |
| Apertura de ticket desde una incidencia sin ticket | p95 < 0,5 s | p95 229 ms | Cumple |
| Vista previa del histórico, 20.020 lecturas | < 30 s (peor de 3) | 2.236 ms (1.623 y 1.515 ms en las otras dos) | Cumple |
| `GET /uptime/summary`, apertura | p95 < 1,5 s | p95 337 ms | Cumple |
| `GET /uptime/summary`, 52 semanas oficiales | p95 < 1,5 s | p95 1.442 ms (máx. 1.515 ms) | Cumple, con poco margen |
| `GET /uptime/summary`, una semana con el selector | p95 < 1,5 s | p95 130 ms | Cumple |
| `GET /uptime/summary`, semana calendario exacta | p95 < 1,5 s | p95 125 ms | Cumple |

Datos informativos (sin meta):

- **Aplicación del reconocimiento:** 31,4 s con 20.020 lecturas.
  - El libro quedó con 11.180 pares `OFFICIAL` y 8.840 lecturas `IN_REVIEW`. Esas 8.840 son las 4.420 capturas y sus 4.420 filas del Excel, que quedan en revisión por duplicado.
  - Corre fuera de la petición: `202` más el seguimiento de la ejecución.
- **Tablero oficial de las 52 semanas:** `resolvedPeriod.kind = OFFICIAL`, KPI 94,66 % con 11.180 de 16.016 pares conector-semana esperados. Esto confirma que la medición recorre datos reales y no un tablero vacío.

## Observaciones

1. **El tablero con 52 semanas oficiales va justo.**
   - El p95 (1.442 ms) usa el 96 % de la meta, y el máximo de una ronda (1.515 ms) la supera.
   - Se cumple la meta tal como está definida (p95), pero con poco margen. En un servidor más lento o con más conectores podría no cumplirse.
   - Recomendación antes de publicar: perfilar la proyección semanal y el armado de `weeklyOfficial.connectors` para el rango completo, y volver a medir en el servidor de producción con la copia de ensayo (T012).
2. **La aplicación del reconocimiento tarda unos 30 s con 20.000 lecturas.** No afecta al usuario: es asíncrona y la ejecuta un Administrador fuera del horario de captura (§F del quickstart). Conviene avisarlo en el procedimiento de T119.
3. **Las cifras son de una base local.** La medición definitiva sobre el servidor queda para el ensayo con copia (T012), que requiere autorización.
