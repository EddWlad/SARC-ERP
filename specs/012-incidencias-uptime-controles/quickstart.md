# Quickstart: validación de la Feature 012

**Feature**: `012-incidencias-uptime-controles` | **Plan**: [plan.md](plan.md) | **Contratos**: [contracts/](contracts/) | **Datos**: [data-model.md](data-model.md)

Guía para comprobar la feature de punta a punta cuando esté implementada. En la etapa de plan no se ejecuta nada de esto. Las operaciones en producción (§F) quedan para la publicación y requieren autorización.

## Requisitos previos

- Java 25, la versión de Node que usa CI (`.github/workflows/ci.yml`), Docker para Testcontainers (PostgreSQL 18).
- Base de desarrollo de `compose` sin cambios: **las migraciones nuevas se ensayan solo en un PostgreSQL desechable**, nunca en la base de `compose`.
- Cloudinary: las pruebas de evidencia usan una carpeta propia de ensayo (la cuenta es compartida con otra aplicación).
- La numeración de tickets en desarrollo se configura en el ambiente «Desarrollo» del sandbox; ningún número inicial de producción entra al repositorio.
- Al terminar cada sesión de pruebas propia: detener 8080, 4200 y 5432.

## Puertas automáticas

```powershell
cd sarc-bakend; ./mvnw.cmd test
```

```powershell
cd sarc-bakend; ./mvnw.cmd test "-Dtest=OpenApiContractTest" "-Dopenapi.update=true"
```

```powershell
cd sarc-frontend; npm run api:types
```

```powershell
cd sarc-frontend; npm test -- --watch=false
```

```powershell
cd sarc-frontend; npm run lint; npm run format:check; npm run build
```

Resultado esperado: todo en verde; `OpenApiContractTest` sin cambios pendientes después de regenerar tipos; presupuesto del bundle inicial ≤ 500 kB.

---

## A. Incidencias con ticket opcional

Datos: sandbox con ESTACIÓN 1 (KIA, dos puestos), un equipo Wallbox con un conector, un chatbot y un elemento del sitio; numeración de desarrollo configurada en 100.

| # | Escenario | Pasos | Resultado esperado | Ref. |
|---|-----------|-------|--------------------|------|
| A1 | ESTACIÓN 1 puesto 2 | «Registrar incidencia» → «Sin ticket» → ESTACIÓN 1, puesto 2, «Conector atascado», origen Chatbot, aviso 09:12, «Resuelta», acción «Liberación remota con indicaciones de Enerlink por chat», confirmación «El usuario retiró el conector», solución 09:25 | Fila «Sin ticket · Resuelta» en «Registro»; numeración sigue en 100; auditoría `TICKETLESS_REGISTERED` | US1-1, FR-104, FR-106 |
| A2 | Wallbox | Igual con «No se puede detener la carga», «Detención remota desde Wallbox», confirmación «Liberación confirmada en la plataforma» | Igual que A1 | US1-2 |
| A3 | Falsa alarma | «Sin ticket» → «Sin acción requerida», motivo «Falsa alarma: el cliente reintentó y cargó» | Sin campos de acción ni hora de solución; estado «Sin ticket · Sin acción requerida» | US1 2a |
| A4 | Cualquier tipo y clase | Registrar sin ticket una falla de chatbot (parcial) y una barrera vehicular | Se guardan con su clase y tipo; los tipos no admitidos por la clase se rechazan igual que en 010 | FR-103a |
| A5 | Elección explícita | Abrir el diálogo | Ninguna opción marcada; «Guardar» deshabilitado hasta elegir | FR-102, Q5 |
| A6 | Validaciones | Aviso futuro; solución antes del aviso; «Resuelta» sin confirmación | 422 con el campo señalado; lo digitado se conserva | FR-105 |
| A7 | Ticket abierto del mismo elemento | Con TICKET-100 abierto en ESTACIÓN 1, registrar sin ticket | Aviso con enlace al ticket; exige motivo para continuar | FR-107 |
| A8 | Sin numeración | Quitar la numeración en el sandbox; registrar sin ticket | Se guarda; «Abrir ticket» desde ella devuelve 409 de numeración sin consumir nada | FR-106 |
| A9 | Abrir ticket después | Desde A1, «Abrir ticket» | TICKET-100 (o el siguiente) con el mismo elemento, tipo, origen y descripción; T0 = 09:12 con motivo automático; cronología con «Gestión previa sin ticket» (autor y hora original); evidencias visibles; el Registro muestra una sola fila con el número | FR-111, FR-112, SC-103 |
| A10 | Reintento | Repetir la solicitud de A9 con el mismo `clientRequestId` | 200 con el mismo ticket; numeración avanzó una vez | R4 |
| A11 | Concurrencia | Dos solicitudes simultáneas con `clientRequestId` distintos (prueba de integración con dos hilos y una barrera) | Una 201 y otra 409 `TICKETLESS_ALREADY_CONVERTED`; un solo ticket; numeración +1 | FR-113 |
| A12 | Anulada | Anular A2 y pedir «Abrir ticket» | 409 `TICKETLESS_NOT_EDITABLE`; Gerente no ve la fila | FR-113, FR-109 |
| A13 | Corrección | Corregir la hora del aviso de A3 con justificación; otro usuario corrige con versión vieja | Historia con valor anterior y nuevo; el segundo recibe 409 de versión | FR-114 |
| A14 | Registro | Filtros Todas / Con ticket / Sin ticket, búsqueda «Wallbox», filtro de prioridad, orden por número, página 2 | Totales exactos; con prioridad solo tickets y aviso; sin ticket al final al ordenar por número | FR-108–FR-110 |
| A15 | Control de tickets | Abrir «Control» | Solo tickets; sin cambios respecto de 010 | FR-115 |
| A16 | Conteos | Período del 1 al 30 de noviembre con A1–A4 (uno anulado, uno convertido) | Tablero, PDF y Excel: «Incidencias sin ticket: 3» (2 Resueltas, 1 Sin acción requerida) según el estado al corte; indicadores de tickets iguales a los de un período sin ellas; hoja «Sin ticket» con 3 filas | FR-116–FR-118, SC-104, US6 |
| A17 | Permisos | Gerente, Supervisor y Asistente: registrar, corregir, anular y abrir ticket por API directa | 403; consulta y descarga correctas | FR-119 |

Medición manual con una persona (T120): SC-101 (menos de 90 s por registro), con cronómetro, cinco repeticiones. El resultado va a `evidencias/sesion-cronometrada.md`.

---

## B. Informe semanal oficial y reconocimiento del histórico

### B1. Conjunto de prueba

Fixture de Testcontainers (`WeeklyOfficialFixture`), con semanas cerradas al 30-11-2026:

| Conector | Semana | Lectura | Esperado |
|----------|--------|---------|----------|
| C1 | 16-11-2026 a 22-11-2026 | Excel semanal validado, 97,50 % | `OFFICIAL` (semana histórica que pasa a oficial, US4-1) |
| C2 | 16-11 | Captura 7 días validada, `reference_week` 16-11, fin 23-11 08:00:00 | `OFFICIAL` |
| C3 | 16-11 | Excel 95,00 % + captura 95,00 % | `IN_REVIEW/DUPLICATE`, mismo porcentaje |
| C4 | 16-11 | Excel 90,00 % + captura 91,00 % | `IN_REVIEW/DUPLICATE`, porcentajes distintos |
| C5 | 16-11 | Dos capturas 93,00 % + Excel 93,00 % | lote por vía `CAPTURE` deja dos: sigue en revisión |
| C6 | — | Captura 7 días validada sin semana | `IN_REVIEW/NO_REFERENCE_WEEK` |
| C7 | 16-11 | Captura con fin 01-12 (9 días después) | `IN_REVIEW/INCOHERENT_WEEK` |
| C8 | 16-11 | Excel pendiente de validar | `NOT_ELIGIBLE/NOT_VALIDATED` |
| C9 | 23-11 | Solo captura 24 h validada | no entra al informe semanal (sigue PROVISIONAL) |

### B2. Simulación sobre una copia aislada

1. Restaurar la copia cifrada más reciente en un PostgreSQL 18 desechable (sin red, sin puertos publicados, rol sin superusuario), con el procedimiento del ensayo de V021 (quickstart de 010, T009). La clave y la copia se usan desde su ubicación local, sin imprimirlas.
2. Arrancar la versión candidata contra esa base. Flyway aplica V024 y V025 (la V023 de Enerlink ya está en producción).
3. Antes: guardar los conteos por tabla y la huella `measurementsChecksum` de `GET /weekly-official/recognition/preview`, y las huellas de los informes archivados de Uptime.
4. `GET …/preview` para todo el histórico: guardar `byWeek`, `byReason`, `marginHistogram` y `marginSensitivity` como evidencia en `evidencias/reconocimiento/preview-<fecha>.json`.
5. `POST …/recognition` con una `Idempotency-Key`; interrumpir el proceso a mitad (detener el contenedor de la aplicación) y luego `POST …/{runId}/retry`.
6. Después: la ejecución está `COMPLETED`, `afterChecksum = beforeChecksum`, los conteos de `upt_measurement*` y las huellas de los informes archivados son iguales; el libro tiene una fila por lectura evaluada, sin duplicados tras el reintento.
7. `POST …/{runId}/revoke`: el tablero vuelve a la presentación de 006; las mediciones siguen iguales.
8. Volver a aplicar con una `Idempotency-Key` nueva: se crea otra ejecución que termina `COMPLETED` con las mismas cifras que la primera; el libro conserva las filas de la revocada y agrega las nuevas sin conflicto. Mientras una ejecución está `INTERRUPTED` o `FAILED`, otra clave recibe 409 `UPTIME_RECOGNITION_ALREADY_ACTIVE`. Validar una lectura con la ejecución en curso la deja `FAILED` con `CHECKSUM_CHANGED`; su `retry` da 409 `UPTIME_RECOGNITION_RETRY_NOT_ALLOWED`, y revocar y volver a aplicar termina `COMPLETED`.
9. Destruir el entorno.

Resultado esperado: SC-105, SC-106, SC-107 y FR-126 demostrados con evidencia.

### B3. Efecto del margen de 7 días

En la salida de B2.4, `marginSensitivity` da cuántas capturas serían oficiales con margen de 3, 7 y 10 días, y `marginHistogram` su distribución. Criterio para confirmar FR-120.6 en la revisión humana: si 7 días deja fuera menos del 1 % de las capturas con horario y ninguna de ellas es una semana operativamente válida, se mantiene; si no, se lleva la cifra a la revisión antes de publicar (sin cambiar el plan).

### B4. Revisión de duplicados

| Paso | Esperado |
|------|----------|
| Lote con C3 y C5, vía `REPORT_FILE`, una justificación | C3 oficial con el Excel; C5 oficial con el Excel (una sola candidata de esa vía); misma justificación y `decisionBatchId` en ambas decisiones |
| Lote con C5, vía `CAPTURE` | C5 vuelve en `keptInReview` con `ROUTE_NOT_UNIQUE` |
| Lote que incluye C4 | C4 en `rejected` con `PERCENT_DIFFERS`; requiere decisión individual |
| Registrar una corrección de la lectura elegida de C3, sin validarla | C3 sigue oficial con la versión validada anterior y la misma decisión (005 FR-021) |
| Validar esa corrección | C3 vuelve a `IN_REVIEW` (revisión validada distinta de la instantánea) |
| Comprobación global | Ningún par `IN_REVIEW`, `PENDING`, observado o excluido aparece en `weeklyOfficial.kpi.pairs` ni en el Excel |

### B5. Cifras y tendencia

| Caso | Esperado | Ref. |
|------|----------|------|
| Semana 1 con C1 = 100 y C2 = 90; semana 2 con C1 = 50 | rango = 80,00 %, no 72,50 % | FR-131, Q4 |
| Lectura con estados y sin porcentaje | procedencia «Calculado con los cuatro estados entregados por Enerlink» | FR-131 |
| Un solo informe oficial en el alcance | gráfica con un punto visible, con valor, semana y método, a 360 y 1440 px, claro y oscuro | US3-5, SC-110 |
| Dos métodos | dos gráficas; ninguna cifra combinada | FR-130, FR-132 |
| Apertura | semana más reciente con cifra oficial | FR-134 |
| Rótulos | sin PROVISIONAL en lo reconocido; 24 h y 30 días siguen PROVISIONAL | FR-129 |
| Lectura con una persona (T120) | identifica en menos de 10 s si una cifra es «Informe semanal oficial», semana calendario exacta o provisional, y su método, en cinco cifras distintas | SC-108 |

### B6. Coherencia tablero, PDF y Excel

Con B1 cargado y el mismo corte: la prueba de integración `Feature012UptimeCoherenceTest` (T056) compara las cifras, rótulos, método, semanas, horas de Enerlink, cobertura y estados del tablero con el texto del PDF y las celdas del Excel [FR-135].

### B7. Captura de 24 horas

Capturar C1 con «Últimas 24 horas», Desde 29-11-2026 08:15:00 y Hasta 30-11-2026 08:15:00: la lectura conserva el intervalo con segundos, rótulo PROVISIONAL y no aparece en la serie semanal [US3-7, FR-136, SC-111].

### B8. Captura del informe semanal

- Tipo «Informe semanal oficial», semana elegida en el selector (incluida una semana sin lecturas), con y sin horario real: se guarda como `KNOWN_RANGE` con semana o como `REFERENCE_WEEK` con «Horario real no informado» [FR-127, FR-128].
- «Guardar y siguiente» no arrastra valores.

---

## C. Cero por ciento y semanas sin medición

Conector C10, cinco semanas desde el 26-10-2026:

| Semana | Captura | Esperado en tablero, gráfica, PDF y Excel |
|--------|---------|------------------------------------------|
| 1 | 98 % | 98,00 % |
| 2 | «Semana completa fuera de línea»: 0 % y Fuera de línea 10.080 min | 0,00 %; validable sin observaciones |
| 3 | Igual que la 2 | 0,00 %; no se marca duplicado de la 2 |
| 4 | nada | «Sin medición» (hueco rotulado, nunca 0 ni celda vacía) |
| 5 | 95 % | 95,00 % |

Casos adicionales:

| Caso | Esperado | Ref. |
|------|----------|------|
| Semana parcial desde el miércoles: Fuera de línea 7.200 min, resto proporcional | porcentaje calculado con esos tiempos, sin forzar 0 | FR-144 |
| Solo porcentaje 0 %, «Enerlink solo informó el porcentaje» | estados «No informado»; ningún minuto completado; validable | FR-145 |
| 0 % con Disponible 12 h | error bajo Disponible: «Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h»; resto conservado | FR-146 |
| Fuera de línea 10.080 con 40 % | error bajo el porcentaje con el valor esperado 0 % | FR-146 |
| Suma de estados distinta de la duración | observación vigente de 005 con el campo señalado | FR-146 |

Trazado completo: la prueba `ZeroPercentTraceTest` recorre Captura → validación → `WeeklyOfficialCalculator` → `TrendPoint` → PDF/Excel para las semanas 2–4 [SC-109].

---

## D. Selectores, filtros y campos

1. Tablero de Uptime, «Últimos 7 días»: selector compacto con la semana más reciente seleccionada; cambiar de semana en dos acciones con puntero y con teclado; a 360 px cabe sin desplazamiento horizontal [SC-112].
2. Cambiar la red: la lista muestra solo semanas con datos de esa red; si la semana elegida desaparece, se selecciona la más reciente y se anuncia.
3. Filtro sin datos: selector deshabilitado con «No hay semanas con datos para estos filtros».
4. Captura: la lista incluye semanas cerradas sin lecturas; «Otra semana…» solo permite lunes de semanas cerradas.
5. «Personalizado» es el único que muestra el calendario de rango; límite de 366 días.
6. Cada chip aplica su período al pulsarlo, se ve seleccionado y un lector de pantalla lo anuncia [FR-153].
7. Matriz de [contracts/ui-controls.md §11](contracts/ui-controls.md) sobre las 63 pantallas del inventario más las nuevas, a 1440, 1024, 768, 390 y 360 px, claro y oscuro, con teclado; axe-core sin violaciones; auditoría `impeccable`. Evidencia en `evidencias/controles/` [SC-113].

---

## E. Regresión, permisos y rendimiento

| Comprobación | Cómo | Esperado |
|--------------|------|----------|
| Regresión de negocio | `Feature012RegressionBaseline`: Consumo, Inventario, Intermitencias, Uptime (semana exacta y provisionales), Incidencias 010, Informes y Usuarios antes y después de los cambios | mismos resultados [SC-114, FR-167] |
| Pruebas de 010 | suite de `modules/incident` sin cambiar valores esperados | verde [FR-117] |
| Seguridad | `IncidentSecurityTest` y `UptimeSecurityTest` ampliadas con los endpoints nuevos y los seis conjuntos de roles; sin sesión 401, sin CSRF 403 | matriz completa [FR-119, FR-137] |
| Arquitectura | ArchUnit: dominio sin Spring; `WeeklyOfficialPolicy` y `TicketlessIncident` en dominio | verde |
| Rendimiento | `Feature012PerformanceBench` (Testcontainers), tras una llamada de calentamiento, p95 de 20 repeticiones: Registro con 5.000 + 5.000 filas p95 < 1 s; `summary` de Uptime con 52 semanas y 300 conectores p95 < 1,5 s; apertura de ticket p95 < 0,5 s; preview del histórico con 20.000 lecturas < 30 s en la peor de 3 ejecuciones | dentro de límites |
| Migraciones | Flyway en Testcontainers desde cero y sobre una copia restaurada (B2) | V024 y V025 aplican sin tocar datos existentes |

---

## F. Antes de publicar (referencia; no se ejecuta en esta etapa)

1. Ensayo de V024 y V025 y de la simulación del reconocimiento sobre la copia restaurada (B2), con evidencia.
2. Revisión humana del resumen del reconocimiento (FR-126) y del margen (B3).
3. Flujo de publicación vigente (`ci.yml`, `version-candidata.yml`, `publicar.yml` con aprobación del entorno `production`).
4. Después de publicar, un Administrador ejecuta `POST /weekly-official/recognition` en producción, fuera del horario de captura y avisando antes a los analistas para que no validen, corrijan, excluyan ni importen lecturas de Uptime mientras corre. Revisa el resumen y resuelve los casos semanales. Hasta entonces el tablero se ve como en 006. Si la ejecución termina `FAILED` con `CHECKSUM_CHANGED` (alguien cambió mediciones durante la ejecución), la revoca y vuelve a aplicar con una clave nueva; `retry` solo sirve para una ejecución `INTERRUPTED` o `FAILED` por `ERROR`.
5. Cerrar el *issue* `ensayo-restauracion` del cambio con migración en 7 días.

---

## Evidencia del cierre (2026-12-05)

- A a E: el recorrido está en [evidencias/quickstart.md](evidencias/quickstart.md) (sandbox, 1440 y 360 px).
- Puertas automáticas: [evidencias/puertas-finales.md](evidencias/puertas-finales.md).
- Rendimiento: [evidencias/rendimiento.md](evidencias/rendimiento.md).
- Seguridad, arquitectura y migraciones: [evidencias/seguridad.md](evidencias/seguridad.md).
- §F, preparada y sin ejecutar: [evidencias/puesta-en-marcha.md](evidencias/puesta-en-marcha.md).
- B2 sobre una copia de producción (T012): [evidencias/ensayo-migraciones.md](evidencias/ensayo-migraciones.md). Sesión cronometrada (T120): [evidencias/sesion-cronometrada.md](evidencias/sesion-cronometrada.md). Ambas del 2026-12-05.
