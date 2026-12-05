# Feature Specification: Incidencias con ticket opcional, Uptime semanal oficial y controles responsivos

**Feature**: `012-incidencias-uptime-controles`

**Feature Branch**: `main` (este comando no crea ni cambia ramas)

**Created**: 2026-11-30

**Status**: Aclarada (5 preguntas, 2026-11-30), planificada (`plan.md`, 2026-11-30) y con todas las decisiones [Propuesta] confirmadas por el responsable el 2026-11-30. Con `tasks.md` y análisis de consistencia (2026-11-30); sin decisiones pendientes. Implementada y sin publicar (2026-12-05): US1 a US8 y el pulido T112 a T119 completos en la rama local; pendientes T012 (ensayo sobre copia de producción, con autorización) y T120 (sesión cronometrada). Sin operaciones en producción.

**Input**: Feature-012. (1) Registrar incidencias con una sola acción «Registrar incidencia», en la que el analista decide si abre un ticket o la guarda como resuelta sin ticket, sin consumir número; lista única «Registro» con filtro «Todas / Con ticket / Sin ticket» y apertura posterior del ticket sin duplicar el caso. (2) Presentar como «Informe semanal oficial» los informes semanales de Enerlink registrados y validados, también los ya registrados en producción, con tendencia semanal desde el primer informe oficial. (3) Aceptar 0 % como medición válida, distinguirlo de «Sin medición» y admitir caídas de varias semanas. (4) Sustituir el campo de fecha de «Últimos 7 días» por un selector compacto de semanas y corregir la coherencia de selectores, filtros y campos en todos los módulos.

**Fuentes revisadas**:

- Constitución 1.2.0.
- Especificaciones 005 (Uptime y disponibilidad), 006 (Registro semanal de uptime) y 010 (Incidencias, tickets y tiempos).
- Control de cambios del PRD (CC-PRD-006 y CC-PRD-010).
- Sistema de diseño vigente (`sarc-frontend/DESIGN.md`) y pantallas actuales de Incidencias y Uptime.

No define tablas, migraciones, endpoints ni estructura de código.

## Convenciones de esta especificación

- **[Solicitud]**: decisión expresa del responsable del producto en la solicitud de esta feature (2026-11-30).
- **[Vigente]**: comportamiento ya especificado en 005, 006 o 010 que esta feature conserva.
- **[Propuesta]**: valor por defecto razonable de esta especificación. Puede cambiarse en `/speckit-clarify` sin reabrir las demás reglas.
- **[Confirmado]**: valor propuesto por la especificación o el plan y confirmado por el responsable del producto el 2026-11-30, al revisar el plan.

Las referencias «005 FR-0nn», «006 FR-0nn» y «010 FR-0nn» remiten a los requisitos de esas especificaciones.

## Cambios respecto de especificaciones anteriores

Esta feature modifica reglas aprobadas. Cada cambio DEBE registrarse en el control de cambios del PRD como CC-PRD-012 antes de implementarse (Constitución, «Alcance y jerarquía documental»).

1. **[Solicitud] Incidencia sin ticket.** 010 FR-010 y FR-012 asignan un número a toda incidencia registrada. Ahora una incidencia que no requiere ticket se registra sin número, ya cerrada como «Resuelta» o «Sin acción requerida». La pestaña «Tickets» pasa a llamarse «Registro» y la acción «Nuevo ticket» pasa a ser «Registrar incidencia».
2. **[Solicitud] Informe semanal oficial.** 005 FR-010, FR-011 y FR-031 reservan lo oficial a la semana calendario exacta y no dibujan tendencia sin ella. 006 FR-012, FR-020 y CC-PRD-006 clasifican el informe semanal como PROVISIONAL o «Informe sin horario real». Ahora existen dos indicadores oficiales semanales, presentados por separado y nunca combinados:
   - **Informe semanal oficial**: porcentaje del informe semanal de Enerlink para la semana de referencia, validado;
   - **Semana calendario exacta**: uptime calculado con minutos, de lunes 00:00 a lunes 00:00, conforme a 005 FR-010.
3. **[Solicitud] Reconocimiento del histórico.** Las lecturas semanales ya registradas y validadas en producción que cumplan FR-120 pasan a «Informe semanal oficial» sin volver a digitarse ni validarse. Los informes ya emitidos no cambian.
4. **[Solicitud] Selector de semanas.** El campo de fecha «Semana de referencia (lunes)» del tablero de Uptime se sustituye por un selector compacto de semanas disponibles.

005 FR-012 se mantiene: ninguna cifra agregada combina tipos o métodos de período distintos.

## Clarifications

### Session 2026-11-30

- Sin preguntas abiertas al redactar. Las decisiones no explícitas en la solicitud se marcan como [Propuesta] y se resumen en «Assumptions».
- Nota del responsable: los casos de ESTACIÓN 1 y Wallbox son ejemplos, no una lista cerrada. El objetivo es poder registrar cualquier incidencia que no requiera ticket, de cualquier tipo del catálogo y clase de elemento afectado.
- Q: ¿Una incidencia sin ticket debe quedar siempre resuelta, o puede registrarse una que sigue en atención o que no requirió acción? → A: Opción B. Se registra ya cerrada, con un resultado: «Resuelta» (exige acción realizada y confirmación de la solución) o «Sin acción requerida» (exige motivo, por ejemplo falsa alarma o novedad informativa). No existe un estado «En atención» sin ticket: lo que requiere seguimiento se gestiona con ticket.
- Q: ¿Qué lecturas semanales ya registradas se reconocen como «Informe semanal oficial»: solo las filas del Excel semanal, o también las capturas de «Últimos 7 días» con semana de referencia? → A: Opción A. Ambas. Si una captura y una fila del Excel coinciden en conector y semana, el par pasa a revisión por duplicado (FR-123), sin elegir ninguna automáticamente.
- Q: Con el mismo porcentaje en captura y Excel del mismo conector y semana, ¿SARC elige sola la lectura oficial o decide el analista? → A: Opción B. Decide el analista, con confirmación en lote de los duplicados de igual porcentaje y una sola justificación. Los de porcentaje distinto se deciden uno por uno.
- Q: Con varias semanas del informe semanal oficial, ¿la cifra es el promedio de pares conector-semana o el promedio de cifras semanales? → A: Opción A. Promedio aritmético de todos los pares conector-semana incluidos, coherente con la cobertura de 005 FR-017.
- Q: Al abrir «Registrar incidencia», ¿qué opción viene marcada? → A: Opción C. Ninguna: guardar se habilita cuando el analista elige «Abrir ticket» o «Sin ticket», para no consumir números ni dejar casos sin seguimiento por error.

### Session 2026-12-04

- Q: ¿Se mantiene el rótulo «Provisional» en las capturas de «Últimas 24 horas», «Últimos 7 días» y «Últimos 30 días»? → A: No. El responsable digita uno por uno el uptime de cada cargador y no considera provisional lo que registra. Se retira el rótulo de Captura, Tablero, PDF y Excel nuevos; cada ventana se nombra por su período y, en PDF y Excel, como «Ventana de captura». Los cálculos no cambian: la ventana sigue aparte de la cifra oficial y de la serie semanal. Los informes ya archivados conservan su rótulo.
- Revisión del plan (2026-11-30): el responsable confirmó todas las decisiones [Propuesta] tal como estaban redactadas (FR-104 hora de la solución, FR-105, FR-110, FR-113, FR-116 reparto por tipo y filtro de prioridad, FR-118, FR-120.6 margen de 7 días, FR-124 igualdad a dos decimales e invalidación, FR-126, FR-134 y FR-142). Se marcan [Confirmado]. El margen de 7 días se contrasta igualmente con la simulación del histórico antes de publicar (quickstart §B3).
- Análisis de consistencia (`/speckit-analyze`, 2026-11-30): se concilian dos textos sin cambiar reglas. FR-124 precisa que las candidatas se comparan por su versión validada vigente, como ya exigía el caso límite «Corrección de una lectura oficial» (005 FR-021). FR-151 separa la lista del tablero y la de Captura, y su apertura queda remitida a FR-134. La lista de Captura (12 semanas más «Otra semana…»), que antes solo figuraba en el contrato de interfaz, se incorpora como [Propuesta] y el responsable la confirmó el mismo día ([Confirmado]).
- Ensayo del reconocimiento sobre copia (T080, 2026-12-01): el margen de 7 días no deja fuera ninguna captura por el lado posterior; una captura de «Últimos 7 días» de la semana 2026-11-23 termina 60 s antes del fin de la semana. El responsable decidió que **la decide el analista** desde «Casos semanales»: FR-120.6 no cambia (sin tolerancia): la lectura queda en revisión como semana incoherente y el analista puede **aceptarla como oficial** (decisión `CHOOSE` con justificación, «Aceptar como oficial») o mantenerla provisional; aceptarla no cambia la lectura. Ver `evidencias/reconocimiento/margen.md`.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Registrar una incidencia sin ticket (Priority: P1)

Como Analista o Administrador, quiero registrar cualquier incidencia desde «Registrar incidencia» y decidir en el mismo formulario si abro un ticket o la guardo sin ticket. Así dejo constancia de las novedades que no requieren seguimiento formal (atenciones rápidas, falsas alarmas, novedades informativas) sin consumir un número de ticket.

**Why this priority**: Muchas novedades se resuelven en minutos o no requieren acción. Hoy obligan a abrir y cerrar un ticket o quedan sin registro.

**Independent Test**: Registrar sin ticket los dos ejemplos de aceptación, una incidencia de otro tipo y clase de elemento, y una «Sin acción requerida»; registrar además una con ticket. Comprobar que solo esta última consume número y que la secuencia de tickets no tiene huecos. Los ejemplos ilustran el flujo; no limitan los tipos ni los casos admitidos.

**Acceptance Scenarios**:

1. **Given** la electrolinera ESTACIÓN 1 con el puesto 2 en el inventario, **When** el analista pulsa «Registrar incidencia», elige «Sin ticket» con resultado «Resuelta», el equipo ESTACIÓN 1 y el puesto 2, el tipo «Conector retenido en el vehículo», la hora del aviso, la acción «Liberación del conector siguiendo las indicaciones de Enerlink por chat» y la confirmación «Usuario confirma el conector liberado», **Then** se guarda una incidencia en estado «Sin ticket · Resuelta», sin número, con su autor y momento de registro.
2. **Given** un punto de carga KIA gestionado en Wallbox, **When** el analista registra sin ticket, con resultado «Resuelta», una incidencia de tipo «No permite detener la carga» con la acción «Detención remota de la carga desde Wallbox» y la confirmación «Liberación del conector confirmada», **Then** queda registrada sin número. SARC no ejecuta ninguna acción en Wallbox.
2a. **Given** un aviso de desconexión de un punto de carga que el analista comprueba en la plataforma y resulta normal, **When** lo registra sin ticket con resultado «Sin acción requerida» y el motivo «Falsa alarma: el punto estaba en línea al validar», **Then** se guarda en estado «Sin ticket · Sin acción requerida», sin número y sin pedir acción realizada ni confirmación de la solución.
2b. **Given** cualquier tipo del catálogo de 010 FR-020 compatible con la clase de elemento afectado (equipo, conectores, servicio de chatbot o elemento del sitio), **When** se registra sin ticket, **Then** se admite. Ningún tipo ni clase queda reservado solo a tickets.
3. **Given** el último ticket creado `TICKET-120` y dos incidencias sin ticket registradas después, **When** se registra una incidencia con ticket, **Then** recibe `TICKET-121`.
4. **Given** el formulario de «Registrar incidencia», **When** se abre, **Then** ni «Abrir ticket» ni «Sin ticket» vienen marcadas y no se puede guardar hasta elegir una. Con «Abrir ticket» se conservan los datos obligatorios y el flujo de 010. Con «Sin ticket», el formulario pide el resultado y, según él, los datos de FR-104.
5. **Given** «Sin ticket · Resuelta» sin acción realizada o sin confirmación, o «Sin ticket · Sin acción requerida» sin motivo, **When** se intenta guardar, **Then** se indica en cada campo qué falta y se conserva lo digitado.
6. **Given** un equipo con un ticket Abierto, **When** se registra una incidencia sin ticket para ese equipo, **Then** el sistema muestra el ticket abierto y ofrece agregar el seguimiento allí. Para guardar el registro sin ticket hay que indicar un motivo.
7. **Given** la numeración de tickets sin configurar en producción, **When** se registra una incidencia sin ticket, **Then** se guarda normalmente. Abrir un ticket sigue bloqueado con la causa visible (010 FR-013).
8. **Given** un Gerente, Supervisor o Asistente, **When** intenta registrar una incidencia por la interfaz o por acceso directo, **Then** la operación se rechaza.

---

### User Story 2 - Consultar el «Registro» y abrir un ticket después (Priority: P1)

Como Analista, quiero ver en una sola lista los tickets y las incidencias sin ticket, filtrarlas y, si un caso sin ticket necesita después revisión técnica, abrir su ticket desde la misma fila sin duplicar el caso ni perder lo registrado.

**Why this priority**: Sin una lista común, los casos sin ticket quedarían fuera de la vista diaria. La apertura posterior evita registrar dos veces la misma incidencia.

**Independent Test**: Con 5 tickets y 3 incidencias sin ticket, usar los tres filtros. Abrir un ticket desde una incidencia sin ticket y comprobar que la lista sigue teniendo 8 filas, con la fila convertida mostrando su número.

**Acceptance Scenarios**:

1. **Given** 5 tickets y 3 incidencias sin ticket, **When** se elige «Todas», «Con ticket» y «Sin ticket», **Then** la lista muestra 8, 5 y 3 filas. «Todas» es el filtro inicial.
2. **Given** una fila con ticket, **When** se muestra, **Then** presenta su número `TICKET-NNN` y su estado Abierto o Cerrado. Una fila sin ticket presenta «Sin ticket» en el número y el estado «Sin ticket · Resuelta» o «Sin ticket · Sin acción requerida», con texto además del color.
3. **Given** la incidencia sin ticket de ESTACIÓN 1, **When** el analista elige «Abrir ticket» desde ella, **Then** se crea un ticket con el siguiente número, en estado Abierto, con el mismo elemento, tipo, origen y descripción, y con T0 igual a la hora del aviso registrada. La acción y la confirmación anteriores aparecen en la cronología como gestión previa, con su autor y sus horas.
4. **Given** la incidencia convertida, **When** se consulta el «Registro», **Then** aparece una sola fila, con el número del ticket y su estado. Ya no cuenta como «Sin ticket».
5. **Given** el ticket abierto desde un registro, **When** se cierra o se reabre, **Then** se aplican los requisitos de cierre y reapertura de 010 sin excepciones.
6. **Given** «Control de tickets», **When** se genera con cualquier período o filtro, **Then** contiene solo tickets. Las incidencias sin ticket no aparecen.
7. **Given** un Gerente, **When** abre una incidencia sin ticket, **Then** ve sus datos y su historial, sin acciones de modificación ni de apertura de ticket.

---

### User Story 3 - Registrar el informe semanal oficial desde «Captura» (Priority: P1)

Como Analista, quiero registrar cada lunes el informe semanal de Enerlink desde la pestaña «Captura», elegir la semana de referencia en un selector de semanas y validarlo, para que el tablero lo presente como «Informe semanal oficial» sin la etiqueta «Provisional».

**Why this priority**: Es la operación semanal habitual. Hoy su resultado validado se sigue presentando como provisional y el tablero no dibuja tendencia.

**Independent Test**: Registrar y validar el informe de una semana para dos conectores. Comprobar el rótulo del tablero, el gráfico, el PDF y el Excel, y que una captura de 24 horas sigue funcionando.

**Acceptance Scenarios**:

1. **Given** la pestaña «Captura», **When** el analista elige el tipo «Informe semanal oficial», **Then** elige la semana de referencia en un selector de semanas cerradas, con rangos legibles como «23 nov – 29 nov 2026», y la más reciente preseleccionada.
2. **Given** un conector con Desde 23-11-2026 08:05:10 y Hasta 30-11-2026 08:05:10 entregados por Enerlink, **When** se registra y valida, **Then** se conservan ambas horas con segundos y la semana de referencia 23-11-2026 a 29-11-2026, y la lectura aparece como «Informe semanal oficial».
3. **Given** un informe que solo trae la semana de referencia, **When** se registra, **Then** conserva la semana y «Horario real no informado», sin generar horas.
4. **Given** lecturas validadas de dos conectores con 98,50 % y 96,50 %, **When** se abre el tablero en esa semana, **Then** muestra «Informe semanal oficial · Porcentaje informado por Enerlink · 97,50 %», sin la etiqueta «Provisional».
5. **Given** una sola semana con informe oficial validado, **When** se consulta la tendencia, **Then** el gráfico dibuja un punto visible con su valor, su semana y su método, sin mensaje de «se requieren semanas oficiales».
6. **Given** la misma consulta, **When** se emiten PDF y Excel, **Then** muestran las mismas cifras, el mismo rótulo «Informe semanal oficial» y el mismo método que el tablero.
7. **Given** el tipo «Últimas 24 horas», **When** se registra una lectura con Desde 29-11-2026 08:15:00 y Hasta 30-11-2026 08:15:00, **Then** se guarda con ese intervalo real, se rotula «Últimas 24 horas» (sin «Provisional») y no entra en la serie semanal oficial.
8. **Given** una semana de calendario exacta validada (005 FR-010) y un informe semanal oficial de la misma semana, **When** se consulta, **Then** se presentan dos cifras rotuladas por separado: «Porcentaje informado por Enerlink» y «Uptime calculado con minutos de la semana calendario exacta». Nunca se combinan.
9. **Given** una semana en curso, **When** se intenta registrar como informe semanal oficial, **Then** se rechaza: solo se admiten semanas cerradas.

---

### User Story 4 - Reconocer como oficiales los informes semanales ya registrados (Priority: P1)

Como responsable del producto, quiero que las lecturas semanales ya registradas y validadas en producción aparezcan como «Informe semanal oficial» y en el gráfico, sin volver a digitarlas ni validarlas, y que los casos dudosos se revisen de forma explícita.

**Why this priority**: Sin el histórico, la tendencia empezaría vacía y se perderían semanas ya trabajadas.

**Independent Test**: En una copia de prueba con lecturas históricas identificables, ambiguas y duplicadas, ejecutar el reconocimiento. Comprobar el resultado por categoría, valores y fechas sin cambios, la cola de revisión y los informes emitidos intactos.

**Acceptance Scenarios**:

1. **Given** el informe semanal de la semana 16-11-2026 a 22-11-2026 importado y validado antes de esta feature, rotulado «Informe sin horario real · PROVISIONAL», **When** se aplica el reconocimiento, **Then** aparece como «Informe semanal oficial» en el tablero y como punto de la tendencia. Conserva porcentajes, horas originales, semana de referencia, fuente, lote, autor, validación e historial.
2. **Given** un PDF de uptime de esa semana emitido antes del reconocimiento con el rótulo PROVISIONAL, **When** se abre su copia archivada, **Then** conserva su contenido, su rótulo y su fecha de corte. Un PDF nuevo de la misma semana dice «Informe semanal oficial».
3. **Given** dos lecturas validadas del mismo conector y la misma semana de referencia (una captura y una fila del Excel), **When** se aplica el reconocimiento, **Then** ese par conector-semana queda «En revisión por duplicado» y no entra en la cifra oficial. Ninguna lectura se fusiona, se borra ni se elige automáticamente.
4. **Given** el caso duplicado, **When** el analista elige con justificación la lectura que representa el informe, **Then** esa lectura pasa a «Informe semanal oficial». La otra se conserva en el historial como «No representa el informe oficial».
5. **Given** una ventana de 7 días validada sin semana de referencia, **When** se aplica el reconocimiento, **Then** no se reconoce automáticamente. Aparece en la revisión de casos ambiguos, donde el analista puede asignarle una semana de referencia con justificación o dejarla como provisional.
6. **Given** lecturas pendientes, observadas, excluidas o pendientes de vincular, **When** se aplica el reconocimiento, **Then** no se reconocen. Pasarán a oficiales solo cuando cumplan FR-120.
7. **Given** el reconocimiento terminado, **When** se consulta su resumen, **Then** informa cuántas lecturas se reconocieron por semana, cuántas quedaron en revisión por cada motivo y cuántas no aplicaban.

---

### User Story 5 - Registrar 0 % y caídas de varias semanas (Priority: P1)

Como Analista, quiero registrar 0 % cuando Enerlink lo informa o cuando se confirma la caída, también durante varias semanas seguidas, y que SARC lo distinga siempre de una semana sin medición.

**Why this priority**: Un 0 % real confundido con «Sin medición», o al revés, falsea la disponibilidad que se informa a dirección.

**Independent Test**: Para un conector, registrar 98 % en la semana 1, 0 % con 10.080 minutos fuera de línea en las semanas 2 y 3, nada en la semana 4 y 95 % en la semana 5. Comprobar Captura, tablero, gráfico, PDF y Excel.

**Acceptance Scenarios**:

1. **Given** un conector fuera de línea toda la semana, **When** el analista registra 0 % con Fuera de línea 10.080 min y Disponible, Ocupado y Con falla 0, **Then** la lectura es coherente, puede validarse y se presenta como «0,00 %».
2. **Given** la caída continúa, **When** se registra la semana siguiente con los mismos valores, **Then** se acepta como una lectura distinta de otra semana. No se trata como duplicado.
3. **Given** el conector anterior con las semanas 2 y 3 al 0 % y la semana 4 sin registro, **When** se consulta la tendencia, **Then** las semanas 2 y 3 aparecen como dos puntos consecutivos en 0,00 %. La semana 4 aparece como hueco rotulado «Sin medición», sin punto en 0.
4. **Given** las mismas semanas, **When** se consultan Captura, tablero, PDF y Excel, **Then** las semanas 2 y 3 dicen «0,00 %» y la semana 4 dice «Sin medición». Ninguna celda deja la ausencia en blanco ni la muestra como 0.
5. **Given** un informe que solo trae «0 %» sin duraciones, **When** se registra, **Then** se conserva 0 % y los estados quedan «No informado». El sistema no completa 10.080 minutos.
6. **Given** una caída desde el miércoles 00:00 de una semana, **When** se registran los tiempos de ese período (Fuera de línea 7.200 min y el resto de la semana en sus estados), **Then** se calcula el porcentaje con esos tiempos. No se fuerza 0 % por haber caída.
7. **Given** 0 % informado con Disponible 12 h, **When** se intenta guardar, **Then** el formulario señala el campo que debe corregirse y explica la diferencia, por ejemplo «Con 0 % informado, Disponible debería ser 0 h; se digitó 12 h». Conserva lo digitado.

---

### User Story 6 - Ver las incidencias sin ticket en el Tablero y el reporte de gestión (Priority: P2)

Como Gerente o Supervisor, quiero ver cuántas incidencias se resolvieron sin ticket en el período, separadas de los indicadores de tiempo de los tickets, para conocer toda la carga atendida sin alterar las métricas T0–T4.

**Why this priority**: Aporta visibilidad gerencial, pero depende de que exista el registro sin ticket (US1).

**Independent Test**: Con 4 tickets y 3 incidencias sin ticket en el período, comparar tablero, PDF y Excel del reporte de gestión antes y después de registrar los sin ticket.

**Acceptance Scenarios**:

1. **Given** 3 incidencias sin ticket con hora del aviso en el período, **When** se consulta el Tablero, **Then** muestra «Incidencias sin ticket: 3» en un bloque propio, desglosado en «Resueltas» y «Sin acción requerida», fuera de los conteos de tickets y episodios.
2. **Given** las mismas condiciones, **When** se comparan los promedios T1−T0 a T4−T3, sus denominadores y los conteos por estado, **Then** son iguales a los que había antes de registrar las incidencias sin ticket.
3. **Given** el mismo período y filtros, **When** se descargan el PDF y el Excel del reporte de gestión, **Then** muestran el mismo conteo. El Excel incluye el detalle de cada incidencia sin ticket para comprobarlo.
4. **Given** una incidencia sin ticket convertida después en ticket, **When** se genera un reporte nuevo del período, **Then** cuenta como ticket y no como sin ticket. Un reporte emitido antes conserva su conteo.

---

### User Story 7 - Elegir semanas con un selector compacto en el tablero de Uptime (Priority: P2)

Como persona que consulta Uptime, quiero elegir la semana en una lista compacta de semanas disponibles, con la más reciente ya seleccionada, y reservar el calendario de rango para «Personalizado».

**Why this priority**: El campo de fecha actual exige saber qué lunes tiene datos y ocupa mucho espacio, sobre todo en celular.

**Independent Test**: Con datos en cuatro semanas, abrir el tablero, cambiar de semana con teclado y con el puntero, pasar a «Personalizado» y volver, en escritorio y a 360 px.

**Acceptance Scenarios**:

1. **Given** datos en las semanas del 2, 9, 16 y 23 de noviembre de 2026, **When** se elige el acceso rápido «Últimos 7 días», **Then** aparece un selector compacto con esas cuatro semanas, rotuladas como «23 nov – 29 nov 2026», ordenadas de la más reciente a la más antigua, con la del 23 de noviembre seleccionada.
2. **Given** el selector de semanas, **When** se elige otra semana, **Then** indicadores, gráficos y detalle se actualizan a esa semana y el selector muestra la elegida.
3. **Given** cualquier acceso rápido, **When** se pulsa, **Then** aplica su período y queda marcado como seleccionado de forma visible y anunciada a lectores de pantalla.
4. **Given** «Personalizado», **When** se elige, **Then** aparece el calendario de rango, con el límite de 366 días vigente. En los demás accesos rápidos no aparece.
5. **Given** un filtro sin semanas con datos, **When** se abre el selector, **Then** explica que no hay semanas disponibles con esos filtros. No ofrece semanas vacías.

---

### User Story 8 - Selectores, filtros y campos coherentes en todos los módulos (Priority: P3)

Como persona que usa SARC en computadora o celular, quiero que los selectores, filtros y campos tengan el mismo tamaño, alineación, etiquetas, foco y mensajes de error en todos los módulos, y que funcionen con teclado y en ambos temas.

**Why this priority**: Mejora la calidad de uso de todo el sistema sin cambiar reglas de negocio. Puede entregarse después de las historias anteriores.

**Independent Test**: Recorrer el inventario de pantallas con filtros o formularios (FR-160) a 1440, 1024, 768, 390 y 360 px, en tema claro y oscuro, con puntero y solo con teclado, y registrar el resultado de cada criterio de FR-161 a FR-167.

**Acceptance Scenarios**:

1. **Given** las barras de filtros de Consumo, Inventario, Intermitencias, Uptime, Incidencias, Informes y Usuarios, **When** se muestran a 1440 px, **Then** sus controles comparten altura y alineación y cada uno tiene una etiqueta visible.
2. **Given** las mismas barras a 360 px, **When** se muestran, **Then** los controles se apilan o se reacomodan sin desplazamiento horizontal de la página, sin textos cortados y sin controles superpuestos.
3. **Given** solo el teclado, **When** se recorre cualquier formulario o barra de filtros, **Then** el orden de foco sigue el orden visual, el foco es siempre visible y los selectores y calendarios se abren, operan y cierran con teclado, devolviendo el foco al control.
4. **Given** un campo con error, **When** se muestra el error, **Then** aparece en español bajo el campo, se anuncia a lectores de pantalla, dice qué corregir y no se apoya solo en el color.
5. **Given** el tema oscuro, **When** se muestran los mismos controles, **Then** etiquetas, valores, bordes, foco y errores cumplen el contraste de WCAG 2.2 AA.
6. **Given** cualquier ajuste visual de esta historia, **When** se comparan resultados antes y después con los mismos datos y filtros, **Then** cifras, valores por defecto, límites de rango y validaciones de cada módulo no cambian.

### Edge Cases

**Incidencias**

- **Doble clic al guardar sin ticket**: produce un solo registro.
- **Hora del aviso futura o posterior a la hora de la solución**: se rechaza con un mensaje que lo explica.
- **Incidencia sin ticket registrada por error**: se anula con motivo, sigue visible para Administrador y Analista con el estado «Anulada» y queda fuera de los conteos. No se borra.
- **Incidencia sin ticket del servicio de chatbot o de un elemento del sitio**: se admite con las mismas clases de elemento y tipos de 010 FR-022.
- **Abrir ticket desde una incidencia anulada**: no se permite.
- **Abrir ticket desde una incidencia ya convertida**: no se permite. La acción lleva al ticket existente.
- **Dos analistas abren ticket desde la misma incidencia a la vez**: se crea un solo ticket. El segundo recibe un aviso y el enlace al ticket creado.
- **Equipo inactivo después de registrar sin ticket**: el registro se conserva. Abrir ticket después se admite, porque el caso ya existía.

**Uptime semanal y 0 %**

- **Semana de referencia que no empieza en lunes** en un registro histórico: queda en revisión, sin reconocerse automáticamente.
- **Ventana real incoherente con la semana de referencia** (termina antes del fin de la semana de referencia o más de 7 días después): queda en revisión.
- **Corrección de una lectura oficial**: la versión validada anterior sigue vigente y oficial hasta validar la nueva (005 FR-021). Si era la lectura elegida en un duplicado, el par sigue oficial con la decisión vigente; al validarse la corrección, las candidatas cambian y el par vuelve a revisión (FR-124).
- **Exclusión de una lectura oficial**: deja de computar en consultas y reportes nuevos. Los emitidos no cambian.
- **Conector sin medición en una semana con informe**: cuenta como «Sin medición» en la cobertura de esa semana, nunca como 0 %.
- **Todas las lecturas de una semana están en revisión**: la semana aparece en el selector y en el gráfico como «En revisión», sin cifra oficial.
- **Semana con informe oficial y semana exacta en la misma serie**: el gráfico muestra dos series rotuladas. Nunca se combinan.
- **Un 0 % con estado especial Sin datos**: prevalece la regla de 005 FR-015. Sin datos no lleva porcentaje. Un 0 % solo se registra como medición.
- **Caída de 30 días informada como ventana de 30 días**: sigue siendo ventana provisional de 30 días. Para la serie semanal se registra cada semana afectada.

**Controles**

- **Etiquetas largas a 360 px**: se ajustan en varias líneas sin cortar palabras ni salir del contenedor.
- **Zoom del navegador al 200 %**: los formularios siguen siendo utilizables sin desplazamiento horizontal de la página.

## Requirements *(mandatory)*

### Functional Requirements

#### A. Incidencias con ticket opcional

- **FR-101** [Solicitud]: La pestaña «Tickets» del módulo de Incidencias DEBE llamarse «Registro». Su acción de entrada DEBE ser una sola: «Registrar incidencia», que sustituye a «Nuevo ticket».
- **FR-102** [Solicitud]: «Registrar incidencia» DEBE reutilizar el formulario vigente y ofrecer una decisión explícita con dos opciones: «Abrir ticket» (para revisión técnica, visita o seguimiento formal) y «Sin ticket». [Aclarado] Ninguna opción DEBE venir marcada: guardar se habilita solo cuando el analista elige una. Esta elección es la única acción que se suma a los tres datos de 010 SC-001.
- **FR-103** [Solicitud, Vigente]: Con «Abrir ticket», el registro DEBE seguir exactamente los datos obligatorios, la numeración, el control de tickets abiertos y el flujo de 010 (FR-010 a FR-019).
- **FR-103a** [Aclarado]: «Sin ticket» DEBE admitir cualquier incidencia que no requiera revisión técnica, visita ni seguimiento formal, con cualquier clase de elemento afectado de 010 FR-001 y cualquier tipo compatible de 010 FR-020 y FR-022. Los casos de ESTACIÓN 1 y Wallbox son ejemplos de aceptación, no una lista cerrada. Una incidencia sin ticket se registra ya cerrada: no existe un estado de atención sin ticket.
- **FR-104** [Solicitud, Aclarado]: Con «Sin ticket», el registro DEBE exigir:
  - el elemento afectado, con las clases de 010 FR-001 (para un equipo, también el conector o puesto cuando la afectación es de un puesto concreto);
  - el tipo de incidencia, del catálogo de 010 FR-020 y FR-022;
  - la descripción breve de la novedad;
  - el origen del aviso, propuesto como en 010 FR-010;
  - la hora del aviso;
  - el **resultado**: «Resuelta» o «Sin acción requerida».

  Con «Resuelta» exige además la acción realizada y cómo se confirmó la solución; [Confirmado] la hora de la solución se propone con la hora actual y puede cambiarse. Con «Sin acción requerida» exige el motivo (por ejemplo, falsa alarma o novedad informativa) y no pide acción, confirmación ni hora de la solución. La evidencia es opcional en ambos casos y sigue 010 FR-037.
- **FR-105** [Confirmado]: La hora del aviso y, cuando exista, la hora de la solución NO DEBEN ser futuras, y la solución NO DEBE ser anterior al aviso. Como el registro sin ticket suele hacerse después de resolver, una hora del aviso anterior al registro NO DEBE exigir justificación de retroactividad.
- **FR-106** [Solicitud]: Una incidencia sin ticket NO DEBE consumir, reservar ni mostrar un número de ticket. La secuencia de 010 FR-012 a FR-015 NO DEBE tener huecos causados por estos registros. Su registro DEBE funcionar aunque la numeración no esté configurada.
- **FR-107** [Vigente, 010 FR-016]: Si el elemento afectado ya tiene un ticket Abierto, el sistema DEBE mostrarlo y ofrecer agregar el seguimiento allí. Para guardar la incidencia sin ticket hay que indicar un motivo, que se audita.
- **FR-108** [Solicitud]: El «Registro» DEBE mostrar en una sola lista tickets e incidencias sin ticket, con el filtro «Todas / Con ticket / Sin ticket». El filtro inicial DEBE ser «Todas». Los demás filtros, la búsqueda y la paginación de 010 FR-061 se mantienen y se aplican a ambos casos cuando el campo existe.
- **FR-109** [Solicitud]: Cada fila DEBE distinguir su caso por el estado: «Abierto» o «Cerrado» para tickets; «Sin ticket · Resuelta», «Sin ticket · Sin acción requerida» y, para Administrador y Analista, «Anulada» para las incidencias sin ticket. La columna del número DEBE mostrar `TICKET-NNN` cuando hay ticket y «Sin ticket» cuando no. El estado DEBE indicarse con texto, no solo con color.
- **FR-110** [Confirmado]: En «Todas», el orden inicial DEBE ser por hora del aviso descendente (T0 del primer episodio para los tickets). Ordenar por número coloca las incidencias sin ticket al final.
- **FR-111** [Solicitud]: Administrador y Analista DEBEN poder «Abrir ticket» desde una incidencia sin ticket. La operación DEBE:
  - asignar el siguiente número en ese momento, con las reglas de 010 FR-012 a FR-015;
  - crear el ticket Abierto con el mismo elemento, tipo, origen y descripción;
  - proponer T0 igual a la hora del aviso registrada, modificable con las reglas de 010 FR-018;
  - llevar a la cronología del ticket el resultado, la acción realizada, la confirmación, la hora de la solución o el motivo, según corresponda, con el autor y las evidencias, como «Gestión previa sin ticket», sin convertirlos en hitos T1–T4;
  - dejar la incidencia como parte del ticket, de modo que el «Registro» muestre una sola fila con el número.
- **FR-112** [Solicitud]: Abrir el ticket desde un registro NO DEBE duplicar el caso ni borrar el registro original. El historial DEBE mostrar el registro inicial, la conversión, su autor y su momento.
- **FR-113** [Confirmado]: No se puede abrir ticket desde una incidencia anulada ni desde una ya convertida. Un ticket NO DEBE volver a ser incidencia sin ticket.
- **FR-114** [Vigente, 010 FR-036]: Los datos de una incidencia sin ticket se corrigen con justificación, conservando el valor anterior, el nuevo, el autor y el momento. El elemento afectado no se corrige: se anula el registro con motivo y se crea otro.
- **FR-115** [Solicitud]: «Control de tickets» DEBE seguir mostrando solo tickets, sin cambios en su contenido ni en sus reglas (010 FR-070 a FR-077).
- **FR-116** [Solicitud]: El Tablero y el reporte de gestión DEBEN mostrar el conteo de incidencias sin ticket del período, en un bloque propio, desglosado por resultado («Resueltas» y «Sin acción requerida»). [Confirmado] El bloque incluye su reparto por tipo. Una incidencia entra en el período por su hora del aviso, con inicio inclusivo y fin exclusivo. [Confirmado] Con un filtro de prioridad el bloque muestra 0 y la nota «Las incidencias sin ticket no tienen prioridad».
- **FR-117** [Solicitud]: Las incidencias sin ticket NO DEBEN entrar en los tickets únicos, episodios, estados, prioridades, promedios T0–T4, denominadores, referencias de tiempo ni repartos de tickets. Una incidencia convertida cuenta solo como ticket.
- **FR-118** [Confirmado]: El Excel del reporte de gestión DEBE incluir el detalle de las incidencias sin ticket del período: fecha y hora del aviso, elemento, tipo, origen, resultado, acción y confirmación o motivo, hora de la solución cuando exista y autor, para comprobar el conteo. El PDF DEBE mostrar el conteo y una nota que explique que no forma parte de los indicadores de tiempo.
- **FR-119** [Vigente, 010 FR-090 a FR-093 y FR-038]: Registrar, corregir, anular y abrir ticket desde un registro son operaciones de Administrador y Analista. Gerente, Supervisor y Asistente consultan y descargan. Los permisos se comprueban en cada operación, también por acceso directo, y toda operación queda auditada. Ninguna vista ni reporte muestra UID/PUK, URL OCPP ni información operativa restringida.

#### B. Informe semanal oficial e histórico

- **FR-120** [Solicitud]: Una lectura de uptime DEBE reconocerse como «Informe semanal oficial» cuando cumple todas estas condiciones:
  1. corresponde a un conector en alcance del inventario y no está pendiente de vincular;
  2. se registró como informe semanal de Enerlink, ya sea importada desde el Excel semanal (006 FR-006) o capturada con «Últimos 7 días» con semana de referencia o con el tipo «Informe semanal oficial» (ambas vías, aclarado 2026-11-30);
  3. tiene una semana de referencia de lunes a domingo, ya cerrada;
  4. su versión vigente está validada, no está observada ni excluida;
  5. es la única lectura que cumple 1–4 para ese conector y esa semana de referencia;
  6. si tiene horario real, su fin no es anterior al fin de la semana de referencia ni posterior en más de 7 días [Confirmado].
- **FR-121** [Solicitud]: Toda lectura que cumpla FR-120, registrada antes o después de esta feature, DEBE presentarse como «Informe semanal oficial» en consultas, gráficos y reportes nuevos, sin volver a digitarse ni validarse. El reconocimiento DEBE quedar auditado por lectura, con el criterio aplicado, sin crear una versión nueva de sus valores.
- **FR-122** [Solicitud]: El reconocimiento NO DEBE modificar valores, porcentajes, horas originales, fechas, semana de referencia, fuente, lote, autor, validación ni historial. Los informes ya emitidos y archivados NO DEBEN cambiar (005 FR-040).
- **FR-123** [Solicitud]: Las lecturas que no se pueden reconocer de forma inequívoca DEBEN listarse en una revisión de casos semanales, visible para Administrador y Analista, con su motivo:
  - **Duplicado**: dos o más lecturas cumplen FR-120 1–4 para el mismo conector y semana;
  - **Sin semana de referencia**: ventana de 7 días validada sin semana asignada;
  - **Semana incoherente**: semana que no empieza en lunes, semana no cerrada o ventana real fuera del margen de FR-120.6.
- **FR-124** [Solicitud]: En la revisión, el analista DEBE poder:
  - en un duplicado, elegir con justificación la lectura que representa el informe. Las demás se conservan como «No representa el informe oficial»;
  - en una lectura sin semana o con semana incoherente, asignar o corregir la semana de referencia con justificación, o confirmar que sigue como provisional.

  [Aclarado] Los duplicados cuyas lecturas tienen el mismo porcentaje pueden resolverse en lote: el analista revisa la lista, indica qué vía representa el informe en ese lote (captura o Excel) y confirma con una sola justificación, que queda en cada par. Los duplicados con porcentajes distintos se deciden uno por uno. El sistema NO DEBE fusionar, borrar ni elegir lecturas automáticamente. [Confirmado] «Mismo porcentaje» se compara con los dos decimales con que se presenta (FR-131). Una decisión deja de valer si cambian las lecturas candidatas del par, que vuelve a revisión. Las candidatas se comparan por su versión validada vigente: una corrección pendiente de validar no las cambia, así que la decisión sigue valiendo hasta que esa corrección se valide.
- **FR-125** [Solicitud]: Mientras un par conector-semana está en revisión, NO DEBE entrar en la cifra oficial. DEBE contarse en la cobertura como pendiente y mostrarse como «En revisión».
- **FR-126** [Confirmado]: El reconocimiento inicial del histórico DEBE producir un resumen con las lecturas reconocidas por semana, las que quedaron en revisión por motivo y las que no aplican, para revisarlo antes y después de aplicarlo en producción. Hasta que el Administrador aplique el reconocimiento inicial, el tablero y los reportes conservan la presentación de 006; si se revierte, vuelven a ella sin cambiar ninguna lectura.
- **FR-127** [Solicitud]: La pestaña «Captura» DEBE ofrecer el tipo «Informe semanal oficial». Con él, la semana de referencia se elige en el selector compacto de semanas cerradas de FR-151. Se mantienen la captura por conector, «Guardar y siguiente» sin arrastrar valores, y la conservación del Desde/Hasta real con segundos cuando Enerlink lo entrega (006 FR-003 y FR-004).
- **FR-128** [Solicitud]: Cuando la fuente aporta solo la semana de referencia, DEBE conservarse esa semana y «Horario real no informado», sin generar horas (006 FR-007).
- **FR-129** [Solicitud]: Al consultar lecturas de informe semanal oficial, el tablero, el gráfico y los reportes nuevos NO DEBEN mostrar la etiqueta «Provisional». DEBEN rotularlas «Informe semanal oficial». Las ventanas de 24 horas, 7 días y 30 días se rotulan por su período («Últimas 24 horas», «Últimos 7 días», «Últimos 30 días») y, en PDF y Excel, como «Ventana de captura»; ninguna lleva la etiqueta «Provisional» (aclaración 2026-12-04). Siguen aparte de la cifra oficial.
- **FR-130** [Solicitud]: Cada cifra, serie y punto DEBE indicar su método:
  - «Porcentaje informado por Enerlink», para el informe semanal oficial;
  - «Uptime calculado con minutos de la semana calendario exacta», para la semana exacta de 005 FR-010.
- **FR-131** [Vigente, 006 FR-013; Aclarado para varias semanas]: La cifra del informe semanal oficial de una semana DEBE ser el promedio aritmético de los porcentajes de los conectores incluidos, con la precisión de la fuente y dos decimales al presentar. Si la lectura no trae porcentaje informado pero sí los cuatro estados del informe, se usa el porcentaje que resulta de esos tiempos (005 FR-006). Con varias semanas, la cifra DEBE ser el promedio aritmético de los porcentajes de todos los pares conector-semana incluidos en el rango; NO DEBE promediar las cifras semanales. Ejemplo: semana 1 con dos conectores a 100 % y 90 %, y semana 2 con un conector a 50 %, dan 80,00 % (no 72,50 %). Un 0 % participa; «Sin medición», «En revisión», pendiente y excluida no.
- **FR-132** [Vigente, 005 FR-012 y FR-033]: La semana calendario exacta conserva su cálculo ponderado por minutos. NO DEBE existir una cifra que combine ambos métodos.
- **FR-133** [Solicitud]: La tendencia semanal DEBE dibujarse desde el primer informe semanal oficial disponible en el alcance, con un punto por semana de referencia y una serie por método. Con un solo punto, DEBE mostrarse ese punto con su valor, su semana y su método. Las semanas sin medición dentro del rango DEBEN mostrarse como hueco rotulado «Sin medición», nunca como 0.
- **FR-134** [Confirmado]: Al abrir el tablero, la vista DEBE seleccionar la semana más reciente con cifra oficial de cualquiera de los dos métodos. Si no existe ninguna, se mantiene la apertura provisional de 005 FR-030.
- **FR-135** [Solicitud, Vigente 005 FR-037 y SC-006]: Para los mismos datos, filtros y corte, el tablero, el PDF y el Excel DEBEN coincidir en cifras, rótulos, método, semana, horas de Enerlink, cobertura y en la distinción entre 0 % y «Sin medición».
- **FR-136** [Solicitud, Vigente]: La captura de «Últimas 24 horas» DEBE conservar su comportamiento: intervalo real con fecha, hora y segundos y separación de la serie semanal; se rotula «Últimas 24 horas», sin «Provisional» (aclaración 2026-12-04).
- **FR-137** [Vigente, 005 FR-041 y FR-042]: Los permisos, la unión de roles, la auditoría, las exclusiones reversibles y la información visible por rol se mantienen. Gerente, Supervisor y Asistente ven las cifras oficiales y la cantidad de pares en revisión, sin el detalle de la revisión ni sus justificaciones.

#### C. Cero por ciento y caídas de varias semanas

- **FR-140** [Solicitud]: 0 % DEBE aceptarse como medición válida cuando Enerlink lo informa o cuando el analista confirma la caída. Una vez validado, participa en las cifras como dato real (005 FR-016).
- **FR-141** [Solicitud]: «0,00 %» y «Sin medición» DEBEN presentarse de forma distinta y con texto en Captura, tablero, gráfico, PDF y Excel. Una ausencia NO DEBE mostrarse como 0, ni como celda vacía sin rótulo.
- **FR-142** [Solicitud]: Para una semana completa fuera de línea, DEBE poder registrarse 0 % con Fuera de línea 10.080 min y los demás estados en 0. Esa lectura DEBE ser coherente y validable. [Confirmado] El formulario ofrece la acción «Semana completa fuera de línea», que completa esos valores solo para la semana elegida y queda trazada como ingreso manual.
- **FR-143** [Solicitud]: Cada semana afectada por una caída continua DEBE registrarse como una lectura propia. Dos semanas consecutivas con los mismos valores NO DEBEN tratarse como duplicado, porque su identidad incluye la semana. El sistema NO DEBE completar semanas siguientes de forma automática.
- **FR-144** [Solicitud]: Para una semana parcial, los tiempos DEBEN corresponder al período informado y el porcentaje se calcula con ellos (005 FR-006), sin forzar 0 %.
- **FR-145** [Solicitud]: Si la fuente solo informa el porcentaje, DEBE conservarse ese 0 % y los estados como «No informado». El sistema NO DEBE completar minutos desconocidos (006 FR-008).
- **FR-146** [Solicitud]: Ante una inconsistencia (por ejemplo, 0 % con Disponible mayor que 0, Fuera de línea 10.080 min con porcentaje mayor que 0, o una suma de estados que difiere de la duración más allá del margen de 005 FR-007), el formulario DEBE señalar cada campo que debe corregirse, mostrar el valor esperado y el digitado, y conservar todo lo digitado. Las reglas de observación y validación de 005 FR-007 y FR-008 se mantienen.

#### D. Selectores, filtros y campos

- **FR-150** [Solicitud]: En el tablero de Uptime, el campo de fecha «Semana de referencia (lunes)» de «Últimos 7 días» DEBE sustituirse por un selector compacto de semanas.
- **FR-151** [Solicitud]: El selector de semanas DEBE mostrar rangos legibles en español («23 nov – 29 nov 2026»), ordenados de la más reciente a la más antigua. Se usa en el tablero y en la Captura, con el mismo aspecto, y lista distinto en cada uno:
  - **Tablero** («Últimos 7 días»): solo semanas con datos para los filtros activos, con la más reciente de esa lista seleccionada por defecto. La apertura del tablero con «Más reciente» sigue FR-134.
  - **Captura**: semanas cerradas, con o sin lecturas, para poder registrar la primera. [Confirmado] Lista las 12 más recientes y ofrece «Otra semana…», que permite elegir el lunes de cualquier semana cerrada anterior.
- **FR-152** [Solicitud]: El calendario de rango DEBE aparecer solo con «Personalizado» y conservar el límite de 366 días (005 FR-030).
- **FR-153** [Solicitud]: Cada acceso rápido de período DEBE aplicar su período al pulsarlo y mostrar cuál quedó seleccionado, de forma visible y anunciada a tecnologías de apoyo.
- **FR-160** [Solicitud]: Antes de corregir, DEBE inventariarse cada pantalla de SARC con selectores, filtros o campos de entrada, por módulo: autenticación, Usuarios, Inventario, Consumo, Intermitencias, Uptime, Incidencias e Informes. El inventario es la lista de comprobación de FR-161 a FR-167.
- **FR-161** [Solicitud]: Los controles de una misma fila DEBEN compartir altura, densidad y alineación, siguiendo el sistema de diseño vigente.
- **FR-162** [Solicitud]: Todo control DEBE tener una etiqueta visible y asociada. Un texto de ayuda o un marcador de posición NO DEBE sustituir la etiqueta.
- **FR-163** [Solicitud]: El foco DEBE ser visible en todos los controles, en ambos temas, y el orden de tabulación DEBE seguir el orden visual. Selectores, listas, chips y calendarios DEBEN poder abrirse, recorrerse, elegirse y cerrarse con teclado, devolviendo el foco al control.
- **FR-164** [Solicitud]: Los mensajes de error DEBEN estar en español, junto al campo, asociados a él para lectores de pantalla y decir qué corregir. NO DEBEN depender solo del color. Lo digitado se conserva.
- **FR-165** [Solicitud]: A 390 y 360 px, las barras de filtros y formularios DEBEN reacomodarse sin desplazamiento horizontal de la página, sin textos cortados, sin superposiciones y con objetivos táctiles de al menos 24 × 24 px (WCAG 2.2 AA, 2.5.8).
- **FR-166** [Solicitud]: Textos, bordes de controles, foco y errores DEBEN cumplir los contrastes de WCAG 2.2 AA en tema claro y oscuro.
- **FR-167** [Solicitud]: Los ajustes de este bloque NO DEBEN cambiar reglas de negocio: valores por defecto (incluido D13), límites de rango, validaciones, cálculos, permisos y contenido de reportes de cada módulo.

### Trazabilidad documental

| Tema | Fuente | Tratamiento |
|------|--------|-------------|
| Incidencia sin ticket | Solicitud; cambia 010 FR-010 y FR-012 | FR-101 a FR-107, US1 |
| Registro unificado y apertura posterior | Solicitud; 010 FR-016, FR-036, FR-061 | FR-108 a FR-114, US2 |
| Control de tickets sin cambios | 010 FR-070 a FR-077 | FR-115 |
| Conteo en Tablero y gestión | Solicitud; 010 FR-080 a FR-086 | FR-116 a FR-118, US6 |
| Informe semanal oficial | Solicitud; cambia 005 FR-010, FR-011, FR-031 y 006 FR-012, FR-020 | FR-120 a FR-137, US3 |
| Reconocimiento del histórico | Solicitud; 006 FR-020 como antecedente | FR-120 a FR-126, US4 |
| 0 % y caídas | Solicitud; 005 FR-006, FR-007, FR-016; 006 FR-008 | FR-140 a FR-146, US5 |
| Selector de semanas | Solicitud; 005 FR-030 | FR-150 a FR-153, US7 |
| Controles coherentes | Solicitud; DESIGN.md; 005 FR-036; 010 FR-064 | FR-160 a FR-167, US8 |

### Conformidad constitucional

- **Principio I**: esta especificación precede a cualquier cambio. No se implementa nada en esta etapa.
- **Principio II**: las reglas nuevas (incidencia sin ticket, criterios de reconocimiento, revisión de ambiguos, 0 % y selector de semanas) quedan escritas aquí. Los valores propuestos quedaron confirmados el 2026-11-30 ([Confirmado]).
- **Principio III**: si el plan requiere cambios de esquema, se harán con migraciones nuevas. El reconocimiento del histórico NO DEBE reescribir migraciones aplicadas.
- **D06 y D07**: las incidencias sin ticket y las lecturas semanales siguen referidas al conector por posición y al equipo original.
- **D09**: no cambia. El Excel semanal sigue leyendo todas sus hojas por la excepción vigente.
- **D12**: los reportes nuevos usan nombres actuales. Los emitidos no cambian.
- **D13**: los valores iniciales de período de Consumo y del reporte de gestión no cambian (FR-167).
- **Cambios al PRD**: los cuatro cambios de la sección correspondiente DEBEN registrarse como CC-PRD-012 en `documents/control-cambios-prd.md` antes de implementar.

### Key Entities *(include if feature involves data)*

- **Incidencia sin ticket**: novedad registrada ya cerrada, sin ticket. Tiene elemento afectado (con conector o puesto cuando aplica), tipo, origen, descripción, hora del aviso, resultado («Resuelta» o «Sin acción requerida»), acción realizada, confirmación y hora de la solución (si es «Resuelta») o motivo (si es «Sin acción requerida»), evidencias opcionales, autor y estado (Sin ticket · Resuelta, Sin ticket · Sin acción requerida, Anulada o Convertida). No tiene número de ticket.
- **Conversión a ticket**: vínculo entre una incidencia sin ticket y el ticket abierto desde ella, con autor, momento y número asignado. Conserva el registro original como gestión previa.
- **Lectura de informe semanal oficial**: lectura de un conector para una semana de referencia cerrada, validada y reconocida conforme a FR-120. Conserva porcentaje, estados, horas de Enerlink o «Horario real no informado», fuente y lote.
- **Caso semanal en revisión**: par conector-semana con motivo (duplicado, sin semana de referencia, semana incoherente), lecturas implicadas, decisión, justificación, autor y momento.
- **Método del indicador**: «Porcentaje informado por Enerlink» o «Uptime calculado con minutos de la semana calendario exacta».
- **Resumen de reconocimiento**: resultado del reconocimiento histórico por semana y motivo.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-101**: Un analista registra una incidencia sin ticket en menos de 90 segundos. Los ejemplos de aceptación (ESTACIÓN 1 puesto 2, detención remota desde Wallbox y una falsa alarma «Sin acción requerida») y una incidencia de otro tipo y clase de elemento se registran sin consumir ningún número.
- **SC-102**: Con cualquier combinación de tickets e incidencias sin ticket, la secuencia de números de ticket no tiene huecos causados por registros sin ticket.
- **SC-103**: Abrir un ticket desde una incidencia sin ticket deja exactamente una fila en el «Registro» y conserva el 100 % de los datos y evidencias del registro original en la cronología.
- **SC-104**: Los promedios, denominadores y conteos de tickets del Tablero y del reporte de gestión son iguales con y sin incidencias sin ticket en el período. El conteo de sin ticket coincide entre tablero, PDF y Excel.
- **SC-105**: El 100 % de las lecturas históricas que cumplen FR-120 aparece como «Informe semanal oficial» y en la tendencia, sin cambios en sus valores, fechas, fuente ni historial, y sin nuevas validaciones.
- **SC-106**: Cero lecturas en revisión (duplicadas, sin semana o incoherentes) entran en una cifra oficial antes de una decisión explícita, y cero se fusionan, borran o eligen automáticamente.
- **SC-107**: Cero informes emitidos antes del reconocimiento cambian su contenido o su huella.
- **SC-108**: En los escenarios de prueba, una persona identifica en menos de 10 segundos si una cifra es «Informe semanal oficial», semana calendario exacta o provisional, y su método.
- **SC-109**: En el conjunto de prueba de US5, las dos semanas consecutivas al 0 % aparecen como 0,00 % y la semana sin registro como «Sin medición» en el 100 % de las vistas y reportes.
- **SC-110**: Un gráfico con un solo informe semanal oficial muestra un punto visible y legible en los cinco anchos de referencia y en ambos temas.
- **SC-111**: La captura de «Últimas 24 horas» registra una lectura con su intervalo real, rotulada «Últimas 24 horas» y fuera de la serie semanal.
- **SC-112**: En el tablero de Uptime, una persona cambia de semana en no más de dos acciones con puntero o con teclado, y el selector cabe sin desplazamiento horizontal a 360 px.
- **SC-113**: El 100 % de las pantallas del inventario de FR-160 cumple FR-161 a FR-166 a 1440, 1024, 768, 390 y 360 px, en tema claro y oscuro, y con navegación solo por teclado.
- **SC-114**: Las regresiones de Consumo, Inventario, Intermitencias, Uptime, Incidencias, Informes y Usuarios conservan el 100 % de sus resultados de negocio esperados tras los ajustes visuales.

## Assumptions

- Para una captura con los cuatro estados y sin porcentaje informado, el porcentaje que resulta de los tiempos que Enerlink entrega para su ventana se considera porcentaje del informe. No se convierte por ello en semana calendario exacta.
- La hora de la solución y su propuesta automática se añaden para ordenar y auditar el caso. No generan indicadores de tiempo.
- «Puesto» equivale a la posición del conector en el inventario (D06).
- SARC no se comunica con Enerlink ni con Wallbox: las acciones remotas las hace el analista en esas plataformas y SARC solo las registra (010 FR-095).
- El reconocimiento del histórico se prueba primero en una base desechable con una copia representativa. Su aplicación en producción es una etapa posterior a la implementación y requiere aprobación.
- El sistema de diseño vigente (`DESIGN.md`) y los patrones de Consumo e Inventario son la referencia visual. Esta feature corrige inconsistencias, no rediseña módulos.
- Los cinco anchos de referencia son 360, 390, 768, 1024 y 1440 px, como en 005 y 006.
- Quedan fuera: integración con Enerlink, Wallbox o WhatsApp; carga automática de semanas consecutivas; nuevos tipos de incidencia; cambios en las referencias de tiempo; la campana de notificaciones; y nuevos gráficos en los reportes de incidencias.
