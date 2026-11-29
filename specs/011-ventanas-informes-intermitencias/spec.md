# Feature Specification: Ventanas e informes de intermitencias KIA

**Feature**: `011-ventanas-informes-intermitencias`

**Feature Branch**: `main` (rama existente; este comando no crea ni cambia ramas)

**Created**: 2026-11-29

**Status**: Aclarada y planificada. Clarifications del 2026-11-29, plan técnico en `plan.md` y tareas en `tasks.md`, sin implementación. Las contradicciones halladas en `/speckit-analyze` quedaron resueltas el mismo día.

**Input**: Feature 011 de SARC, «Ventanas e informes de intermitencias KIA». La vista Ventanas pasa de una lista de ventanas a una tabla de una fila por fecha operativa y cargador, con pares «Inicio N / Fin N» como en el Excel operativo; las ventanas que cruzan la medianoche se reparten entre los días que ocupan; la pestaña Ventanas gana los informes «Informe PDF» y «Excel»; y el Tablero retira el indicador «Días-equipo» y mejora la lectura de los cinco indicadores restantes. Fuentes revisadas: Constitución 1.2.0, especificación 008 (`specs/008-intermitencias-kia/spec.md`), `sarc-frontend/DESIGN.md` y `PRODUCT.md`, el libro `documents/plantillas/Intermitencias 25-11-2026_27-11-2026.xlsx` (distribución de columnas), y la vista Ventanas y el Tablero vigentes. Las dos capturas de pantalla citadas en la solicitud (vista actual de Ventanas y lectura de los indicadores del Tablero) no estaban disponibles para esta redacción; el comportamiento vigente se tomó de la aplicación y el código. No define tablas, migraciones, endpoints ni estructura de código.

## Referencia: el Excel operativo

El libro de referencia tiene una hoja con una fila por fecha y cargador. Sus columnas son: Fecha, Código cargador, Nombre cargador, Comentario, cinco pares Inicio 1 / Fin 1 a Inicio 5 / Fin 5 y Total inactivo. Las horas son horas de reloj sin fecha y el total es una duración. La muestra de 25 a 27 de noviembre de 2026 usa los cinco pares completos en algunas filas, y una fila cuya primera ventana empieza a las 00:00 y termina a las 12:36, que es el tramo de un día de una ventana que venía del día anterior. Esta feature adopta esa forma de lectura para la vista y los informes, pero sin el tope de cinco pares: aparecen todos los que existan.

Los nombres y códigos reales de los cargadores se omiten de esta especificación: el repositorio es público y esos códigos autorizan la carga. Los ejemplos usan cargadores ficticios.

## Clarifications

### Session 2026-11-29

Las cuatro primeras se tomaron en la redacción con criterio razonable. El reparto y el filtro por día del tramo los fija la solicitud original, y el orden de filas lo ratificó el responsable del producto el 2026-11-29. El comentario por par sigue la regla de la redacción. Las preguntas quinta a séptima se resolvieron en `/speckit-clarify`, y la octava a la décima se ratificaron al revisar el plan. Las tres últimas (undécima a decimotercera) resuelven contradicciones halladas en `/speckit-analyze`: aplican el requisito normativo ya escrito (US3-3, FR-006, FR-021, FR-003 y US4-1) y no amplían el alcance.

- Q: ¿La vista y los informes cuentan «días» por la fecha de inicio de la ventana o por los días que ocupa? → A: Por los días que ocupa en la zona America/Guayaquil. Una ventana que cruza la medianoche aporta un tramo a cada día.
- Q: ¿Qué rango de fechas actúa como filtro? → A: Se filtra por día operativo del tramo, no por la fecha de inicio de la ventana. Quien filtra solo el 26 ve el tramo del 26 de una ventana que empezó el 25.
- Q: ¿En qué orden se presentan las filas? → A: Fecha operativa ascendente (como el Excel de referencia), luego nombre actual del cargador y luego código; el desempate final (códigos nulos al final e identidad del punto) está en FR-005. Vista, PDF y Excel usan el mismo orden.
- Q: ¿Cómo se muestra el comentario cuando una fila tiene varias ventanas? → A: Si todas las ventanas de la fila tienen el mismo comentario, se muestra una vez. Si difieren, cada comentario va precedido del número de su par. Se muestra según la regla de la pregunta siguiente.
- Q: ¿Quién puede ver la columna Comentario en la vista Ventanas y en los informes PDF y Excel? → A: Todos los roles ven el comentario de las ventanas confirmadas. Solo Administrador y Analista ven el de las ventanas no confirmadas. Un informe archivado que contenga comentarios de ventanas no confirmadas se bloquea para quien no sea editor (FR-027).
- Q: ¿Cuál es el tamaño de letra mínimo aceptable en el PDF antes de pasar los pares a un bloque de continuación? → A: 6 pt. Ningún texto del cuerpo de la tabla baja de 6 pt; si los pares no caben a ese tamaño, continúan en otro bloque.
- Q: ¿El tope de 50.000 se cuenta en ventanas completas o en tramos diarios? → A: En ventanas distintas con algún tramo dentro del rango y de los estados elegidos, igual que la spec 008 FR-041a. Los tramos no se cuentan.
- Q: ¿Se retira «Días-equipo» solo de la pantalla y los informes, o también de la respuesta de la API del Tablero? → A: También de la API: ningún rol lo recibe, ni por acceso directo (FR-033).
- Q: ¿Qué ocurre si se pide un informe de Ventanas cuyos filtros no devuelven filas? → A: Se rechaza con el mensaje «No hay ventanas con estos filtros», sin generarlo ni archivarlo (US3-10).
- Q: ¿Qué tamaño de letra usa el PDF cuando los pares se parten en bloques de continuación? → A: 7 pt. El mínimo de 6 pt queda como piso solo si ni un par cabe a 7 pt (FR-026).
- Q: ¿Un editor ve las ventanas anuladas sin elegirlas en el filtro de estados? → A: Sí. Sin selección, el editor ve todos los estados que puede consultar, anuladas incluidas, como hace hoy la vista Ventanas (US3-3, FR-006). Las anuladas conservan su estado «Anulada» y no suman a ningún total.
- Q: ¿El PDF puede recortar un comentario largo? → A: No. La vista, el PDF y el Excel muestran el comentario completo; en el PDF salta de línea dentro de su celda (FR-021, FR-023).
- Q: ¿Cuántos pares se muestran si ninguna fila tiene más de cinco ventanas? → A: Los de la fila con más ventanas, sin completar hasta cinco con pares vacíos (FR-003, US4-1).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Leer las ventanas como una fila por fecha y cargador (Priority: P1)

Como persona que consulta las intermitencias de los puntos KIA, quiero ver una sola fila por fecha operativa y cargador con todas sus ventanas en pares horizontales de inicio y fin, para leer el día de cada cargador de un vistazo, como en el Excel operativo, sin recorrer una lista de ventanas sueltas.

**Why this priority**: Es el núcleo de la feature. Los informes (US3) y el reparto por días (US2) se apoyan en esta forma de agrupar. Con solo esta historia ya se reemplaza la lectura actual por la del Excel.

**Independent Test**: Con un cargador que tenga siete ventanas confirmadas en un día y otro con dos, abrir Ventanas y comprobar que cada uno ocupa una sola fila, con siete y dos pares en orden cronológico, el total inactivo confirmado correcto y todas las horas consultables.

**Acceptance Scenarios**:

1. **Given** un cargador con siete ventanas confirmadas en un día, **When** se abre Ventanas con ese día, **Then** hay una sola fila para ese cargador y esa fecha, con los pares «Inicio 1 / Fin 1» a «Inicio 7 / Fin 7» en orden cronológico, y ninguna ventana queda sin mostrar ni oculta tras un tope de cinco.
2. **Given** una fila, **When** se lee, **Then** muestra en este orden: fecha, código, nombre actual del cargador, el comentario cuando corresponda y esté autorizado (FR-023), los pares, y el total inactivo confirmado de la fila en h:mm junto con sus minutos.
3. **Given** el nombre de un cargador que cambió después del hecho, **When** se consulta un día anterior al cambio, **Then** la fila muestra el nombre actual (D12). La etiqueta registrada en la fecha del hecho sigue disponible en el detalle de la ventana.
4. **Given** una fila con más pares de los que caben en el ancho de la pantalla, **When** la persona se desplaza horizontalmente, **Then** la fecha, el código y el nombre permanecen visibles y la persona siempre sabe a qué fecha y cargador pertenecen las horas que ve.
5. **Given** cualquier ancho de pantalla de 360 a 1440 píxeles y los temas claro y oscuro, **When** se usa la vista, **Then** no hay superposiciones ni acciones inaccesibles. En pantallas estrechas, donde Consumo usa tarjetas, cada grupo de fecha y cargador se presenta como una tarjeta con su lista de pares.
6. **Given** unos filtros que producen más grupos de fecha y cargador de los que caben en una página, **When** se pasa de página, **Then** cada grupo aparece completo en una sola página, nunca partido entre dos, y el contador de la paginación cuenta grupos, no ventanas. Todos los grupos del filtro se alcanzan recorriendo las páginas.
7. **Given** los filtros vigentes (punto KIA por nombre o código, primer día, último día incluido y, para quien puede, estado), **When** se aplican, **Then** actúan como hoy sobre la fila resultante y se conservan al cambiar de página.
8. **Given** la fecha y hora del corte, **When** se abre la vista, **Then** el corte es visible, para poder comparar la vista con un informe emitido del mismo corte.

---

### User Story 2 - Repartir las ventanas que cruzan la medianoche entre los días que ocupan (Priority: P1)

Como persona que revisa un día concreto, quiero que una ventana que empieza un día y termina al siguiente aporte a cada día solo el tiempo que le corresponde, para que los totales diarios sean correctos y filtrar un solo día muestre únicamente lo que ocurrió en él.

**Why this priority**: Sin el reparto, la fila de un día incluiría tiempo de otro día y los totales por fila no coincidirían con los del Excel operativo. Es una regla de cálculo que gobierna la vista y los informes.

**Independent Test**: Registrar una ventana confirmada del 25 a las 23:50 al 26 a las 00:20 y consultar con ambos días, solo el 25 y solo el 26. Verificar 10, 20 y 30 minutos según corresponda, y que el detalle conserva el inicio y el fin reales.

**Acceptance Scenarios**:

1. **Given** una ventana confirmada del 25 a las 23:50 al 26 a las 00:20, **When** se consultan ambos días, **Then** el 25 muestra un tramo de 23:50 a 24:00 con 10 minutos y el 26 muestra un tramo de 00:00 a 00:20 con 20 minutos. La ventana sigue siendo una sola.
2. **Given** esa misma ventana, **When** se filtra solo el 26, **Then** la fila del 26 muestra el tramo de 20 minutos y no aparece fila del 25.
3. **Given** esa misma ventana, **When** se filtra solo el 25, **Then** la fila del 25 muestra el tramo de 10 minutos y no aparece fila del 26.
4. **Given** un tramo, **When** se muestra, **Then** indica si continúa el día siguiente (termina a las 24:00) o si viene del día anterior (empieza a las 00:00), para distinguir un límite de día de una hora real de inicio o de fin.
5. **Given** el detalle de la ventana, **When** se abre, **Then** conserva y muestra el inicio y el fin reales con fecha completa, su duración total y sus tramos diarios.
6. **Given** una ventana que ocupa más de dos días, **When** se consulta, **Then** cada día intermedio aporta un tramo de 00:00 a 24:00 de 1.440 minutos, y la suma de todos los tramos es la duración total.
7. **Given** una ventana abierta, **When** se consulta, **Then** sus tramos llegan hasta el día del corte, el tramo del día del corte indica que el cierre sigue pendiente, y su duración provisional se identifica como provisional. Si el filtro termina antes del día del corte, el último tramo visible indica que la ventana continúa al día siguiente.
8. **Given** una ventana cuyo tramo cae dentro de un día y cuyo estado no es Confirmada, **When** se consulta, **Then** conserva su estado visible y no suma al total inactivo confirmado.
9. **Given** el mismo filtro y el mismo corte, **When** se comparan la vista, el PDF y el Excel, **Then** aplican exactamente el mismo reparto por días y muestran los mismos tramos.

---

### User Story 3 - Descargar el informe PDF y el Excel desde Ventanas (Priority: P1)

Como persona autorizada, quiero descargar desde la pestaña Ventanas un informe PDF y un Excel con las ventanas que estoy viendo, para presentarlas o enviarlas por correo sin reconstruir el dato a mano.

**Why this priority**: SARC termina en un informe emitido y archivado (`PRODUCT.md`). Una vista nueva que no pueda emitirse no cumple el propósito del producto. Es P1 porque la solicitud la ubica en el mismo alcance que la vista y el reparto.

**Independent Test**: Con un filtro que abarque varias páginas de la vista, descargar el PDF y el Excel desde la página 1 y desde la última, y comprobar que, para un mismo corte, ambas descargas contienen el conjunto completo con los mismos tramos y totales; solo difieren el identificador, la hora de emisión y la huella de cada archivo. Cotejar contra la vista.

**Acceptance Scenarios**:

1. **Given** la pestaña Ventanas, **When** se abre, **Then** ofrece las acciones «Informe PDF» y «Excel», con el mismo patrón visual que las acciones de informe del Tablero y de Consumo.
2. **Given** unos filtros activos que abarcan varias páginas de la vista, **When** se descarga cualquiera de los dos informes desde cualquier página, **Then** el informe contiene el conjunto completo que corresponde a los filtros y a los permisos de quien descarga, no solo la página visible.
3. **Given** un editor con varios estados seleccionados en el filtro, **When** descarga, **Then** el informe incluye exactamente esos estados. Sin selección, incluye todos los estados que el editor puede consultar.
4. **Given** una persona sin rol Administrador ni Analista, **When** descarga, **Then** el informe contiene solo ventanas confirmadas y nada de la información restringida a editores.
5. **Given** el encabezado de cualquiera de los dos informes, **When** se lee, **Then** incluye la identidad corporativa de SARC, el título, el período consultado, el alcance (los puntos elegidos o «Todos los puntos KIA», con la regla de nombres y códigos de la spec 008 FR-038), los filtros aplicados incluida la selección de estados, la zona horaria America/Guayaquil y la fecha de corte.
6. **Given** cada fila del informe, **When** se lee, **Then** muestra fecha, código, nombre actual del cargador, comentario cuando corresponda y esté autorizado, los pares numerados de inicio y fin con el estado de cada ventana, y el total inactivo confirmado de la fila.
7. **Given** un informe descargado, **When** se emite, **Then** queda archivado con su alcance, filtros, estados, corte y huella, siguiendo el flujo vigente de emisión y archivo de SARC, y las correcciones posteriores no lo modifican.
8. **Given** un informe archivado que contiene comentarios o ventanas que no son confirmadas, **When** lo solicita después una persona sin permiso sobre esos datos, **Then** el acceso se bloquea con una explicación y la opción de emitir uno nuevo autorizado, como en la spec 008 FR-040.
9. **Given** un conjunto que supera el tope de ventanas por informe, **When** se pide un informe, **Then** se rechaza con una explicación y sin generarlo ni archivarlo, en lugar de entregar un informe truncado en silencio.
10. **Given** unos filtros que no devuelven filas, **When** se pide un informe, **Then** la petición se rechaza con el mensaje «No hay ventanas con estos filtros», no se genera ni se archiva ningún documento, y la vista deshabilita o explica las acciones de informe mientras no haya filas.

---

### User Story 4 - Excel con pares ampliables y encabezados fijos (Priority: P2)

Como analista que trabaja los datos en Excel, quiero que el Excel use tantos pares de columnas como necesiten los datos y mantenga visibles los encabezados y las columnas de identificación, para filtrar, ordenar y sumar sin pelearme con el formato.

**Why this priority**: Pule el uso del Excel de US3. El informe ya cumple sin esta comodidad.

**Independent Test**: Descargar un Excel donde un cargador tiene nueve ventanas en un día y comprobar que hay nueve pares de columnas, que los encabezados y las tres columnas de identificación siguen visibles al desplazarse, y que fechas, horas y duraciones se pueden usar en fórmulas.

**Acceptance Scenarios**:

1. **Given** un conjunto cuyo grupo mayor tiene N ventanas, **When** se descarga el Excel, **Then** tiene exactamente N pares de columnas «Inicio 1 / Fin 1» a «Inicio N / Fin N», sin pares vacíos adicionales, y el orden de columnas sigue el libro de referencia: Fecha, Código, Nombre, Comentario, los pares y el total confirmado, con una columna de estado por par junto a él.
2. **Given** el Excel, **When** la persona se desplaza, **Then** la fila de encabezados y las columnas Fecha, Código y Nombre permanecen visibles.
3. **Given** las celdas del Excel, **When** se usan en fórmulas, **Then** las fechas son fechas, las horas son horas y las duraciones son duraciones reconocibles por Excel, no texto. El total inactivo confirmado coincide con la suma de los tramos de ventanas confirmadas de su fila.
4. **Given** un tramo que termina a las 24:00 porque la ventana continúa al día siguiente, o que empieza a las 00:00 porque viene del día anterior, **When** se abre en Excel, **Then** la hora es utilizable en cálculos y el límite de día queda identificado con el mismo marcador que en la vista.
5. **Given** el encabezado del libro, **When** se lee, **Then** incluye las mismas cifras de alcance, filtros, zona horaria y corte que el PDF.

---

### User Story 5 - PDF apaisado con bloques de continuación (Priority: P2)

Como persona que imprime o envía el PDF, quiero que cuando los pares no quepan en una página con letra legible el informe continúe en bloques que repitan la identificación, para que ninguna hora quede ilegible ni sin dueño.

**Why this priority**: Un PDF con letra diminuta o con pares cortados es inutilizable. Solo importa cuando hay muchas ventanas por fila, que es el caso excepcional pero ya existente (la spec 008 admite más de cinco).

**Independent Test**: Generar un PDF con un cargador de doce ventanas en un día y comprobar que el documento continúa en bloques, con numeración consecutiva de pares, encabezados y datos de identificación repetidos, y cada par de inicio y fin junto.

**Acceptance Scenarios**:

1. **Given** el informe PDF, **When** se genera, **Then** es apaisado y usa la presentación corporativa de los informes de SARC (logos, tipografía, colores y pie de página vigentes).
2. **Given** un conjunto en que todos los pares caben con letra legible, **When** se genera, **Then** cada fila aparece en una sola línea sin bloques de continuación.
3. **Given** un conjunto en que algún grupo tiene más pares de los que caben, **When** se genera, **Then** los pares restantes pasan a bloques de continuación posteriores. La numeración es consecutiva a través de los bloques (el segundo bloque empieza en el par siguiente al último del primero), y cada bloque repite el encabezado de columnas y la fecha, el código y el nombre de cada fila.
4. **Given** cualquier bloque, **When** se lee, **Then** cada par de inicio y fin permanece junto: nunca un inicio al final de un bloque y su fin al principio del siguiente.
5. **Given** un grupo repartido en varios bloques, **When** se lee, **Then** el total inactivo confirmado aparece una sola vez, en el último bloque de ese grupo, y los bloques se rotulan como continuación para que la persona entienda que el grupo sigue.
6. **Given** el conjunto autorizado, **When** se genera el PDF, **Then** contiene todas las ventanas de ese conjunto: ninguna se omite, se trunca ni se resume.
7. **Given** cualquier página del PDF, **When** se genera, **Then** ningún texto del cuerpo de la tabla tiene menos de 6 pt.

---

### User Story 6 - Tablero sin «Días-equipo» y con indicadores legibles (Priority: P2)

Como persona que consulta el Tablero de Intermitencias, quiero que el indicador «Días-equipo» desaparezca y que los cinco indicadores restantes se lean completos en cualquier pantalla, para no tener un indicador de poco valor ni cifras separadas de su unidad ni etiquetas cortadas.

**Why this priority**: Es una mejora de lectura y de contenido del Tablero, independiente de la vista Ventanas y de los informes de Ventanas. Aporta valor por sí sola.

**Independent Test**: Abrir el Tablero en 360, 390, 768, 1024 y 1440 píxeles en tema claro y oscuro con un rol de cada tipo, y comprobar que hay cinco indicadores, ninguno es «Días-equipo», cada cifra está junto a su unidad y cada etiqueta se lee completa. Emitir PDF y Excel desde el Tablero y buscar «Días-equipo».

**Acceptance Scenarios**:

1. **Given** el Tablero, **When** lo abre cualquier rol, **Then** muestra exactamente cinco indicadores oficiales: tiempo confirmado fuera de línea, cargadores afectados, ventanas completas, equipos recurrentes (3 o más días) y promedio por ventana. No aparece «Días-equipo» ni su cifra.
2. **Given** los cinco indicadores, **When** el ancho disponible cambia, **Then** la cuadrícula se redistribuye según ese ancho (más columnas si hay espacio, menos si no) sin dejar huecos desproporcionados ni una columna que desborde.
3. **Given** un indicador con unidad (por ejemplo «h» o «min»), **When** se muestra, **Then** la cifra y su unidad permanecen en la misma línea y nunca se separan al partir el renglón.
4. **Given** cualquiera de las cinco etiquetas, **When** se muestra, **Then** se lee completa, sin truncarla con puntos suspensivos ni cortar palabras, a cualquier ancho de 360 a 1440 píxeles.
5. **Given** los temas claro y oscuro, **When** se muestra el Tablero, **Then** cifras y etiquetas cumplen el contraste exigido por la spec 008 FR-049 y se usa el estilo de las tarjetas de indicadores de Consumo y Uptime.
6. **Given** un informe PDF o Excel emitido desde el Tablero a partir de esta feature, **When** se lee su resumen ejecutivo, sus indicadores, sus tablas y sus notas de metodología, **Then** no aparece «Días-equipo», «día-equipo» ni su cifra en ningún lugar, y el resumen ejecutivo no menciona ese concepto.
7. **Given** un informe emitido antes de esta feature que contiene «Días-equipo», **When** se vuelve a descargar del archivo, **Then** su contenido es idéntico byte a byte al emitido y su huella no cambia.
8. **Given** el significado y el cálculo de los cinco indicadores restantes, **When** se comparan cifras de un mismo período antes y después de la feature, **Then** son idénticas.

---

### User Story 7 - Los permisos por rol se conservan (Priority: P1)

Como responsable del producto, quiero que la nueva vista y los nuevos informes respeten los permisos vigentes, para no abrir información restringida al reorganizar la pantalla.

**Why this priority**: Una regresión de permisos expone información restringida. Es transversal y bloquea la publicación.

**Independent Test**: Para cada combinación de roles, consultar la vista y descargar PDF y Excel, y comprobar que el contenido corresponde al rol, también por acceso directo a la descarga.

**Acceptance Scenarios**:

1. **Given** una persona con solo Gerente, Supervisor o Asistente, **When** consulta Ventanas o descarga un informe, **Then** ve y recibe únicamente ventanas confirmadas, sin selector de estados, sin duración provisional y sin detalle operativo, justificaciones ni observaciones. Ven el comentario de las ventanas confirmadas.
2. **Given** un Administrador o Analista, **When** consulta y descarga, **Then** puede elegir estados y ver ventanas abiertas, por revisar, de prueba y anuladas, cada una con su estado visible.
3. **Given** una persona sin permiso para estados no confirmados, **When** pide por acceso directo un informe con esos estados, **Then** se ignora o rechaza la petición y recibe solo lo que corresponde a su rol.
4. **Given** el acceso al detalle de una ventana, **When** lo abre cada rol, **Then** recibe lo mismo que recibe hoy: los editores ven el historial de revisiones y los demás roles el nivel de detalle permitido hoy.
5. **Given** un rol que se retira a una persona, **When** hace la siguiente consulta o descarga, **Then** el acceso cambia de inmediato (spec 008 FR-007).
6. **Given** la disponibilidad estimada de prueba de la spec 008, **When** se emiten informes de Ventanas, **Then** no la incluyen, y el Tablero la conserva con las reglas de la spec 008 FR-006.

---

### Edge Cases

- **Cargador con seis o más ventanas en un día**: todas se muestran en la vista, el PDF y el Excel. No existe tope de pares (spec 008 FR-010).
- **Ventana que cruza la medianoche con ambos días en el filtro, solo el primero o solo el segundo**: se reparte como en US2. Solo el día filtrado produce fila.
- **Ventana de varios días**: cada día intermedio aporta un tramo de 1.440 minutos; los tramos suman la duración total.
- **Ventana abierta**: se muestra desde su inicio hasta el día del corte, con duración provisional identificada y el cierre indicado como pendiente. No suma al total confirmado.
- **Ventana abierta que empezó antes del primer día del filtro**: el primer día filtrado muestra su tramo desde las 00:00 con la marca de que viene del día anterior.
- **Ventana abierta cuyo día del corte queda fuera del filtro**: el último día filtrado muestra su tramo hasta las 24:00 con la marca de que continúa al día siguiente y con la duración provisional. El cierre pendiente se indica en el tramo del día del corte, que aparece cuando el filtro incluye ese día.
- **Estados mezclados en un mismo grupo** (confirmada y por revisar el mismo día para el mismo cargador): ambos pares aparecen, cada uno con su estado. Solo el tramo confirmado suma al total inactivo confirmado.
- **Grupo sin ningún tramo confirmado** (solo abiertas, por revisar o de prueba): la fila existe para quien puede verla, con total inactivo confirmado de 0:00, y sus pares conservan el estado.
- **Un grupo cuyo conjunto no tiene ventanas para quien consulta** (por ejemplo, un rol limitado a confirmadas): no aparece fila vacía.
- **Fecha o cargador con nombre cambiado o cargador desactivado**: aparece con su nombre actual. Si está desactivado o eliminado lógicamente, conserva su historial y se muestra sin romper la fila.
- **Ventanas anuladas**: no suman a nada. Solo las ven los editores, con su estado «Anulada»: aparecen cuando el editor no elige estados (todos los que puede consultar, como hoy) o cuando elige «Anulada». Los demás roles nunca las ven.
- **Ventanas que se solapan con una anulada**: las anuladas no participan en la regla de no solapamiento de la spec 008 FR-014, así que en una fila pueden coexistir pares que se solapan. Se ordenan con la regla de FR-005 y cada uno conserva su estado.
- **Dos ventanas con la misma hora de inicio** o ventanas consecutivas pegadas (fin igual al inicio siguiente): se ordenan cronológicamente por inicio; en caso de empate, por fin y luego por identidad estable, de modo que el orden sea el mismo en la vista, el PDF y el Excel.
- **Tramo que termina a las 24:00 en un día y empieza a las 00:00 en el siguiente**: cada uno se identifica como límite de día, no como una hora real de inicio o de fin.
- **Conjunto de resultados que cambia entre dos páginas** (alguien registra una ventana mientras se pagina): la paginación sigue contando grupos completos. El informe usa el conjunto del corte en que se emite.
- **Conjunto extenso**: más de cincuenta grupos o más de diez pares por fila no degradan la lectura (desplazamiento horizontal con identificación fija, bloques en PDF, columnas ampliadas en Excel). Un filtro que abarca más de 50.000 ventanas distintas se rechaza también en la vista, con la indicación de acotar el período o elegir menos puntos, con el mismo tope del informe (FR-028).
- **Rango vacío o fecha inválida** (primer día posterior al último, o fuera de límites): el filtro vigente ya lo rechaza o corrige; esta feature no cambia esa validación.
- **Informe de un conjunto que supera el tope**: se rechaza con explicación, sin archivar nada (US3-9).
- **Tablero con un período sin ventanas confirmadas**: sigue mostrando el estado vacío de la spec 008, con los cinco indicadores en su estado vacío o sin datos según hoy, sin «Días-equipo».
- **Columna «Días afectados» del Top 10 y del detalle por cargador**: no es el indicador «Días-equipo». Es un dato por cargador con significado propio y se conserva. Solo se retira el indicador agregado «Días-equipo» y las frases que lo mencionan.
- **«Equipos recurrentes»**: se calcula por puntos con tiempo confirmado en 3 o más días calendario distintos. No depende de «Días-equipo» y no cambia.

## Requirements *(mandatory)*

### Functional Requirements

#### Vista Ventanas: una fila por fecha operativa y cargador

- **FR-001**: La vista Ventanas DEBE presentar una fila por cada combinación de fecha operativa y cargador KIA que tenga al menos un tramo visible para quien consulta. La fecha operativa es el día de calendario en America/Guayaquil.
- **FR-002**: Cada fila DEBE mostrar, en este orden, la fecha, el código del cargador, el nombre actual del cargador (D12), el comentario cuando corresponda y esté autorizado (con la regla de FR-023, completo y sin fijarse al desplazar), los pares «Inicio N / Fin N» de sus ventanas en orden cronológico, y el total inactivo confirmado de la fila en h:mm junto con sus minutos.
- **FR-003**: La vista NO DEBE limitar el número de pares por fila. Las columnas de pares DEBEN crecer con el grupo que más ventanas tenga en la página o el conjunto mostrado.
- **FR-004**: Cada par DEBE rotular su número, su hora de inicio y su hora de fin del tramo del día, y cuando la ventana no sea confirmada DEBE mostrar su estado con texto legible. El estado NO DEBE depender solo del color (spec 008 FR-049).
- **FR-005**: Las filas DEBEN ordenarse por fecha operativa ascendente, luego por nombre actual del cargador (sin distinguir mayúsculas ni tildes), luego por código (los puntos sin código, al final) y por último por la identidad interna del punto. Dentro de una fila, los pares DEBEN ordenarse por inicio y, en empate, por fin y por una identidad estable. Vista, PDF y Excel DEBEN usar el mismo orden.
- **FR-006**: La vista DEBE conservar los filtros actuales: punto KIA elegido por nombre o código, primer día, último día incluido y, solo para quien puede, la selección de estados. Los filtros DEBEN actuar sobre el día operativo de cada tramo (FR-013) y no sobre el día de inicio de la ventana.
- **FR-007**: La paginación DEBE contar grupos de fecha y cargador, no ventanas, y DEBE mantener completo cada grupo en una sola página. El tamaño de página conserva las opciones actuales. Todos los grupos del filtro DEBEN alcanzarse recorriendo las páginas.
- **FR-008**: En pantallas amplias, la identificación de la fila (fecha, código y nombre) DEBE permanecer visible al desplazarse horizontalmente. En pantallas estrechas DEBE presentarse cada grupo como una tarjeta con su fecha, su cargador, su comentario autorizado, su lista de pares y su total, en consonancia con las tarjetas de Consumo.
- **FR-009**: La vista DEBE conservar el acceso al detalle de cada ventana desde su par, con las mismas restricciones por rol vigentes. El detalle DEBE mostrar el inicio y el fin reales con fecha completa, la duración total, el estado y los límites de cada tramo diario (US2-5).
- **FR-010**: La vista DEBE mostrar la fecha y hora del corte con que se calcularon las cifras.
- **FR-011**: La vista DEBE conservar sus estados de carga, vacío y error con mensajes en español y una acción de reintento, y los permisos por rol (FR-029 a FR-031).
- **FR-012**: La vista DEBE cumplir los criterios de accesibilidad de la spec 008 FR-049 (WCAG 2.2 AA, nombres accesibles, foco visible, teclado, contraste, no depender del color) y su diseño responsive a 360, 390, 768, 1024 y 1440 píxeles en tema claro y oscuro. La tabla DEBE reutilizar los componentes, tipografía, espaciado e iconografía del sistema de diseño de SARC, sin estilos propios.

#### Reparto por días operativos

- **FR-013**: Cada ventana DEBE repartirse entre los días operativos que ocupa, en America/Guayaquil, con inicio inclusivo y fin exclusivo de cada día. La ventana sigue siendo un solo evento; el reparto solo define sus tramos diarios.
- **FR-014**: La duración de cada tramo DEBE calcularse en minutos enteros, y la suma de los tramos de una ventana DEBE ser exactamente su duración total (spec 008 FR-009 y FR-013).
- **FR-015**: Un tramo que termina a las 24:00 porque la ventana continúa al día siguiente, o que empieza a las 00:00 porque la ventana viene del día anterior, DEBE identificar ese límite como límite de día, y no como hora real de inicio o de fin de la ventana, tanto en la vista como en los informes. Una ventana cuyo inicio o fin real es exactamente las 00:00 no lleva esa marca en ese extremo, y una que termina exactamente a las 00:00 no produce tramo en el día siguiente.
- **FR-016**: Una ventana abierta DEBE repartirse desde su inicio hasta el día del corte. Su tramo final DEBE indicar que el cierre sigue pendiente, y su duración DEBE identificarse como provisional.
- **FR-017**: Un filtro de fechas DEBE incluir los tramos cuyo día cae dentro del rango, aunque la ventana haya empezado antes del primer día o termine después del último día. Un filtro que abarca un solo día DEBE mostrar únicamente los tramos de ese día.
- **FR-018**: El total inactivo confirmado de una fila DEBE sumar únicamente los tramos de ventanas Confirmadas de esa fecha y ese cargador. Las ventanas Abiertas, Por revisar, de Prueba, Anuladas y demás no confirmadas NO DEBEN sumar a ese total, conservan su estado visible y, cuando corresponda, su duración provisional identificada como tal (spec 008 FR-011 y FR-012).
- **FR-019**: El criterio de reparto DEBE ser idéntico en la vista, el PDF y el Excel.

#### Informes PDF y Excel desde Ventanas

- **FR-020**: La pestaña Ventanas DEBE ofrecer las acciones «Informe PDF» y «Excel», con el patrón de las acciones de informe del Tablero y de Consumo.
- **FR-021**: Cada descarga DEBE contener el conjunto completo que corresponde a los filtros activos y a los permisos de quien la pide, incluida la selección de estados, independientemente de la página de la vista. Los informes NO DEBEN truncar ni resumir ese conjunto.
- **FR-022**: Los informes DEBEN usar la presentación corporativa vigente de los informes de SARC e incluir: el título, el período consultado, el alcance (con la regla de nombres y códigos de la spec 008 FR-038), los filtros aplicados incluida la selección de estados, la zona horaria y la fecha de corte.
- **FR-023**: Cada fila de los informes DEBE mostrar la fecha, el código, el nombre actual, el comentario cuando corresponda y esté autorizado, los pares numerados de inicio y fin con el estado de las ventanas, y el total inactivo confirmado. Si todas las ventanas visibles de una fila tienen el mismo comentario, este se muestra una vez; una ventana sin comentario no coincide con una que lo tiene. Si difieren, cada comentario va precedido del número de su par, y las ventanas sin comentario no aportan texto. El comentario se muestra completo en la vista y en ambos informes, sin recortarlo; en el PDF salta de línea dentro de su celda. El comentario de una ventana confirmada lo ven todos los roles; el de una ventana no confirmada, solo Administrador y Analista, en la vista y en los informes.
- **FR-024**: Los informes DEBEN incluir un resumen con el número de filas, de ventanas y de tramos, y el total inactivo confirmado del conjunto, con las cifras de apertura y de revisión que la spec 008 FR-038 ya presenta por separado para lo no oficial, sin mezclarlas con lo confirmado.
- **FR-025**: En el Excel, los pares de columnas DEBEN ampliarse conforme a los datos (US4-1). La fila de encabezados y las columnas Fecha, Código y Nombre DEBEN permanecer visibles al desplazarse. Las fechas, las horas y las duraciones DEBEN estar en formatos utilizables por Excel en cálculos, filtros y ordenamientos.
- **FR-026**: En el PDF apaisado, cuando todos los pares no quepan con una letra de al menos 6 pt, el documento DEBE pasar a 7 pt (6 pt solo si ni un par cabe a 7 pt) y continuar en bloques de continuación con numeración consecutiva de pares, repitiendo los encabezados y los datos de identificación (fecha, código y nombre). Cada par de inicio y fin DEBE permanecer junto. El total inactivo confirmado de un grupo repartido DEBE aparecer una sola vez, en el último bloque del grupo. El PDF DEBE incluir todas las ventanas del conjunto autorizado.
- **FR-027**: La emisión DEBE seguir el flujo vigente de emisión y archivo de SARC: cada informe DEBE archivarse con su alcance, filtros, selección de estados, corte y huella, y las correcciones posteriores NO DEBEN modificarlo. El acceso posterior a un informe archivado DEBE respetar los permisos sobre los datos que contiene; un original con información restringida para quien lo solicita DEBE bloquearse con una explicación y la opción de emitir uno nuevo autorizado (spec 008 FR-040).
- **FR-028**: Para unos mismos filtros, un mismo conjunto de permisos y un mismo corte, la vista, el PDF y el Excel DEBEN coincidir en los tramos mostrados, en su reparto por día y en los totales confirmados. Un informe DEBE rechazarse, sin generarlo ni archivarlo, cuando supere el tope de 50.000 ventanas por informe de la spec 008 FR-041a, con el mismo mensaje. El tope cuenta ventanas distintas con algún tramo en el rango y en los estados elegidos, no tramos diarios.

#### Permisos

- **FR-029**: Todos los roles autenticados DEBEN poder consultar Ventanas, pero quien no tenga Administrador ni Analista DEBE ver solo ventanas confirmadas, sin selector de estados, sin duración provisional y sin detalle operativo (spec 008 FR-004 y FR-005).
- **FR-030**: Administrador y Analista DEBEN poder consultar todos los estados y descargar informes con la selección de estados que elijan.
- **FR-031**: La autorización DEBE aplicarse en cada consulta y descarga, no solo ocultando acciones. Una petición directa de estados no permitidos NO DEBE devolver datos no permitidos. Los permisos efectivos DEBEN calcularse con los roles vigentes (spec 008 FR-007).
- **FR-032**: Los informes de Ventanas NO DEBEN incluir la disponibilidad estimada de prueba ni UID/PUK ni URL OCPP (spec 008 FR-006 y FR-038).

#### Tablero de Intermitencias

- **FR-033**: El Tablero DEBE retirar el indicador «Días-equipo» para todos los roles. Los indicadores oficiales DEBEN ser: tiempo confirmado fuera de línea, cargadores afectados, ventanas completas, equipos recurrentes (3 o más días) y promedio por ventana. Esta feature sustituye la lista de indicadores de la spec 008 FR-033 y el escenario 1 de su US4 en lo que se refiere a «Días-equipo».
- **FR-034**: Los informes PDF y Excel emitidos a partir de esta feature, tanto desde el Tablero como desde Ventanas, NO DEBEN contener «Días-equipo» ni «día-equipo» en el resumen ejecutivo, los indicadores, las tablas ni las notas de metodología, ni su cifra. El resumen ejecutivo y las notas DEBEN reformularse sin ese concepto y sin dejar frases incompletas.
- **FR-035**: La columna «Días afectados» por cargador (Top 10, detalle por cargador, porcentaje de días del período) y el indicador «Equipos recurrentes» NO DEBEN modificarse ni retirarse.
- **FR-036**: Los informes ya emitidos y archivados NO DEBEN modificarse, reemitirse ni recalcularse: conservan su contenido original, su huella y su acceso, aunque mencionen «Días-equipo».
- **FR-037**: La cuadrícula de los cinco indicadores DEBE redistribuirse según el ancho disponible, mantener cada cifra junto a su unidad en la misma línea, y permitir leer completas las etiquetas, sin truncarlas ni cortar palabras, en 360, 390, 768, 1024 y 1440 píxeles y en temas claro y oscuro. DEBE conservar el estilo de las tarjetas de indicadores del sistema de diseño de SARC.
- **FR-038**: El significado y el cálculo de los cinco indicadores restantes DEBEN permanecer idénticos a la spec 008. Comparando un mismo período y corte antes y después de esta feature, sus cifras NO DEBEN cambiar.
- **FR-039**: La mejora de presentación del Tablero NO DEBE alterar la apariencia ni el comportamiento de los tableros de Consumo, Inventario, Uptime ni Incidencias.

#### Aditividad, auditoría y publicación

- **FR-040**: La feature DEBE ser aditiva: NO DEBE modificar datos de ventanas, correcciones, importaciones, disponibilidad estimada, informes emitidos ni los módulos de Usuarios, Inventario, Consumo, Uptime e Incidencias. La spec 008 conserva todas sus reglas de captura, importación, revisión y confirmación.
- **FR-041**: Cada emisión de informe de Ventanas DEBE quedar en la auditoría del sistema, sin registrar secretos (spec 008 FR-052).
- **FR-042**: La feature DEBE publicarse por el flujo vigente de verificación, versión candidata y publicación aprobada de la Feature 007. Cualquier cambio de esquema DEBE ser una migración nueva (principio III).

### Trazabilidad documental

- **Constitución 1.2.0**: principios I a III. Decisiones aplicables:
  - D12: nombres actuales en vista e informes nuevos, sin tocar copias archivadas (FR-002, FR-036);
  - D09: no aplica, la feature no importa archivos;
  - D13 y D14: no se aplican.

  No se requiere enmienda constitucional.
- **Especificación 008**: esta feature la complementa y no la reemplaza. Sustituye únicamente la lista de indicadores oficiales de FR-033, el escenario 1 de US4 y las menciones de «días-equipo» de FR-038, FR-039 y de su resumen ejecutivo (FR-033, FR-034 de esta spec). Conserva FR-004 a FR-007, FR-010, FR-011, FR-013, FR-038 a FR-041a, FR-048 a FR-052 y los escenarios de sus US1 a US6 no mencionados aquí.
- **PRD v1.1**: RF-005 y RF-RPT-07 a RF-RPT-11. La retirada de «Días-equipo» y la nueva forma de lectura de Ventanas DEBEN registrarse en el control de cambios del PRD (`documents/control-cambios-prd.md`) en la fase de planificación, por tratarse de una decisión funcional que modifica lo que aprobó la spec 008.
- **Pendientes de conciliación**: ninguno.

### Key Entities *(include if feature involves data)*

- **Ventana de intermitencia**: intervalo fuera de línea de un punto KIA (spec 008). Conserva su inicio y su fin reales, su duración total y su estado. No cambia en esta feature.
- **Tramo diario**: parte de una ventana que cae en un día operativo. No es un evento propio. Tiene el día, la hora de inicio y la de fin dentro de ese día, los minutos y las marcas de límite de día o de cierre pendiente. Su estado es el de su ventana.
- **Fila de ventanas**: grupo de tramos de un mismo cargador y una misma fecha operativa. Tiene el total inactivo confirmado, que solo suma tramos de ventanas confirmadas.
- **Informe de ventanas emitido**: documento PDF o Excel archivado con su alcance, filtros, estados, corte y huella, que no cambia con correcciones posteriores y cuyo acceso respeta los permisos sobre los datos que contiene.
- **Indicador oficial del Tablero**: cifra oficial de intermitencias con su unidad. Pasan a ser cinco.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: En el conjunto de prueba, el 100 % de las ventanas del conjunto autorizado aparece en la vista, el PDF y el Excel, incluida una fila con seis o más ventanas, sin tope de cinco.
- **SC-002**: Para una ventana del 25 a las 23:50 al 26 a las 00:20, la consulta de ambos días muestra 10 y 20 minutos, la del 25 muestra 10, y la del 26 muestra 20. Los tramos de cualquier ventana suman exactamente su duración total en el 100 % de los casos de prueba.
- **SC-003**: Con los mismos filtros, permisos y corte, el 100 % de los tramos, del reparto por día y de los totales confirmados coincide entre la vista, el PDF y el Excel.
- **SC-004**: Con un resultado de más de tres páginas en la vista, el informe descargado desde la primera y desde la última página, con un mismo corte, contiene los mismos tramos y totales y el 100 % de los grupos del filtro; solo difieren el identificador, la hora de emisión y la huella de cada archivo. La paginación nunca parte un grupo entre dos páginas.
- **SC-005**: Una persona identifica a qué fecha y cargador pertenece cualquier hora de la tabla, en cualquier posición de desplazamiento horizontal, en menos de 5 segundos y sin errores en una revisión con diez filas de más de cinco pares.
- **SC-006**: En el 100 % de las pruebas por rol, quienes no tienen Administrador ni Analista reciben únicamente ventanas confirmadas y ninguna información restringida, en la vista y en los informes, también por acceso directo.
- **SC-007**: Cero informes emitidos a partir de esta feature, desde el Tablero o Ventanas, contienen «Días-equipo» o «día-equipo»; cero informes archivados antes de la feature cambian su contenido o su huella.
- **SC-008**: En el 100 % de los anchos de 360, 390, 768, 1024 y 1440 píxeles y en los dos temas, los cinco indicadores del Tablero se leen completos, con la cifra junto a su unidad, sin desbordamiento ni etiquetas truncadas. Las cifras de los cinco indicadores no cambian respecto de antes de la feature.
- **SC-009**: Un PDF con un grupo de doce ventanas se genera en bloques de continuación con numeración consecutiva, encabezados y datos de identificación repetidos, cada par junto, sin letra por debajo de 6 pt y con todas las ventanas incluidas.
- **SC-010**: Las pruebas de regresión de autenticación, usuarios, Inventario, Consumo, Uptime, Incidencias, informes emitidos y de la propia spec 008 conservan el 100 % de sus resultados esperados, y la publicación pasa por el flujo aprobado sin pérdida de datos de producción.

## Assumptions

- Esta feature cambia la lectura, el reparto por día y los informes de ventanas; no cambia cómo se capturan, importan, corrigen ni confirman las ventanas (spec 008).
- El tope por informe de la spec 008 FR-041a (50.000 ventanas) se aplica también a los informes de Ventanas, para evitar documentos truncados (FR-028).
- Los cinco pares del Excel de referencia son los datos de esa muestra y no un límite. La vista, el PDF y el Excel muestran tantos pares como tenga la fila con más ventanas (en la vista, la de la página), sin completar hasta cinco con pares vacíos (FR-003, US4-1).
- Las tres columnas de identificación son Fecha, Código y Nombre; el comentario no se fija al desplazarse. La columna de estado por par del Excel y la etiqueta de estado del par en la vista y el PDF se consideran parte de la presentación de cada par.
- La fecha de corte de un informe es el momento en que se emite, en America/Guayaquil. Una ventana abierta se extiende hasta ese corte.
- «Pantallas estrechas» son las que hoy Consumo trata como móviles; no se define un nuevo punto de corte.
- La retirada de «Días-equipo» no elimina ningún dato de la base ni cambia los datos consultables; solo deja de presentarse y de calcularse como indicador agregado en las salidas nuevas.
- La disponibilidad estimada de prueba y sus informes, el registro, la importación, la revisión y las operaciones sobre ventanas de la spec 008 quedan fuera de alcance.
- Quedan fuera de alcance el envío de informes por correo, la edición de ventanas desde la nueva tabla y cualquier cambio en los tableros de otros módulos.
- Una revisión visual con una persona de los cinco anchos y los dos temas sigue siendo un seguimiento aceptado, igual que en la spec 008, hasta que haya una sesión de verificación con datos reales.
