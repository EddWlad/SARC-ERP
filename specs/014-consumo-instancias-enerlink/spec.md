# Feature Specification: Feature 014 — Importación de Consumo por instancia de Enerlink

**Feature Branch**: `codex/014-consumo-instancias-enerlink`. Base limpia en `origin/main` (`b1400a2`), con el mismo código de producto que la versión publicada `2026.11.29-53-8deb205`.

**Created**: 2026-12-01

**Status**: Draft

**Input**: Solicitud de la Feature 014 para distinguir las cargas de Autoeastern, JAC Ecuador y KIA Ecuador, proteger un período de 2026 y conservar las cifras y el historial de Consumo.

En la revisión de producción se encontraron 33.324 sesiones de Enerlink con instancia vacía. La entrega corrige la identificación de las nuevas importaciones. La conciliación de esas sesiones se reserva para una fase posterior.

## Clarifications

### Session 2026-12-01

- Q: ¿Qué debe hacer SARC si una carga de Enerlink coincide por nombre de activo y de cargador con un único equipo, pero esa asociación del inventario nunca se verificó para el portal seleccionado? → A: Dejar la carga pendiente de vinculación hasta que una persona con permisos vigentes verifique la asociación del equipo para ese portal. Las asociaciones sin portal requieren verificación explícita para usarse en nuevas importaciones.
- Q: Si el revisor confirma que una fila nueva de Enerlink corresponde a una carga ya registrada que está fuera de los totales, ¿qué registro debe conservarse como referencia para contabilizarla? → A: Conservar la sesión original y su estado. La fila entrante se marca como duplicada y queda fuera de las cifras oficiales. Cualquier revisión pendiente se resuelve en el registro original mediante su flujo vigente.

### Enmienda 2026-12-02

El analista carga a día caído. Las sesiones cuyo inicio declarado es el 1 de diciembre de 2026 se pueden importar desde su archivo original, incluido un archivo cuyo lote anterior se descartó. La vista previa agrupa los filtros y resume el bloqueo por fechas. El cambio de portal se despliega al solicitarlo y Coincidencias usa los mismos filtros de listado que los demás módulos.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Importar y contabilizar cargas del portal correcto (Priority: P1)

Como analista de Consumo, quiero elegir el portal de cada lote de Enerlink y comprobar su procedencia para que sus cargas se cuenten en el equipo correcto, incluso si otro portal usa el mismo ID externo.

**Por qué tiene esta prioridad**. Una colisión de IDs entre portales puede omitir cargas válidas y alterar los indicadores de cada equipo y del total global.

**Prueba independiente**. Importar por archivo y por pegado para cada portal y contrastar las cifras de dos cargadores con un mismo ID externo.

**Escenarios de aceptación**

1. **Dada** una nueva importación de Enerlink por archivo o por pegado, **cuando** el analista abre el flujo, **entonces** la instancia comienza vacía, el flujo exige elegir explícitamente una sola opción entre Autoeastern, JAC Ecuador y KIA Ecuador antes de obtener la vista previa y la opción figura en la vista previa, en la confirmación y en el historial del lote aplicado. Una nueva importación comienza con el selector vacío aunque la anterior haya usado la misma modalidad. (FR-001, FR-002)
2. **Dadas** dos cargas distintas del mismo período con ID `8362`, con 20 kWh de Autoeastern en el cargador A y 30 kWh de JAC Ecuador en el B, ambos con su asociación verificada para el portal correspondiente, **cuando** quedan validadas, **entonces** el filtro por A muestra una sesión y 20 kWh, el filtro por B muestra una sesión y 30 kWh, y el global muestra dos sesiones y 50 kWh. Volver a importar ambos archivos en sus portales de origen mantiene esas cifras. Repetir la prueba en un período histórico permitido y en 2027. (FR-003, FR-004, FR-006, FR-012)
3. **Dado** un libro con datos Enerlink en más de una hoja, **cuando** el analista lo importa, **entonces** la instancia seleccionada se aplica a las filas de la primera hoja, que son las únicas que se leen. (FR-002)

---

### User Story 2 - Proteger las sesiones del período cerrado (Priority: P1)

Como analista de Consumo, quiero saber qué filas caen en el período protegido para corregir el rango antes de volver a confirmar el lote.

**Por qué tiene esta prioridad**. La protección debe cubrir el lote completo, incluidos los pendientes creados antes de activar la Feature 014.

**Prueba independiente**. Presentar lotes con las cuatro fechas de borde y confirmar y reintentar lotes pendientes con fechas protegidas.

**Escenarios de aceptación**

1. **Dadas** sesiones válidas en lotes separados con fecha de inicio del 30 de junio, el 1 de julio, el 30 de noviembre y el 1 de diciembre de 2026, **cuando** se intenta aplicar cada lote, **entonces** se pueden confirmar los del 30 de junio y el 1 de diciembre, y los otros dos quedan bloqueados. Se usa el día de inicio declarado por Enerlink conforme al criterio de Consumo, incluso si en Ecuador o en UTC corresponde a otro día, o si el término cae en otro período. (FR-009)
2. **Dado** un lote con filas válidas de fechas permitidas y al menos una del período protegido, **cuando** se revisa y se intenta confirmar, **entonces** se identifican las filas protegidas con su fecha y el rango correspondiente, se indica cómo preparar un lote corregido y se aplican cero filas, incluidas las que individualmente serían válidas. (FR-010)
3. **Dado** un lote pendiente creado antes del cambio con al menos una fila protegida, **cuando** se intenta confirmar o reintentar, **entonces** se aplica el mismo bloqueo y se aplican cero filas, incluso si el lote carece de instancia. Si el lote anterior contiene solo fechas permitidas y carece de instancia, se exige la selección explícita y la revisión de la nueva vista previa antes de aplicar filas. (FR-011)
4. **Dado** un lote anterior a la activación que falló después de incorporar parte de sus filas, **cuando** se reintenta, **entonces** las sesiones guardadas conservan sus datos, instancia e historial. Si el lote original contiene una fecha protegida, el intento aplica cero filas adicionales. Si todas las fechas son admisibles, la revisión con la instancia elegida permite continuar solo con las filas faltantes. Si falla la preparación de la nueva vista previa, el analista puede reanudarla para el mismo lote sucesor. Hasta revisar y confirmar la vista previa, se aplican cero filas adicionales. (FR-002, FR-011, FR-012)

---

### User Story 3 - Resolver duplicados, cambios e identidades ambiguas (Priority: P1)

Como analista o revisor autorizado, quiero distinguir los duplicados del mismo portal, los cambios de una sesión y las posibles coincidencias físicas entre portales, para resolverlos sin sumar cargas dos veces ni atribuirlas a otro equipo por error.

**Por qué tiene esta prioridad**. Ampliar la identidad por portal debe conservar los controles de revisión y de vinculación al inventario.

**Prueba independiente**. Con una sesión ya registrada, probar un ID repetido, una reimportación idéntica, un cambio de energía o de cargador y una carga coincidente procedente de otro portal. Probar también dos equipos con nombres de origen iguales.

**Escenarios de aceptación**

1. **Dado** un ID repetido en un lote de una instancia, o una sesión ya guardada que se reimporta sin cambios para ese mismo cargador e instancia, **cuando** se revisa y se confirma el lote, **entonces** se detecta el duplicado y queda una sola sesión contabilizada. Una reimportación idéntica de una sesión eliminada lógicamente conserva su estado y aporta cero al total. (FR-004)
2. **Dada** una sesión guardada en una instancia, **cuando** el mismo ID llega con energía distinta en el mismo cargador, **entonces** la propuesta sigue la revisión y aprobación vigentes. Si llega con otro cargador, aparece «Cambian de cargador» y se conserva la sesión guardada hasta una reasignación explícita conforme al flujo vigente. Seleccionar una instancia por sí solo produce cero cambios en la sesión existente. (FR-005)
3. **Dada** una fila de Enerlink sin asociación verificada para el portal elegido o con más de un equipo candidato en ese portal, **cuando** se revisa la vinculación, **entonces** queda pendiente, muestra el motivo y los valores de origen y aporta cero a las cifras oficiales. Esto incluye el caso de un único equipo asociado al par sin portal o con verificación solo en otro portal. Después de verificar la asociación en el portal elegido, el flujo vigente vincula la fila si el par completo normalizado identifica allí a un único equipo. (FR-006, FR-012)
4. **Dada** una carga ya registrada, **cuando** llega desde otro portal una fila con el mismo equipo verificado, conector e instante de inicio, con el mismo ID o con otro, **entonces** la fila entrante queda en revisión y agrega cero sesiones y cero kWh a las cifras oficiales mientras está pendiente. La revisión muestra el término y la energía comparables cuando ambos están informados. El revisor autorizado puede confirmar que es un duplicado o acreditar que son cargas distintas. El caso sigue pendiente si falta evidencia para decidir. (FR-007, FR-008)
5. **Dada** una sesión histórica con instancia vacía, **cuando** una nueva fila tiene el mismo ID externo con evidencia de una carga distinta, **entonces** la fila entrante continúa con las validaciones habituales y la sesión anterior conserva su instancia vacía. Si la nueva fila coincide con ella en equipo verificado, conector e inicio, la nueva fila queda en revisión sin sumar al total. (FR-003, FR-007, FR-012)
6. **Dada** una fila que queda pendiente por equipo ambiguo, **cuando** se resuelve el vínculo y aparece una coincidencia física con otra instancia, **entonces** la fila pasa a revisión y aporta cero a las cifras oficiales hasta que se resuelva esa coincidencia. Si la vinculación posterior es de una sesión histórica sin instancia y una carga con instancia ya cuenta, se retiene la propuesta de vínculo y la histórica sigue sin sumar. Si la histórica se vinculó primero, la carga con instancia queda en revisión. Si dos lotes con la misma coincidencia se confirman simultáneamente, como máximo se contabiliza uno antes de revisar el otro. (FR-006–FR-008, FR-012)
7. **Dado** el mismo par de nombres de activo y cargador verificado para dos equipos distintos, cada uno en su propio portal, **cuando** se importa una fila de cada portal, **entonces** cada fila se vincula al equipo verificado para su portal, incluso si los nombres difieren en mayúsculas, tildes o espacios. (FR-006)
8. **Dada** una sesión guardada que está pendiente de aprobación o dada de baja, **cuando** el revisor confirma que una fila de otro portal corresponde a la misma carga, **entonces** la sesión original conserva su identificador, estado e historial, y la fila entrante queda marcada como duplicada. La resolución y la reimportación idéntica agregan cero sesiones y cero kWh oficiales. Cualquier aprobación pendiente se tramita en la sesión original mediante el flujo vigente. (FR-008, FR-012)

---

### User Story 4 - Conservar cifras históricas y el flujo de Wallbox (Priority: P1)

Como usuario del tablero y de los informes de Consumo, quiero seguir consultando las sesiones ya guardadas y sumar las nuevas cuando cumplan las reglas vigentes.

**Por qué tiene esta prioridad**. La activación debe preservar las cifras de referencia y el uso de Wallbox.

**Prueba independiente**. Comparar el mismo conjunto histórico antes y después de activar la feature, con iguales filtros, permisos y corte. Repetir un recorrido representativo de Wallbox.

**Escenarios de aceptación**

1. **Dado** un conjunto ya guardado que incluye sesiones Enerlink con instancia vacía, **cuando** se activa la feature y se consulta el mismo corte con los mismos filtros y permisos sin incorporar cargas nuevas en la comparación, **entonces** el tablero y los informes muestran el mismo conteo y los mismos kWh, por equipo y en el global, incluidos los filtros que cubren el período protegido. Los registros conservan identificador interno, instancia actual, fechas, cargador, estado, kWh e historial. (FR-012)
2. **Dadas** nuevas sesiones Enerlink pendientes o validadas, **cuando** se consultan el tablero y los informes con los mismos filtros, permisos y corte, **entonces** las cifras oficiales incluyen una vez las sesiones elegibles en sus equipos y en el global. Las pendientes de revisión o de vinculación aportan cero a las cifras oficiales. (FR-012)
3. **Dado** un lote Wallbox válido con una sesión iniciada durante el período protegido para Enerlink, **cuando** se usa el flujo vigente de Wallbox, **entonces** se mantiene el funcionamiento de su importación, detección de duplicados, atribución de fecha y consulta. La instancia Enerlink es ajena a ese flujo. (FR-013)

### Edge Cases

- **Instancia omitida o inválida**. El lote Enerlink queda sin confirmar hasta que el analista elija una de las tres opciones admitidas. Si corrige la instancia de un lote pendiente, debe revisar una vista previa generada con la nueva selección.
- **Identidad externa y equipo**. Se conservan el ID y los nombres de origen. La coincidencia de un solo nombre no resuelve el equipo. La vinculación automática requiere un único equipo verificado para el portal seleccionado con el par completo de activo y cargador. Un par verificado sin portal o solo para otro portal deja la fila pendiente de vinculación.
- **Comparación física con datos faltantes**. El término o la energía ausentes se indican como tales. La coincidencia de equipo verificado, conector e inicio sigue siendo motivo de revisión. Se muestran las discrepancias de término o energía cuando son comparables. Una coincidencia de la hora textual con distinto desplazamiento de origen requiere comprobar si se trata del mismo instante.
- **Confirmaciones simultáneas o reintentos**. Con un conjunto elegible idéntico, la concurrencia no debe sumar dos veces una carga de la misma instancia. Si dos lotes de instancias distintas presentan la misma coincidencia física, como máximo una carga puede quedar contabilizada automáticamente y la otra queda en revisión.
- **Fechas protegidas con otros motivos de revisión**. Una fila protegida con inicio legible bloquea todo el lote incluso si aparece como duplicada o pendiente de vinculación. Las fechas ilegibles conservan el tratamiento de importación vigente y carecen de una fecha válida para confirmar esa fila.
- **Cambios del inventario**. Si una vinculación que era única deja de serlo antes de aplicar el lote, la fila queda pendiente de vinculación.
- **Vinculación masiva interrumpida**. Si la operación falla, se conservan los vínculos y las revisiones ya guardados. Al volver a ejecutarla, se procesan las pendientes restantes sin repetir resultados aplicados.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**. SARC debe exigir al analista autorizado que elija explícitamente una sola instancia de Enerlink, entre Autoeastern, JAC Ecuador y KIA Ecuador, para cada lote por archivo o por pegado. El selector debe empezar vacío en cada nueva importación. La elección es obligatoria para preparar y confirmar el lote.
- **FR-002**. SARC debe aplicar la elección a todas las filas del lote y mostrar la misma instancia en la vista previa, en el paso de confirmación y en el historial del lote. Un cambio de elección antes de confirmar requiere una nueva vista previa. Si falla su preparación tras crear un lote sucesor, SARC debe permitir reanudar la preparación del mismo sucesor con el mismo original e instancia. La confirmación sigue bloqueada hasta revisar la nueva vista previa. De un libro, solo la primera hoja aporta filas al lote, conforme a D09.
- **FR-003**. La identidad de una nueva sesión Enerlink debe combinar plataforma, instancia elegida e ID externo con la comparación vigente para ese identificador, que se conserva en su forma original. Distintas cargas de distintas instancias pueden tener el mismo ID externo y sus propios vínculos de equipo. La regla rige para los períodos históricos admitidos y para 2027 y años posteriores. Un ID compartido por sí solo carece de valor para determinar una coincidencia física entre portales o con una sesión de instancia vacía.
- **FR-004**. Dentro de una instancia, SARC debe detectar el ID repetido en un lote según el tratamiento vigente. Una reimportación idéntica debe conservar una única sesión, incluso al reintentar o confirmar lotes concurrentes. Deben respetarse las correcciones aprobadas y las eliminaciones lógicas, con resolución explícita de discrepancias según el flujo vigente.
- **FR-005**. Para un ID ya guardado en la misma instancia, los cambios deben mantener los pasos vigentes de revisión y aprobación. Si la propuesta cambia el cargador, SARC debe mostrar «Cambian de cargador» y conservar el vínculo guardado hasta que se ejecute la reasignación explícita y autorizada del flujo vigente. La selección de instancia por sí sola carece de efectos sobre sesiones guardadas.
- **FR-006**. Una fila debe vincularse automáticamente al aplicar el lote solo si el par completo de activo y cargador corresponde a un único equipo con asociación de inventario verificada para la instancia seleccionada. Se conservan los valores originales y la equivalencia por mayúsculas, tildes y espacios repetidos o exteriores conforme a D05. SARC debe permitir a una persona con los permisos vigentes de gestión de identidades verificar una asociación para un portal concreto. Un mismo par puede corresponder a equipos distintos en distintos portales. Si la asociación carece de verificación para el portal seleccionado, o ese portal tiene más de un equipo candidato, la fila debe quedar pendiente de vinculación con motivo y valores de origen disponibles. Elegir el portal del lote no verifica por sí solo ninguna asociación. Las vinculaciones guardadas conservan su historial.
- **FR-007**. En cada nueva importación con instancia, SARC debe señalar para revisión la fila que coincide con una carga registrada de otra instancia en equipo verificado, conector e instante de inicio. La comprobación también considera una sesión registrada de instancia vacía cuando existen esos elementos de identificación física. Si ambas filas informan término o energía, la revisión debe indicar la coincidencia o discrepancia de cada dato comparable. Los valores ausentes deben distinguirse de los valores conocidos, incluido 0 kWh. El control debe aplicarse antes de contabilizar la fila entrante, incluso si primero estuvo pendiente de vinculación. Si una vinculación posterior de una sesión histórica sin instancia identifica una coincidencia con una sesión de instancia informada, SARC debe revisar la propuesta de vínculo antes de contabilizarla. La sesión histórica conserva su instancia y su vínculo previo mientras se revisa la propuesta. Las confirmaciones y vinculaciones simultáneas deben preservar ese control antes de que ambas filas se contabilicen.
- **FR-008**. Una posible coincidencia física debe aportar cero a las cifras oficiales mientras esté pendiente. El revisor autorizado debe poder registrar la resolución con su justificación, autor y fecha. Si se confirma que es la misma carga, SARC debe marcar como duplicada la fila entrante o la propuesta de vinculación y conservar la sesión de referencia, su estado y su historial, aunque esté excluida de los totales. Si la propuesta corresponde a una sesión histórica sin instancia, el rechazo del vínculo conserva esa sesión y su estado, y la misma propuesta sigue excluida. Una reimportación idéntica mantiene ese resultado. Cualquier revisión de elegibilidad se tramita en el registro original según el flujo vigente. Si se acredita que son cargas distintas, la fila entrante puede contabilizarse al cumplir las demás validaciones. Una revisión inconclusa mantiene la fila pendiente.
- **FR-009**. SARC debe habilitar las importaciones Enerlink con fecha de inicio del 1 de enero al 30 de junio de 2026 inclusive y desde el 1 de diciembre de 2026 inclusive. Debe proteger temporalmente del 1 de julio al 30 de noviembre de 2026 inclusive. La fecha aplicable a cada fila es la de inicio declarada por Enerlink conforme al criterio vigente de Consumo. El término y la fecha de importación carecen de efecto sobre este control.
- **FR-010**. Si el lote Enerlink contiene una fila con fecha de inicio protegida, SARC debe bloquear la confirmación del lote completo y aplicar cero filas. Debe identificar cada fila protegida, su fecha de inicio y el rango protegido, y explicar cómo preparar un lote que contenga solo sesiones de fechas admisibles.
- **FR-011**. SARC debe volver a comprobar la protección y la instancia al confirmar o reintentar lotes Enerlink pendientes creados antes de la activación. La presencia de una fila protegida en el lote original impide aplicar filas adicionales. Para continuar con un lote previo sin instancia y con fechas permitidas, el analista debe seleccionar una instancia y revisar la vista previa con esa selección. Si el lote ya incorporó filas antes del cambio, el reintento debe preservar esas sesiones y limitar cualquier aplicación posterior a las filas faltantes.
- **FR-012**. La activación debe preservar el identificador interno, instancia, fechas, cargador, estado, kWh e historial de todas las sesiones guardadas, incluidas las de instancia vacía. El tablero y los informes deben seguir consultándolas según los filtros y reglas de elegibilidad vigentes. Cada nueva carga elegible se cuenta una vez en su equipo y en el global. Se conserva el tratamiento de pendientes y observaciones de energía (D10) y se redondea cada lectura conocida a tres decimales de kWh, con los valores a la mitad redondeados hacia arriba, antes de comparar y sumar (D11). Se mantienen los nombres actuales del equipo en informes nuevos, los informes archivados, el período inicial del mes corriente y los empates del ranking de energía (D12–D14).
- **FR-013**. Wallbox debe conservar su flujo de importación, validación, detección de duplicados, atribución temporal y contabilización. La selección de instancia y la protección temporal de Enerlink se aplican exclusivamente a las importaciones de Enerlink.

### Key Entities *(include if feature involves data)*

- **Instancia Enerlink**. Portal de origen de las sesiones del lote. Autoeastern, JAC Ecuador o KIA Ecuador.
- **Lote de importación**. Conjunto de filas aportadas por archivo o pegado, con procedencia, instancia seleccionada, estado y resultados de confirmación.
- **Sesión de carga**. Registro con identificador interno, plataforma, instancia si consta, ID externo, equipo, conector, inicio, término y kWh cuando estén informados, estado e historial.
- **Equipo de inventario**. Cargador con conectores y asociaciones de inventario. En las nuevas importaciones de Enerlink, una asociación verificada para un portal vincula el par de nombres de origen con el equipo correspondiente a ese portal.
- **Revisión de posible duplicado**. Caso que relaciona una fila entrante con la carga coincidente, las evidencias de comparación y la decisión autorizada.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**. En las seis combinaciones de portal y modalidad de ingreso, el analista elige una instancia desde un selector vacío y puede verificarla en los tres puntos del recorrido: vista previa, confirmación e historial. Los intentos sin selección aplican cero filas. (US1; FR-001, FR-002)
- **SC-002**. En cada período de prueba permitido del escenario `8362`, A muestra 1 sesión y 20 kWh, B muestra 1 sesión y 30 kWh, y el global muestra 2 sesiones y 50 kWh. Reimportar los dos archivos agrega 0 sesiones y 0 kWh. (US1; FR-003, FR-004, FR-012)
- **SC-003**. Se pueden confirmar 2 de los 4 lotes válidos de borde, los del 30 de junio y 1 de diciembre de 2026. El 100 % de las filas protegidas del conjunto de prueba se identifica y sus lotes aplican 0 filas, incluidos un lote mixto y los intentos de confirmación y reintento de lotes previos. Si un lote protegido se aplicó parcialmente antes del cambio, el reintento aplica 0 filas adicionales y preserva el 100 % de las sesiones ya guardadas. Un analista de prueba puede preparar un lote con solo fechas admisibles a partir del mensaje. (US2; FR-009–FR-011)
- **SC-004**. En el 100 % de los casos de prueba sin asociación verificada para el portal, con equipo ambiguo o con una coincidencia física pendiente, la fila entrante agrega 0 sesiones y 0 kWh oficiales. En la prueba con el mismo par verificado para un equipo por portal, las 2 filas se vinculan a sus respectivos equipos. Los casos de cambios de cargador mantienen el vínculo anterior hasta la reasignación explícita. El conjunto de prueba cubre la resolución como duplicado, como cargas distintas y como pendiente. Confirmar el duplicado de una sesión excluida y volver a importar la misma fila agrega 0 sesiones y 0 kWh y conserva el estado de la original. (US3; FR-005–FR-008)
- **SC-005**. Con el mismo conjunto histórico, filtros, permisos y corte, la diferencia antes y después de la activación es de 0 sesiones y 0 kWh en el tablero y los informes, por equipo y en el global. El 100 % de los registros históricos comparados conserva los atributos indicados en FR-012. El recorrido representativo de Wallbox produce el mismo resultado antes y después. (US4; FR-012, FR-013)

## Assumptions

- **Alcance de la protección**. Las fechas anteriores al 1 de enero de 2026 conservan la admisibilidad vigente. La protección del intervalo indicado permanece hasta una decisión posterior.
- **Casos con instancia vacía**. Las 33.324 sesiones identificadas en producción son el contexto de la solicitud. La comprobación de coincidencia física compara una fila entrante con una sesión existente cuando hay evidencia de equipo, conector e inicio. Se aplica al ingreso de esa fila. La asignación retroactiva de instancias y la conciliación masiva quedan para una fase posterior.
- **Reglas previas**. Se reutilizan los permisos de Consumo e inventario y los flujos autorizados de conciliación y corrección. Para que una asociación de inventario existente sin portal permita vincular nuevas cargas, debe verificarse explícitamente para el portal que corresponda. La entrega es independiente de la Feature 013. Dependencias funcionales: [Feature 002 — Vinculación Enerlink y sesiones](../002-vinculacion-enerlink-sesiones/spec.md) y [Feature 009 — Integridad temporal de Consumo](../009-integridad-temporal-consumo/spec.md).
- **Conformidad y control documental**. La especificación aplica los principios I–III de la Constitución 1.2.0 y conserva D05 y D09–D14. Para el plan queda registrar en el control de cambios del PRD v1.1 (RF-003) el nuevo alcance por instancia y la protección temporal. [Constitución de SARC](../../.specify/memory/constitution.md) · [Control de cambios del PRD](../../documents/control-cambios-prd.md).
- **Validación y entrega**. El plan debe priorizar la prueba de aceptación con datos representativos en un entorno aislado, prever la comparación de cifras mediante consultas de solo lectura y seguir el procedimiento manual de SARC para publicación y reversión. Los archivos de prueba se usan exclusivamente en el entorno aislado.
