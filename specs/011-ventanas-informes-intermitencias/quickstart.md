# Guía de validación: Ventanas e informes de intermitencias KIA

**Feature**: `011-ventanas-informes-intermitencias` | **Spec**: [spec.md](spec.md) | **Contratos**: [windows-day-api.md](contracts/windows-day-api.md), [reports.md](contracts/reports.md), [dashboard.md](contracts/dashboard.md) | **Modelo**: [data-model.md](data-model.md)

Esta guía no contiene código de implementación. Describe cómo comprobar la feature de principio a fin con datos sintéticos. Los nombres de las clases de prueba son propuestos y los fija `/speckit-tasks`.

## Datos sintéticos

Todos los identificadores, códigos y nombres son **ficticios** (repositorio público; no se usan códigos ni nombres del Excel operativo real). El Excel `documents/plantillas/Intermitencias 25-11-2026_27-11-2026.xlsx` se usa **solo** como referencia de formato (orden de columnas y horas como fracción del día).

Reloj fijo de las pruebas: corte `2026-11-29T09:23:00-05:00` (`America/Guayaquil`).

| Punto | Código | Nombre | Ventanas (todas en `America/Guayaquil`) |
|-------|--------|--------|------------------------------------------|
| P1 | 910001 | Punto Prueba Uno | Una ventana confirmada el 25: 08:00 a 08:30 |
| P2 | 910002 | Punto Prueba Dos | Siete confirmadas el 25, cada una de 10 min, desde las 06:00 cada hora (06:00, 07:00, … 12:00) |
| P3 | 910003 | Punto Prueba Tres | Doce confirmadas el 25, cada una de 5 min, desde las 05:00 cada 30 min |
| P4 | 910004 | Punto Prueba Cuatro | Confirmada del 25 23:50 al 26 00:20 (caso base: 10 + 20 min) |
| P5 | 910005 | Punto Prueba Cinco | Confirmada del 25 23:00 al 26 00:00 (termina exactamente a medianoche); confirmada del 26 00:00 al 26 00:15 (empieza exactamente a medianoche) |
| P6 | 910006 | Punto Prueba Seis | Confirmada del 24 22:00 al 27 02:00 (120, 1.440, 1.440 y 120 min repartidos en los días 24, 25, 26 y 27) |
| P7 | 910007 | Punto Prueba Siete | Abierta desde el 27 18:00 hasta el corte (varios días) |
| P8 | 910008 | Punto Prueba Ocho | El 25: una confirmada (09:00 a 09:20), una «Por revisar» (13:00 a 17:30), una «Prueba» (18:00 a 18:10) y una «Anulada» (19:00 a 19:05) |
| P9 | 910009 | Punto Prueba Nueve | Una confirmada con un comentario propio «Comentario de prueba» y otra «Por revisar» con un comentario distinto (solo editores lo ven) |
| P10 a P60 | 910010 a 910060 | Punto Prueba N | Una confirmada de 5 min el 25, para generar más de tres páginas de grupos con `size = 10` |
| P61 | 910061 | Punto Prueba Sesenta y Uno | Punto **desactivado**. Una confirmada el 26: 10:00 a 10:15 |
| P62 | 910062 | Punto Prueba Sesenta y Dos | Punto **eliminado lógicamente**; la ventana conserva la etiqueta del hecho «Etiqueta histórica P62». Una confirmada el 26: 11:00 a 11:10 |
| P63 | sin código | Punto Prueba Repetido | LIBRE **sin código**, con el mismo nombre que P64. Una confirmada el 26: 12:00 a 12:05 |
| P64 | 910064 | Punto Prueba Repetido | El 26: una confirmada de 08:00 a 08:30 y una «Anulada» de 08:10 a 08:20 que se **solapa** con ella |
| P65 | 910065 | Punto Prueba Sesenta y Cinco | El 26: una confirmada de 09:00 a 09:10 con comentario «Comentario de prueba» y una confirmada de 10:00 a 10:10 **sin comentario** |
| P66 | 910066 | Punto Prueba Sesenta y Seis | El 26: doce confirmadas de 5 min desde las 05:00 cada 30 min, cada una con un comentario **distinto de 500 caracteres** («Texto sintético de prueba n …» repetido hasta 500) |
| P67 | 910067 | Punto Prueba Sesenta y Siete | Punto **renombrado después del hecho** (D12): la ventana conserva la etiqueta del hecho «Nombre anterior P67» y el inventario tiene hoy el nombre de esta tabla. Una confirmada el 26: 07:00 a 07:20 |
| P68 | 910068 | Punto Prueba Sesenta y Ocho | El 26, **solo estados no confirmados**: una «Por revisar» de 14:00 a 14:30 y una «Prueba» de 15:00 a 15:05 |

Los puntos P61 a P68 solo tienen ventanas el 26, así que no cambian los resultados de Q1, Q5 ni Q7 sobre el 25.

Roles de prueba: Administrador, Analista, Gerente, Supervisor, Asistente, y combinaciones (por ejemplo Gerente + Analista; Gerente + Supervisor).

## Comandos del repositorio

Backend (`sarc-bakend/`):

```powershell
./mvnw.cmd test
./mvnw.cmd test "-Dtest=WindowDay*Test"
./mvnw.cmd test "-Dtest=OpenApiContractTest" "-Dopenapi.update=true"
```

Frontend (`sarc-frontend/`):

```powershell
npm run api:types
npm test -- --watch=false
npm run lint
npm run format:check
npm run build
```

Las pruebas con Testcontainers requieren Docker. Al terminar una prueba manual local, cerrar los puertos de desarrollo (8080, 4200 y 5432).

## Escenarios

Cada escenario enlaza con los requisitos y criterios de éxito de la spec.

### Q1. Grupos con 1, 7 y 12 ventanas — FR-001 a FR-004, SC-001

1. Consultar el 25 con un rol editor.
2. **Esperado**: P1 una fila con 1 par; P2 una fila con 7 pares «Inicio 1 / Fin 1» a «Inicio 7 / Fin 7» en orden cronológico; P3 una fila con 12 pares. Ninguna ventana oculta. `pairCount` de la página = 12.
3. Totales confirmados: P1 = 0:30 (30 min), P2 = 1:10 (70 min), P3 = 1:00 (60 min).
4. Consultar el 26 con un editor. **Esperado**: P61 (desactivado) aparece con su nombre actual y su código; P62 (eliminado lógicamente) aparece con su nombre y su código registrados («Punto Prueba Sesenta y Dos», 910062), sin romper la fila, porque el inventario resuelve también los puntos `DELETED` (`KiaPointDirectoryService.findByIds`); la etiqueta «Etiqueta histórica P62» solo se ve en el detalle; P67 aparece con su nombre actual «Punto Prueba Sesenta y Siete» y su detalle muestra la etiqueta del hecho «Nombre anterior P67» (US1-3, D12); las dos filas de «Punto Prueba Repetido» salen primero P64 (910064) y luego P63 (sin código, al final por FR-005) (Edge Cases, FR-005).

### Q2. Medianoche — FR-013, FR-014, FR-017, SC-002

Con P4 y roles de cualquier tipo:

| Filtro | Esperado |
|--------|----------|
| Días 25 y 26 | Fila del 25 con un tramo de 23:50 a 24:00 (10 min, «Continúa al día siguiente») y fila del 26 con un tramo de 00:00 a 00:20 (20 min, «Viene del día anterior») |
| Solo el 26 | Solo la fila del 26, con 20 min |
| Solo el 25 | Solo la fila del 25, con 10 min |

El detalle de la ventana muestra inicio real `25 23:50` y fin real `26 00:20`, duración 30 min y sus dos tramos.

### Q3. Límites exactos y varios días — FR-013 a FR-016

- **P5**: el 25 un tramo de 23:00 a 24:00 (60 min, sin marca «continúa» porque la ventana termina exactamente a las 24:00) y **ningún** tramo de 0 min el 26 por esa ventana. El 26 aparece solo el tramo de 00:00 a 00:15 (15 min, sin marca «viene del día anterior»).
- **P6**: cuatro tramos: 24 (22:00 a 24:00, 120 min), 25 (00:00 a 24:00, 1.440 min), 26 (00:00 a 24:00, 1.440 min) y 27 (00:00 a 02:00, 120 min). Suma = 3.120 min = duración total. Filtrando solo el 26: un tramo de 1.440 min.
- **P7** (abierta, varios días): tramos del 27 (18:00 a 24:00), del 28 (00:00 a 24:00) y del 29 (00:00 al corte, 09:23), este último con «Cierre pendiente» y minutos provisionales. Ninguno suma al total confirmado.

- **P7 con el filtro del 27 al 28** (el día del corte, 29, queda fuera): el último tramo visible es el del 28, de 00:00 a 24:00, con «Continúa al día siguiente» y minutos provisionales, y **sin** «Cierre pendiente» (US2-7, Edge Cases).

### Q4. Estados mixtos — FR-018, FR-029 a FR-031, SC-006

- Como editor, P8 el 25 muestra los cuatro pares, cada uno con su estado en texto («Confirmada», «Por revisar», «Prueba», «Anulada»). **Total inactivo confirmado = 20 min** (solo la confirmada).
- Como Gerente (sin Administrador ni Analista) o con Gerente + Supervisor + Asistente: P8 muestra **solo** el par confirmado y el total 20 min; sin selector de estados; pedir `states=REVIEW` por acceso directo devuelve solo confirmadas.
- P9: el editor ve ambos comentarios (con el número de par); el Gerente ve solo el de la confirmada (spec Q1).
- P64 el 26, editor sin estados elegidos: dos pares, la confirmada (08:00 a 08:30) y la «Anulada» solapada (08:10 a 08:20), en ese orden por inicio. Total confirmado = 30 min. Con `states=CONFIRMED` o como Gerente: solo el par confirmado (FR-006, US3-3, Edge Cases).
- P68 el 26, editor: una fila con dos pares («Por revisar» y «Prueba», cada uno con su estado en texto) y **total confirmado 0:00 (0 min)**. Como Gerente: P68 no tiene fila el 26 (Edge Cases: grupo sin tramos confirmados y grupo sin ventanas visibles).
- P65 el 26: como las dos ventanas no tienen el mismo comentario, la fila muestra «Par 1: Comentario de prueba» y el par 2 no aporta texto; no se muestra como comentario común (FR-023).

### Q5. Más de tres páginas — FR-007, SC-004

Con `size = 10`, filtrar el 25: el conjunto tiene más de 30 grupos.

1. Recorrer páginas 0, 1, 2, 3, … y concatenar `rows`.
2. **Esperado**: cada grupo aparece completo y una sola vez; ninguno partido entre páginas; `totalGroups` coincide con el número de grupos concatenados; orden estable por fecha, nombre, código; P3 (12 pares) y P2 (7) nunca quedan repartidos.
3. Con el reloj fijo, descargar el Excel desde la página 0 y desde la última: los dos archivos tienen los mismos tramos y totales y contienen todos los grupos del filtro. Solo difieren el identificador, la hora de emisión y la huella (SC-004).

### Q6. Matriz de permisos — FR-029 a FR-032, SC-006

| Rol | Estados en vista | Estados en informe | Comentario de no confirmadas | Informe archivado `WITH_OPERATIONS` reabierto |
|-----|------------------|--------------------|------------------------------|------------------------------------------------|
| Administrador | Todos | Los que elija | Sí | Sí |
| Analista | Todos | Los que elija | Sí | Sí |
| Gerente | Solo confirmadas | Solo confirmadas | No | Bloqueado, con opción de emitir uno nuevo |
| Supervisor | Solo confirmadas | Solo confirmadas | No | Bloqueado |
| Asistente | Solo confirmadas | Solo confirmadas | No | Bloqueado |
| Gerente + Analista | Todos | Los que elija | Sí | Sí |
| Gerente + Supervisor + Asistente | Solo confirmadas | Solo confirmadas | No | Bloqueado |

Comprobar además: acceso directo a `GET /windows/daily/report` con `states=REVIEW` por un Gerente devuelve un informe solo de confirmadas; el detalle `GET /windows/{id}` de una ventana no confirmada devuelve 404 a un Gerente; retirar el rol Analista a una persona y volver a pedir el informe archivado `WITH_OPERATIONS` lo bloquea en la siguiente petición.

### Q7. PDF con bloques de continuación — FR-026, SC-009

1. Emitir el PDF del 25 con editor. El máximo es 12 (P3).
2. **Esperado**: es apaisado y con presentación corporativa. Si 12 pares no caben a 6 pt, hay un bloque 1 con los pares `1..cap` y bloques de «Continuación: pares a a b» con numeración consecutiva (si `cap = 6`: pares 1 a 6 y 7 a 12). En cada bloque se repiten los encabezados y fecha, código y nombre; el comentario de la fila solo aparece en el bloque 1. Cada par «Inicio n / Fin n» aparece en una misma fila. El total confirmado de P3 aparece una sola vez, en el último bloque; en el bloque 1 dice «continúa». Ningún texto del cuerpo baja de 6 pt.
3. Las filas con 7 pares (P2) aparecen en el bloque de continuación solo si `cap < 7`.
4. Contar en el texto extraído que están **todas** las ventanas del conjunto autorizado.
5. Emitir también un PDF solo del P1 (1 par): sin bloques de continuación.
6. Emitir el PDF del 26 solo con P66. **Esperado**: los doce comentarios de 500 caracteres aparecen completos, con «Par n:» delante de cada uno. Si la fila supera una página completa, se parte entre páginas: las 24 horas de inicio y fin quedan en la primera parte, la siguiente página repite el encabezado de columnas y solo continúa el texto de la celda de identificación, rotulado «(continúa: 26/11/2026 · 910066 · Punto Prueba Sesenta y Seis)». Si los doce pares no caben en un bloque, los doce comentarios aparecen una sola vez, en el bloque 1. No se pierde texto (contracts/reports.md, paso 6; FR-021, FR-023).

### Q8. Excel: pares ampliables, horas numéricas, encabezados fijos — FR-025, SC-001

1. Emitir el Excel del 25 con editor y abrirlo con POI en la prueba.
2. **Esperado**: la hoja «Ventanas» tiene exactamente 12 pares de columnas (Inicio 1/Fin 1/Estado 1/Límite 1 … Inicio 12/Fin 12/Estado 12/Límite 12), luego «Total inactivo confirmado (h:mm)» y «Minutos confirmados». Panel congelado debajo de la fila de encabezados y después de la tercera columna.
3. Celdas: la fecha es de tipo fecha con `dd/mm/yyyy`; las horas son números con formato `[hh]:mm`: `00:00` es 0 y `24:00` es 1 (se lee «24:00», distinto de «00:00»); el total confirmado es número con `[h]:mm`; el valor de los minutos es entero. Una fórmula de suma sobre «Minutos confirmados» da el total del informe.
4. Excel del 26: la celda «Comentario» de P66 contiene los doce comentarios completos (unos 6.000 caracteres, dentro del límite de 32.767 de una celda), y la de P65 solo «Par 1: Comentario de prueba».
5. P7 (abierta): «Fin n» vacío, «Estado n» = «Abierta», «Límite n» = «Cierre pendiente (provisional h:mm)».
6. Verificación ya realizada en el diseño: con el POI del proyecto, `[h]:mm` muestra `1.0` como `24:00` y `0.0` como `0:00`, y `createFreezePane(3, 1)` fija 3 columnas y 1 fila (research R8). Esta prueba lo repite sobre el libro real con el generador ampliado.

### Q9. Paridad vista y PDF — FR-028, SC-003

Con el mismo filtro, permisos y reloj fijo, concatenar las páginas de la vista y comparar con el texto del PDF: mismos tramos (día, cargador, inicio, fin, minutos, estado, límites) en el mismo orden, mismos totales por fila y total global. Repetir para un editor y para un Gerente.

### Q10. Paridad vista y Excel; datos que cambian — FR-028, SC-003

1. Igual que Q9 contra las celdas del Excel (se convierten las fracciones de día a minutos para comparar).
2. **Datos que cambian**: emitir el informe, registrar o anular una ventana, y volver a leer la vista. La vista cambia; el informe emitido **no** cambia (misma huella). Emitir otro informe: refleja el cambio y lleva otro corte.

### Q11. Tope de 50.000 y conjunto vacío — FR-028, US3-9, US3-10

- Con un `WindowRepository` simulado que devuelve un conteo de 50.001 ventanas distintas: 422 `REPORT_TOO_LARGE`, sin leer entidades, sin generar y sin archivar (la tabla `report_issued` no gana filas). Con 50.000 exactos: se genera.
- Una ventana que produce muchos tramos (P6, P7) cuenta como **una** ventana para el tope.
- Un filtro sin filas (por ejemplo un día sin ventanas): 422 `REPORT_NO_DATA` y nada archivado; en la vista, los botones se deshabilitan o el estado vacío lo explica.

### Q12. Ausencia de «Días-equipo» — FR-033, FR-034, SC-007

1. Emitir PDF y Excel del **Tablero** (`GET /api/v1/intermittency/report`, informe `INTERMITTENCY`) y PDF y Excel de **Ventanas** (`INTERMITTENCY_WINDOWS`).
2. Extraer todo el texto del PDF (resumen ejecutivo, tarjetas, tablas, notas) y todas las celdas del Excel (todas las hojas).
3. **Esperado**: ninguna coincidencia, sin distinguir mayúsculas ni tildes, con `días-equipo`, `día-equipo` ni `dia equipo`.
4. El resumen ejecutivo del informe del Tablero es una frase completa: «Durante el período se registraron N cargadores afectados, con M ventanas completas y H de tiempo fuera de línea confirmado. …».
5. `GET /summary` no devuelve `official.pointDays` y el Tablero muestra exactamente cinco indicadores para cada rol.

### Q13. Integridad de lo ya emitido — FR-036, SC-007

1. Antes de aplicar el cambio, o con un archivo sintético que lo simule, archivar un informe del Tablero que contenga «Días-equipo».
2. Tras el cambio, descargarlo desde «Informes emitidos».
3. **Esperado**: bytes idénticos al archivado y SHA-256 igual al guardado en `report_issued`; ninguna regeneración. Si se altera la copia, la descarga se rechaza (`ISSUED_REPORT_COPY_MISMATCH`).

### Q14. Paridad de los cinco indicadores — FR-035, FR-038, SC-008

Con el mismo conjunto de datos y corte, comparar `minutes`, `affectedPoints`, `windows`, `recurrentPoints` y `averageMinutes` de `GET /summary`, el Top 10 y «Días afectados» antes y después de la feature. **Esperado**: idénticos. Las pruebas de `IntermittencyCalculatorTest` se actualizan solo para retirar `pointDays`.

### Q15. Tarjetas del Tablero y regresión — FR-037, FR-039, SC-008

En el navegador, a 360, 390, 768, 1024 y 1440 px, en tema claro y oscuro, con un rol de cada tipo:

1. Cinco tarjetas; ninguna «Días-equipo».
2. La cuadrícula se redistribuye (más columnas con más espacio) sin desbordamiento horizontal.
3. «0:00 h» o «1.234 min» no se parten entre la cifra y su unidad.
4. Las etiquetas «Tiempo confirmado fuera de línea», «Equipos recurrentes (3 o más días)», etc., se leen completas.
5. Regresión: Consumo, Uptime, Inventario e Incidencias se ven igual a 360 y 1440 px en ambos temas; `git diff` no toca `sarc-frontend/src/app/shared/ui/_dashboard.scss`.

### Q16. Vista Ventanas: identificación, teclado y estados — FR-004, FR-008, FR-009, FR-012

1. En escritorio, con 12 pares y la ventana a 1024 px, desplazar horizontalmente: Fecha, Código y Nombre quedan visibles en todo momento.
2. Teclado: Tab llega a la región de la tabla (se puede desplazar con flechas) y a cada hora como botón; Enter abre el detalle; el foco se ve en ambos temas. Cada botón tiene nombre accesible completo.
3. Los estados no confirmados se leen como texto, no solo como color (probar en escala de grises).
4. A 360 y 390 px: una tarjeta por fecha y cargador con su comentario autorizado, su lista de pares, estado y total.
5. En escritorio, P9 y P65 muestran la columna Comentario después de Nombre, no fija, con el texto completo y «Par n:» cuando difiere; un Gerente no ve el comentario de la ventana «Por revisar» de P9 (FR-002, FR-023).
6. Estados de carga, vacío y error en español con «Reintentar ahora».
7. La vista muestra la fecha y hora del corte (FR-010).
8. Verificación automática con AXE sin violaciones (008 FR-049).

### Q17. Validación previa a la publicación (Feature 007) — FR-040, FR-042

1. Backend: `./mvnw.cmd test` completo en verde, con `OpenApiContractTest` **sin** actualizar (el contrato versionado ya refleja los cambios).
2. Frontend: `npm run api:types` sin cambios pendientes, `npm test -- --watch=false`, `npm run lint`, `npm run format:check`, `npm run build` y presupuesto de tamaño sin superar los límites vigentes.
3. CI: migraciones inmutables sin cambios (no hay migración nueva, V001 a V022 intactas), dependencias, secretos y scripts de despliegue.
4. Versión candidata y publicación aprobada según `docs/operacion/version-candidata.md` y `publicar.md`. `schemaChanges` debe ser `false`.
5. Restauración: los datos de ventanas siguen cubiertos por el ensayo de la 008 (FR-051); esta feature no añade datos persistidos.
6. Revisión en navegador de Ventanas y Tablero con datos sintéticos (Q15 y Q16).

## Matriz de trazabilidad

| Escenario | Historias | FR | SC |
|-----------|-----------|----|----|
| Q1 | US1 | FR-001 a FR-005 (puntos desactivado, eliminado, renombrado y sin código) | SC-001 |
| Q2, Q3 | US2 | FR-013 a FR-019 (abierta con filtro antes del corte) | SC-002 |
| Q4 | US2, US3, US7 | FR-006, FR-018, FR-023, FR-029 a FR-031 (anulada solapada, comentario por par, fila sin confirmadas) | SC-006 |
| Q5 | US1, US3 | FR-007, FR-021 | SC-004 |
| Q6 | US7 | FR-027, FR-029 a FR-032 | SC-006 |
| Q7 | US5 | FR-021, FR-023, FR-026 (fila más alta que una página) | SC-009 |
| Q8 | US4 | FR-023, FR-025 | SC-001 |
| Q9, Q10 | US2, US3 | FR-019, FR-028 | SC-003 |
| Q11 | US3 | FR-028 | SC-004 |
| Q12 | US6 | FR-033, FR-034 | SC-007 |
| Q13 | US6 | FR-036 | SC-007 |
| Q14 | US6 | FR-035, FR-038 | SC-008 |
| Q15 | US6 | FR-037, FR-039 | SC-008 |
| Q16 | US1 | FR-002, FR-004, FR-008 a FR-012, FR-023 | SC-005 |
| Q17 | — | FR-040 a FR-042 | SC-010 |
