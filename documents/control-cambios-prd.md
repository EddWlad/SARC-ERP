# Control de cambios del PRD SARC

## CC-PRD-014-20261201 — Consumo Enerlink por instancia y período protegido

**Estado:** alcance funcional aprobado para planificación el 2026-12-01. La especificación contiene dos aclaraciones aprobadas y 18 escenarios de aceptación. La Feature 014 se publicó el 2026-12-02. La enmienda del mismo día admite el 1 de diciembre por operación a día caído y ajusta la presentación de Importaciones y Coincidencias. La publicación de la enmienda queda pendiente. [Especificación 014](../specs/014-consumo-instancias-enerlink/spec.md) · [Plan técnico](../specs/014-consumo-instancias-enerlink/plan.md)

**Base:** PRD v1.1, RF-003 (identidad de importación, revisión y atribución por inicio de RF-003.10); Constitución 1.2.0, principios I–III y D05, D09–D14; Features 002 y 009.

1. **Instancia de origen.** Autoeastern, JAC Ecuador o KIA Ecuador se eligen explícitamente por lote Enerlink, para archivo y pegado. El ámbito de instancia forma parte de la clave de sesión junto con la plataforma y el ID externo. Dentro de la instancia rigen las reglas vigentes de reimportación, cambios, aprobación y bajas. La selección se muestra en vista previa, confirmación e historial. (FR-001–005)
2. **Vinculación de inventario.** El par completo activo–cargador identifica un equipo mediante una asociación única y verificada para el portal. Una asociación heredada sin portal requiere verificación explícita y las filas ambiguas quedan pendientes. Se conserva la normalización D05. (FR-006 y primera aclaración)
3. **Coincidencia física.** Una coincidencia por equipo verificado, conector e instante de inicio de otra instancia o de una sesión sin instancia requiere revisión de la entrada antes de sumar. Término y kWh disponibles sustentan la decisión. La revisión también se aplica antes de contabilizar una sesión sin instancia cuyo vínculo posterior coincide con una carga de instancia informada. Si se confirma un duplicado, se conserva el estado y el historial de la sesión original, incluida una exclusión vigente. (FR-007–008 y segunda aclaración)
4. **Período protegido.** Se admite del 1 de enero al 30 de junio de 2026 inclusive y desde el 1 de diciembre de 2026. Del 1 de julio al 30 de noviembre inclusive, cualquier fila con día de inicio declarado dentro del intervalo bloquea el lote completo. La regla cubre confirmación y reintento de lotes previos, incluidos parciales. Los parciales admisibles se continúan con instancia explícita y nueva vista previa para aplicar solo lo faltante. Si falla su preparación, se reanuda en el mismo lote sucesor antes de aplicar filas. Se mantiene la admisibilidad vigente para fechas anteriores a 2026. (FR-009–011)
5. **Compatibilidad.** Preservar datos, vínculos, estados, kWh e historial de las sesiones existentes y el comportamiento de Wallbox e indicadores. La conciliación masiva de sesiones de instancia vacía se difiere. La publicación manual exige aceptación aislada y comparación histórica de solo lectura. (FR-012–013)

**Impacto documental:** precisa la clave de origen, el requisito de verificación por instancia, la revisión de coincidencias y la admisibilidad temporal de nuevas importaciones de RF-003. Se conserva el criterio de fecha de origen de la Feature 009 y la vinculación normalizada de la Feature 002 dentro del nuevo ámbito. Se conserva el PDF maestro y la Constitución.

## CC-PRD-012-20261130 — Incidencias con ticket opcional, Uptime semanal oficial y controles responsivos

**Estado:** propuesta especificada en `specs/012-incidencias-uptime-controles/spec.md` el 2026-11-30. Ese mismo día se resolvieron cinco aclaraciones (Q1 a Q5) y se elaboró el plan técnico (`plan.md`, `research.md`, `data-model.md`, `contracts/`, `quickstart.md`). El 2026-11-30, al revisar el plan, el responsable del producto confirmó todas las decisiones marcadas [Propuesta] tal como estaban redactadas (FR-104, FR-105, FR-110, FR-113, FR-116, FR-118, FR-120.6, FR-124, FR-126, FR-134 y FR-142). El 2026-12-05 quedó **implementada y sin publicar** en la rama local `012-incidencias-uptime-controles`: US1 a US8 y el pulido (T112 a T119), con las migraciones V024 y V025 ensayadas solo en bases desechables, las puertas en verde (1.644 pruebas de backend y 1.002 de frontend) y la evidencia en `specs/012-incidencias-uptime-controles/evidencias/`. El 2026-12-05 se aplicaron dos correcciones del responsable (decisiones 11 y 12) con las migraciones V026 y V027 (esta retira las tablas aparte de V024, que nunca llegaron a producción). El 2026-12-05 se ensayaron V024 a V027 sobre la copia nocturna de producción del mismo día (T012, `specs/012-incidencias-uptime-controles/evidencias/ensayo-migraciones.md`): 55 de 55 tablas previas intactas, migración en 0,24 s y vuelta atrás segura solo mientras no se registre ninguna incidencia sin ticket. La sesión cronometrada (T120) se hizo el mismo día en el sandbox (`specs/012-incidencias-uptime-controles/evidencias/sesion-cronometrada.md`): SC-101 y SC-108 cumplen. Todas las tareas están cerradas. **Publicada en producción el 2026-12-05** con la versión `2026.12.05-65-e7ac123` (PR #29 y Publicar #11, resultado COMPLETADA), por autorización del responsable. Las migraciones V024 a V027 quedaron aplicadas después de la V023 de la Feature 014. Queda abierto el ensayo de restauración posterior (*issue* #30). Volver a la versión anterior es seguro solo mientras no exista ninguna incidencia sin ticket. El PDF maestro aprobado permanece intacto.

**Base:** PRD v1.1, RF-004 (uptime) y RF-006 (incidencias); Constitución 1.2.0, principios I a III, D06, D09, D12, D13 y jerarquía documental; especificaciones 005 y 006 (uptime), con CC-PRD-006, y 010 (incidencias), con CC-PRD-010.

**Decisiones (2026-11-30):**

1. **Incidencia sin ticket.** «Registrar incidencia» sustituye a «Nuevo ticket» y ofrece «Abrir ticket» o «Sin ticket», sin opción marcada (Q5, FR-102). «Sin ticket» admite cualquier tipo compatible y cualquier clase de elemento afectado de 010; los casos de ESTACIÓN 1 y Wallbox son ejemplos (FR-103a). Se registra ya cerrada con un resultado: «Resuelta» (acción realizada, confirmación y hora de la solución) o «Sin acción requerida» (motivo) (Q1, FR-104). No consume, reserva ni muestra número y funciona sin numeración configurada (FR-106). **Modifica** 010 FR-010 y FR-012, que asignaban un número a toda incidencia registrada.
2. **Registro y apertura posterior.** La pestaña «Tickets» pasa a llamarse «Registro», con una lista de tickets e incidencias sin ticket y el filtro «Todas / Con ticket / Sin ticket» (FR-101, FR-108). Desde una incidencia sin ticket se abre un ticket una sola vez: toma el número en ese momento, conserva el elemento, tipo, origen, descripción, autor y evidencias, propone T0 igual a la hora del aviso y lleva lo hecho a la cronología como «Gestión previa sin ticket», sin convertirlo en hitos (FR-111 a FR-113). «Control de tickets» sigue mostrando solo tickets (FR-115).
3. **Conteo separado.** El tablero y el reporte de gestión muestran el conteo de incidencias sin ticket por resultado, fuera de los indicadores de tiempo de tickets, con el mismo resultado en pantalla, PDF y Excel (FR-116 a FR-118).
4. **Informe semanal oficial.** Una lectura semanal de Enerlink validada, inequívoca y con semana de referencia cerrada, sea del Excel semanal o de una captura de «Últimos 7 días», se presenta como «Informe semanal oficial», sin la etiqueta PROVISIONAL (Q2, FR-120, FR-129). Cada cifra indica su método: «Porcentaje informado por Enerlink» o «Uptime calculado con minutos de la semana calendario exacta»; no existe una cifra combinada (FR-130, FR-132). **Modifica** 005 FR-010, FR-011 y FR-031, que reservaban lo oficial a la semana calendario exacta y no dibujaban tendencia sin ella, y 006 FR-012, FR-020 y la decisión de CC-PRD-006 que clasificaba el informe semanal como provisional.
5. **Reconocimiento del histórico.** Las lecturas ya registradas que cumplen FR-120 pasan a oficiales sin volver a digitarse ni validarse; el reconocimiento no modifica ningún valor, fecha, fuente, validación ni historial y queda auditado por lectura (FR-121, FR-122). Se simula y se resume antes de aplicarlo; hasta que el Administrador lo aplique, la vista conserva la presentación de 006 (FR-126).
6. **Revisión de casos semanales.** Los duplicados, las lecturas sin semana y las semanas incoherentes quedan en revisión y no entran en la cifra oficial (FR-123, FR-125). El analista decide: los duplicados con el mismo porcentaje se resuelven en lote indicando la vía (captura o Excel), con una justificación que queda en cada par; los de porcentajes distintos, uno por uno; nada se elige automáticamente (Q3, FR-124).
7. **Cifra de varias semanas.** Promedio aritmético de todos los pares conector-semana incluidos, no de las cifras semanales: 100 %, 90 % y 50 % dan 80,00 % (Q4, FR-131). Si no hay porcentaje informado, se usa el que resulta de los cuatro estados, y se indica la procedencia.
8. **Cero por ciento y semanas sin medición.** 0 % es una medición válida; «0,00 %» y «Sin medición» se distinguen con texto en captura, tablero, gráfica, PDF y Excel. Se admiten semanas completas fuera de línea (10.080 min), semanas consecutivas, semanas parciales y el 0 % informado solo como porcentaje, con los estados «No informado» (FR-140 a FR-146).
9. **Selector de semanas y controles.** El campo de fecha de «Últimos 7 días» se sustituye por un selector compacto de semanas, compartido con la captura; el calendario de rango queda solo para «Personalizado» (FR-150 a FR-153). En el tablero lista las semanas con datos para los filtros; en la captura, las 12 últimas semanas cerradas más «Otra semana…» para cualquier semana cerrada anterior (FR-151, confirmado el 2026-11-30 tras el análisis de consistencia). Se inventarían y verifican los controles de todos los módulos según el sistema de diseño, sin cambiar reglas de negocio (FR-160 a FR-167).

10. **Sin rótulo «Provisional» (2026-12-04).** El responsable digita uno por uno el uptime de cada cargador y no considera provisional lo que registra. Las capturas de «Últimas 24 horas», «Últimos 7 días» y «Últimos 30 días» dejan de rotularse «Provisional» en Captura, Tablero, PDF y Excel nuevos: se nombran por su período y, en los informes, como «Ventana de captura». En «Casos semanales», «Mantener provisional» pasa a «Dejar fuera del informe semanal». Los cálculos no cambian: la ventana sigue aparte de la cifra oficial y de la serie semanal. **Modifica** FR-129, FR-136 y SC-111 de esta feature, y el rótulo PROVISIONAL de 005 y 006.

11. **Mismo flujo sin ticket (2026-12-05).** El responsable corrigió las decisiones 1 a 3: una incidencia sin ticket sigue el **mismo flujo** que un ticket (hitos T0 a T4 desde que avisa el cliente, cronología, evidencias, visitas, cierre y reapertura) y cuenta en los indicadores de tiempo; lo único que no tiene es número. Ejemplo: el cliente avisa por el chatbot que no puede desconectar el conector, el analista reinicia el cargador desde la app de Wallbox y el conector se libera al instante; es un ejemplo, no una lista cerrada. Se retiran el resultado «Resuelta / Sin acción requerida», la anulación y la corrección propias y la conversión con «Gestión previa sin ticket»; en su lugar, «Asignar ticket» da el siguiente número al mismo caso, en cualquier estado. El Registro, el «Control de tickets» y el bloque del tablero y del reporte de gestión (abiertas, cerradas y por tipo) incluyen los dos casos; los informes nombran cada caso como se conocía en su corte. Migración V026 (aditiva); V027 retira las tablas aparte de V024, por decisión del responsable del mismo día. **Sustituye** las decisiones 1 a 3 en lo que se opongan y FR-103a a FR-119 de la spec 012.
12. **Informe semanal oficial sin esperar el reconocimiento (2026-12-05).** Todo lo que se captura o importa y se valida como lectura semanal es oficial en cuanto se valida; el bloque «Informe semanal oficial» y su tendencia se muestran siempre. El reconocimiento del histórico solo deja constancia en el libro y revertirlo no cambia cifras. **Sustituye** la última frase de la decisión 5 y FR-126 de la spec 012.

**Conservación:** los informes emitidos y archivados no cambian (005 FR-040). La captura de «Últimas 24 horas», la semana calendario exacta, el flujo de apertura y cierre de tickets de 010 y la numeración conservan su comportamiento. Las migraciones (V024 a V027; renumeradas el 2026-12-04 porque la V023 es la de la Feature 014) no modifican datos existentes; V027 solo retira las tablas sin uso que creó V024 en esta misma entrega.

**Diferencias con el PRD:** RF-006 no prevé registrar incidencias sin ticket ni RF-004 reconoce el informe semanal de Enerlink como cifra oficial; esta feature incorpora ambas cosas y modifica las especificaciones 005, 006 y 010 en los puntos citados. Ninguna decisión modifica una regla constitucional.

## CC-PRD-011-20261129 — Intermitencias KIA: lectura de Ventanas por día y cargador, informes de Ventanas y retiro de «Días-equipo»

**Estado:** propuesta especificada en `specs/011-ventanas-informes-intermitencias/spec.md` el 2026-11-29. Ese mismo día se resolvieron tres aclaraciones y se elaboró el plan técnico (`plan.md`, `research.md`, `data-model.md`, `contracts/`, `quickstart.md`). El 2026-11-29, al revisar el plan, el responsable del producto ratificó las decisiones 6 y 8 a 10 y el orden por fecha ascendente de la decisión 1. Ese mismo día se generaron las tareas (`tasks.md`) y el análisis de consistencia ajustó la spec sin cambiar su alcance: los pares son el máximo real sin completar hasta cinco, un editor sin estados elegidos ve también las anuladas (como hoy), el comentario va completo en el PDF y la marca de límite de día solo aparece cuando la ventana continúa. **Implementada y publicada el 2026-11-29** (versión `2026.11.29-53-8deb205`, PR #21, sin migración, Publicar #8 `COMPLETADA`): vista Ventanas por fecha y cargador, reparto por medianoche, informes PDF y Excel de Ventanas, retiro de «Días-equipo» y cinco tarjetas legibles. Se agregó el tope de 50.000 ventanas también a la vista. Las pruebas están en `specs/011-ventanas-informes-intermitencias/evidencias/`. La revisión humana de SC-005 se confirmó el 2026-11-29. El PDF maestro aprobado permanece intacto.

**Base:** PRD v1.1, RF-005 (§RF-005.10, CA-005-01 a CA-005-05) y RF-RPT-07 a RF-RPT-11; Constitución 1.2.0, principios I a III y jerarquía documental; especificación 008 (`specs/008-intermitencias-kia/spec.md`), publicada el 2026-11-13.

**Decisiones propuestas (2026-11-29), dentro del alcance de RF-005 y sin cambiar el cálculo de los indicadores que se conservan:**

1. **Nueva lectura de Ventanas:** la pestaña Ventanas presenta una fila por fecha operativa y cargador KIA, con la fecha, el código, el nombre actual, los pares «Inicio n / Fin n» sin tope de cinco y el total inactivo confirmado (FR-001 a FR-007). Sustituye la lista de ventanas sueltas como lectura de esa pestaña; la captura, la importación y la revisión no cambian.
2. **Reparto por día operativo:** cada ventana se reparte entre los días que ocupa en `America/Guayaquil`; una ventana del 25 a las 23:50 al 26 a las 00:20 aporta 10 minutos al 25 y 20 al 26. El filtro actúa sobre el día de cada tramo, no sobre el día de inicio. El total inactivo confirmado suma solo tramos de ventanas confirmadas (FR-013 a FR-019). El reparto es el mismo que ya rige para los períodos (FR-013 de la 008).
3. **Informes de Ventanas:** nuevas acciones «Informe PDF» y «Excel» con el conjunto completo que corresponde a los filtros, la selección de estados y los permisos, emitidos y archivados con el flujo vigente (FR-020 a FR-028). Tipo de informe emitido propio, «Ventanas de intermitencia». Tope de 50.000 ventanas distintas, igual que el informe gerencial (008 FR-041a).
4. **Comentario por rol:** todos los roles ven el comentario de las ventanas confirmadas; solo Administrador y Analista ven el de las no confirmadas. Un informe archivado con comentarios de ventanas no confirmadas se bloquea para quien no sea editor (spec 011, Clarifications).
5. **PDF:** letra de al menos 6 pt; si los pares no caben, continúa en bloques con numeración consecutiva (spec 011, Clarifications).
6. **Retiro de «Días-equipo»:** el indicador desaparece del Tablero, del contrato de la API y de los informes PDF y Excel que se emitan desde esta feature, incluido el resumen ejecutivo, para todos los roles (FR-033, FR-034). **Sustituye** la lista de indicadores oficiales de FR-033 de la 008 («días-equipo» deja de ser un indicador), el escenario 1 de su US4 y las menciones de FR-038 y FR-039. Se conservan «Días afectados» por cargador, el porcentaje de días del período y «Equipos recurrentes» (3 o más días). Según la spec 008, el indicador se conservó de la plantilla operativa del informe gerencial.
7. **Presentación del Tablero:** las cinco tarjetas restantes se redistribuyen según el ancho, con la cifra junto a su unidad y la etiqueta completa (FR-037).
8. **«Días-equipo» fuera de la API:** el campo se retira también de la respuesta del Tablero; ningún rol lo recibe, ni por acceso directo (FR-033).
9. **Informe sin filas:** se rechaza con «No hay ventanas con estos filtros», sin generarlo ni archivarlo (US3-10).
10. **Letra de los bloques del PDF:** 7 pt cuando los pares se parten en bloques de continuación; 6 pt solo como piso (FR-026).

El orden de las filas (decisión 1) es por fecha ascendente, luego nombre actual y código, como el Excel operativo (FR-005).

**Conservación:** los informes ya emitidos y archivados, incluidos los que mencionan «Días-equipo», conservan su contenido, su huella y su acceso (FR-036). No se regenera ni se modifica ninguna copia. No hay migración de esquema ni cambio en los datos de ventanas.

**Diferencias con el PRD:** el PRD no prescribe la lectura por fecha y cargador ni los informes de Ventanas; las incorpora esta feature. Ninguna decisión modifica una regla constitucional.

## CC-PRD-010-20261120 — Incidencias, tickets y tiempos: decisiones del responsable

**Estado:** propuesta especificada en `specs/010-incidencias-tickets-tiempos/spec.md` el 2026-11-20. Ese mismo día se resolvieron las aclaraciones Q1 a Q5 y, al iniciar el plan, el responsable aprobó las decisiones P-03 a P-16. Las dos decisiones que quedaban se resolvieron el 2026-11-23: **P-02**, el protocolo vigente es la versión 2.0, aprobada y final (la migración V022 cambia solo su rótulo), y **P-01**, el número inicial no lo fija el desarrollo: lo configura el Administrador en producción según la secuencia externa de ese momento. El plan técnico (`plan.md`, `research.md`, `data-model.md`, `contracts/`, `quickstart.md`) se elaboró el 2026-11-20. Las tareas se generaron el mismo día. **Implementada el 2026-11-23** (historias US1 a US7: tickets, seguimiento, mensaje para WhatsApp, cierre y reapertura, «Control de tickets», tablero y reporte de gestión), **publicada el 2026-11-23** (versión `2026.11.23-49-a020133`, `COMPLETADA`): el ensayo de V021 sobre una copia de producción (T009) y el de restauración con datos de incidencias y un original en Cloudinary (T115) se hicieron el 2026-11-23 y quedaron aprobados. El PDF maestro aprobado permanece intacto.

**Base:** PRD v1.1, RF-006 (§10.1 a §10.5) y §11. Protocolo de monitoreo y respuesta operativa firmado: la portada indica versión 2.0 y las páginas interiores, versión 1.0, discrepancia registrada como P-02 y resuelta el 2026-11-23 a favor de la versión 2.0.

**Decisiones del responsable (2026-11-20):**

- Solo dos estados principales, Abierto y Cerrado. Sustituye los cinco estados de RF-006.9. Validación, atención, recuperación, observación, escalamiento, visitas, responsables y relevo de turno se registran como hitos o eventos.
- Un ticket puede referirse a una electrolinera completa sin elegir conectores, a uno o varios conectores de un mismo equipo, o al servicio de chatbot sin equipo físico. El origen del aviso se registra por separado del elemento afectado.
- Identificador `TICKET-NNN`. El número inicial se consulta al responsable antes de la puesta en marcha y no tiene valor por defecto de producción.
- El mensaje para WhatsApp incluye número, cargador o electrolinera, ubicación, enlace de Google Maps, novedad y estado. Por defecto no incluye la acción ni la hora de detección. Esto difiere de RF-006.4 y del protocolo §4.1. Aclaración Q3 (2026-11-20): dos opciones desactivadas por defecto permiten incluir T0 y las acciones realizadas.
- Aclaración Q4 (2026-11-20): la campana de notificaciones (RF-006.22) se hará en una feature transversal aparte. La 010 registra los eventos que la alimentarán.
- Nuevo informe operativo «Control de tickets», con todos los tickets abiertos y cerrados y filtros de período, separado del reporte de gestión de RF-006.

**Decisiones aprobadas al iniciar el plan (2026-11-20):**

- **P-16, histórico del Excel:** no se importan los tickets anteriores. SARC contiene solo los tickets creados en el sistema y el Excel histórico queda aparte.
- **P-10, elementos del sitio:** se admiten barreras vehiculares y otros elementos del sitio, sin crear equipos ficticios ni atribuirles conectores o red. El responsable precisó tres puntos:
  - la ubicación se toma de un equipo de referencia del mismo sitio (solo el nombre del sitio, la ubicación y el enlace de Maps) o, si el sitio no tiene equipos, se escribe a mano con un enlace de Maps opcional;
  - en los repartos por red se cuentan en el grupo «Sin red»;
  - el catálogo tiene dos clases: «Barrera vehicular» y «Otro elemento del sitio».

  Se muestran como «Sitio / Elemento».

**Ajustes del análisis de consistencia (2026-11-20, aprobados por el responsable):**

- Los datos corregibles de un ticket son la descripción, el origen del aviso, el tipo y la prioridad, siempre con justificación. El elemento afectado no se corrige: se cierra como «Registrado por error» y se crea otro.
- T1 recomienda adjuntar la primera evidencia, pero no la exige. Esto precisa la redacción «con la primera evidencia» de PRD §10.2 y del Protocolo §5.1.
- La causa del cierre lleva descripción, salvo si no está determinada. Una causa probable exige al menos una evidencia del episodio.
- El escalamiento registra su destino en una lista cerrada. Solo el destino técnico cuenta para la referencia de 60 min de la Espera de conexión.
- «Más de 30 min» (P-04) se compara con la duración exacta.
- SC-002 se limita a T1–T3. T4 se propone en el cierre.
- Un escalamiento técnico posterior al fin de la Espera de conexión no la saca de la referencia.
- El listado no se ordena por elemento afectado; ese campo solo se busca y se filtra. Esto precisa «ordenar» de PRD RF-006.15.
- **P-12, estado en el informe de control:** con un período, se muestra el estado al final del período, no el actual, y se mantiene la regla de inclusión de Q1. Un ticket reabierto aparece una sola vez. Las correcciones posteriores no alteran los informes ya emitidos, que conservan su registro y su huella.
- **P-03, referencias por versión:** cada episodio usa la versión de referencias vigente en su T0. Los cambios futuros crean una versión nueva sin modificar episodios ni informes anteriores.
- **P-04:** un punto KIA es de caída persistente cuando lleva más de 30 minutos fuera de línea. Es una clasificación, no un límite de recuperación.
- **P-05:** la prioridad se propone según el protocolo y el analista la ajusta con motivo.
- **P-06:** la recuperación (T3−T0) y el cierre (T4−T0) son indicadores separados.
- **P-07:** los gráficos se muestran sin ponderación hasta que se definan y aprueben los pesos. No se inventan.
- **P-08:** las visitas y el proveedor se registran a mano, sin asignación ni comunicación automática.
- **P-11:** el catálogo de tipos se mantiene con cambios controlados del sistema e incluye «Incidencia no catalogada».
- **P-13:** la disponibilidad y las intermitencias se consultan en sus módulos y no se recalculan en Incidencias.
- **P-14:** cada ticket conserva la red que tenía el equipo en el momento de la incidencia.

**Impacto documental:** al consolidar el PRD, RF-006.9 y RF-006.15 deben reflejar los dos estados y las condiciones derivadas de los hitos. RF-006.1 debe admitir los elementos «servicio de chatbot», «barrera vehicular» y «otro elemento del sitio», y la afectación del equipo completo. RF-006.4 debe recoger el contenido del mensaje con las dos opciones de Q3. §10.3 debe citar las referencias versionadas y las prioridades propuestas, y §10.4 debe incorporar el informe «Control de tickets» con el estado al final del período. Debe constar además que el histórico del Excel no se migra.

## CC-PRD-009-20261113 — Consumo: fecha de la fuente, acciones por sesión y vistas estables

**Estado:** precisiones especificadas en `specs/009-integridad-temporal-consumo/spec.md` (aclaraciones del 2026-11-11 y del 2026-11-13). La atribución por fecha de la fuente se publicó como hotfix el 2026-11-14 (`2026.11.14-41-793e92f`, V019). Las acciones por sesión (US3), el fin de origen (US1) y la estabilidad visual (US4) se publicaron el 2026-11-14 (`2026.11.14-43-3549f18`, V020). El PDF maestro aprobado permanece intacto.

**Base:** PRD v1.1 §3.2, §7.1–7.3 y §11 (RF-003, en especial RF-003.10, atribución por inicio), TRD 03.3 (zona de operación) y Feature 002 (importación y revisión de sesiones).

**Decisión A (2026-11-11):** cada sesión se atribuye a la fecha de inicio que corresponde a su fuente, también en el consolidado. Enerlink cuenta en la fecha que declara su archivo (`INICIO (UTC±hh:mm)`) y Wallbox conserva la fecha de Ecuador. Un filtro de plataforma cambia el conjunto, no la fecha. El rango inicial y los accesos rápidos siguen el día operativo de Ecuador (D13). Esto precisa RF-003.10 sin cambiar la regla de «se cuenta el día en que inicia».

**Alcance de las acciones de sesión (US3):** ver, editar y dar de baja lógica una sesión, con motivo obligatorio, historial, control de versión y los mismos permisos de edición de Consumo. La baja excluye la sesión de los indicadores oficiales, no se borra y no reaparece al reimportar. Amplía RF-003 (antes solo había marcado de prueba, aprobación de fuente y revisión energética).

**Aclaraciones del 2026-11-13 (después del hotfix):**

- US2 (auditoría y corrección del histórico) queda acreditada por H006–H007: se auditaron los 24 lotes Enerlink de producción contra sus originales y se aplicó la corrección con copia previa y aprobación del responsable. No se construye un subsistema genérico de propuestas y constancias.
- FR-006a («Fecha operativa heredada») se retira: después de V019 todas las sesiones tienen su desplazamiento verificado, así que no queda ninguna excepción histórica.

**Impacto documental:** al consolidar el PRD, RF-003.10 debe citar la Decisión A, y RF-003 debe incorporar las acciones de ver, editar y dar de baja. La Feature 002 conserva su flujo de importación, con la protección de bajas y la revisión explícita de las discrepancias de zona.

## CC-PRD-008-20261110 — Intermitencias KIA: precisiones propuestas

**Estado:** precisiones funcionales indicadas por el responsable del producto el 2026-11-10 y especificadas en `specs/008-intermitencias-kia/spec.md`. El cálculo, la cobertura y la visibilidad de la disponibilidad se aprobaron explícitamente el mismo día, junto con las aclaraciones 4 a 15. Plan técnico, tareas y análisis de consistencia elaborados el 2026-11-10. Implementadas y verificadas con pruebas las historias US1 a US6 (captura, importación, revisión, dashboard, informes y disponibilidad estimada de prueba), con la matriz de seguridad, la regresión de Consumo y Uptime, el rendimiento y la revisión en navegador hechas el 2026-11-13. Falta para cerrar: ensayar V018 sobre una copia restaurada de producción (T006), restaurar con los originales de Cloudinary (T127), medir con una persona los tiempos de SC-001, SC-008 y SC-010, y publicar con el flujo de la Feature 007 cuando el responsable lo autorice (T131). El análisis y la revisión del 2026-11-13 agregaron las precisiones 16 a 21, que se anotan abajo y están ratificadas. El PDF maestro aprobado permanece intacto.

**Base:** PRD v1.1 §9 (RF-005) y §11.1, módulo de Consumo y plantillas operativas y gerenciales de intermitencias.

**Precisiones solicitadas:** adaptar la experiencia de Consumo a la importación y registro manual de ventanas de puntos de carga KIA del inventario; permitir más de cinco ventanas por equipo y día; calcular la duración a partir de cada ventana; ofrecer validación y revisión de datos, dashboard y reportes gerenciales con gráficos de pastel y de tendencia. El tiempo acumulado fuera de línea es la medida principal del ranking; la cantidad de ventanas es secundaria. Se solicitan las mismas autorizaciones que Consumo.

**Aclaraciones del responsable:** ranking Top 10 por duración acumulada, con número de ventanas como dato secundario; permitir corregir datos inválidos en la vista previa; incluir los gráficos de pastel necesarios para una lectura gerencial clara. Solicita calcular disponibilidad siguiendo Enerlink y mostrarla de manera experimental únicamente a Analistas, en dashboard e informes, hasta nueva orden. Los demás indicadores conservan las autorizaciones de Consumo.

**Por resolver en la especificación:** definir una fórmula respaldada por los datos realmente capturados, denominador, cobertura, tratamiento de días sin registro y de estados que no se observan; no presentar como disponibilidad medida por Enerlink un cálculo estimado. Precisar el contenido de cada pastel a partir de datos fiables. Aplicar la restricción de disponibilidad también a respuestas de consulta y exportaciones, incluyendo usuarios con múltiples roles, de acuerdo con la decisión explícita del responsable. Registrar cualquier aclaración adicional sin sobrescribir el PDF.

**Comparación con el PRD (2026-11-10, `specs/008-intermitencias-kia/spec.md`):**

- *Conforme a RF-005, sin cambio:*
  - importación por pegado, CSV o XLSX;
  - una ventana por cada par Inicio/Fin, sin límite de cinco;
  - vinculación por código de punto KIA;
  - evento abierto con su duración provisional aparte;
  - reparto del tiempo entre días y quincenas;
  - detección de duplicados y solapamientos;
  - exclusión de datos de prueba;
  - recurrencia desde 3 días;
  - Top 10 por duración total;
  - PDF y Excel con las mismas reglas.
- *Aclaraciones dentro del PRD:*
  - la corrección de datos inválidos en la vista previa amplía §3.1, que solo pide clasificar y confirmar, sin cambiar sus reglas;
  - Total inactivo del archivo se usa solo para comparar, nunca como duración;
  - un fin anterior al inicio nunca se interpreta solo como cruce de medianoche;
  - pasteles elegidos: tiempo por franja de duración, concentración entre el Top 10 y el resto, y tiempo de recurrentes frente a no recurrentes;
  - empates en el décimo puesto incluidos por analogía con D14;
  - período inicial: la quincena en curso.
- *Diferencia con la plantilla gerencial:* su Top 5 ordenado por ventanas y sus horas en decimales no se adoptan, porque contradicen RF-005.10 y CA-005-01.
- *Ampliación del PRD:* disponibilidad estimada de prueba con la fórmula de Enerlink, (tiempo evaluado − fuera de línea confirmado) / tiempo evaluado. Se calcula solo sobre días acreditados como revisados, con cobertura visible y rótulo «estimada · prueba», y queda separada de RF-004.
- *Decisiones aprobadas explícitamente por el responsable del producto el 2026-11-10:*
  1. **Visibilidad:** la disponibilidad estimada la ven quienes tengan el rol Analista o el rol Administrador. Esto precisa la indicación inicial «únicamente a Analistas» y conserva el acceso total del Administrador del PRD §4. Gerente, Supervisor y Asistente, solos o combinados, no la reciben en dashboard, consultas ni exportaciones hasta nueva orden.
  2. **Denominador:** el tiempo evaluado es 1.440 minutos (24 h) por día cubierto, como la medición Enerlink de CA-004-01. El horario de atención no reduce el tiempo evaluado.
  3. **Cobertura:** al cerrar su turno, un Analista o Administrador marca cada día terminado como «revisado» para toda la red KIA. Los puntos en alcance sin ventanas ese día cuentan con 0 minutos fuera de línea. Los días sin marca quedan «sin datos», no suman tiempo evaluado y nunca se presentan como 100 %.

  Estas decisiones quedan integradas en `specs/008-intermitencias-kia/spec.md` (Clarifications, FR-006, FR-043 y FR-044). El PDF maestro permanece intacto.

- *Aclaraciones posteriores aprobadas por el responsable del producto el 2026-11-10,* dentro del alcance de RF-005 y sin cambiarlo:
  4. **Ventanas largas:** sin duración máxima. Toda ventana cerrada de 240 minutos o más queda «Por revisar» hasta que se confirme que es real; también al cerrar un evento abierto (FR-012 y FR-021a). Una caída de varios días puede registrarse con su fin completo en la captura o en la vista previa (FR-026).
  5. **Confirmación:** cualquier Administrador o Analista, incluso quien registró la ventana, con justificación obligatoria y sin segundo revisor (FR-021a).
  6. **Instantes futuros:** se rechazan los inicios y fines posteriores al minuto en curso del registro, la validación, la confirmación o el cierre (FR-021b).
  7. **Cobertura con pendientes de vincular:** una fila sin punto conocido deja sin cubrir para toda la red los días que toca, hasta resolverla (FR-045).
  8. **Pastel por duración:** franjas [0, 5), [5, 15), [15, 60), [60, 240) y 240 minutos o más. La franja se fija por la duración total de la ventana y la ventana solo aporta su porción dentro del período (FR-036).
  9. **Presentación de la disponibilidad:** sección propia «Disponibilidad estimada (prueba)», con KPI ponderado, cobertura, tabla de menor a mayor y exclusiones; en PDF y Excel, como apartado separado (FR-046a).

- *Aclaraciones aprobadas por el responsable del producto el 2026-11-10 tras el análisis de consistencia,* dentro del alcance de RF-005 y sin cambiarlo:
  10. **Ventanas por día:** en la barra diaria, una ventana cuenta en cada día en que tiene tiempo confirmado. Una ventana que cruza la medianoche cuenta en ambos días, y el gráfico avisa que la suma de las barras puede superar el total de ventanas (FR-035).
  11. **Punto de prueba:** marcar un punto como prueba es una operación sobre un rango de fechas, reversible sobre el mismo rango y con justificación; no es una marca permanente del punto. Alcanza a las ventanas confirmadas y a las por revisar, que no necesitan confirmarse antes para que nunca computen en lo oficial (FR-016).
  12. **Denominador de la cobertura:** los días en alcance son los días del rango ya terminados hasta el corte; hoy y los días futuros no cuentan (FR-046).
  13. **Porcentaje de días en el Excel:** días afectados sobre los días calendario del rango hasta el día del corte, incluido hoy; en un período cerrado, todos sus días (FR-039).
  14. **Prueba siempre cerrada:** en la vista previa no puede marcarse como prueba una ventana sin fin registrada como abierta; se rechaza con su motivo (FR-016).
  15. **No solapamiento en todo estado:** ninguna ventana no anulada de un punto puede solaparse con otra, sea Confirmada, Abierta, Por revisar o Prueba. Una ventana abierta ocupa desde su inicio hasta que se cierra; lo registrado después de su inicio se rechaza en la captura o queda en conflicto en la importación, hasta cerrarla (FR-014).

- *Precisiones de implementación registradas el 2026-11-13 (análisis de consistencia) y ratificadas ese mismo día por el responsable del producto:*
  16. **Repartos en el PDF:** en pantalla los tres repartos de FR-036 son pasteles (dona). En el PDF se dibujan como barras de participación con la misma leyenda, valores y porcentajes, porque el generador corporativo no dibuja gráficos circulares y el PDF de Consumo tampoco los usa. Si se prefieren pasteles en el PDF, hay que ampliar el generador compartido (FR-036, contracts/reports.md §6).
  17. **Tope de informes:** un informe de intermitencias se rechaza con 422 `REPORT_TOO_LARGE` cuando tendría más de 50.000 ventanas confirmadas con tiempo en el rango, como ya ocurre en Consumo e Inventario con sus propios topes. El dashboard no tiene este tope (FR-041a). Una prueba unitaria cubre el límite exacto.
  18. **Alcance impreso de los informes:** el encabezado, que también se archiva, nombra con su nombre actual y su Código asignado solo a los puntos elegidos que sean puntos KIA en alcance y sean 5 o menos; con más de 5 solo los cuenta. Un equipo fuera de alcance o inexistente se muestra «no disponible», sin nombre ni código, para que un filtro manipulado no revele datos de otros equipos (FR-038).
  19. **Registros por revisar en los informes:** el PDF y el Excel incluyen el total de registros por revisar de FR-033 (ventanas por revisar + filas en conflicto + filas por vincular) y los mismos rótulos del dashboard (FR-038).
  20. **Alcance de la disponibilidad en el tiempo:** un punto solo se evalúa desde el primer día completo en que ya existía (el día de su alta si se creó a las 00:00 exactas y, si no, el siguiente). Antes de su alta no cuenta, ni como 100 %, y no pesa en el agregado. El estado actual del punto (inactivo, desconectado, eliminado) se sigue evaluando al consultar. Elegida por el responsable entre tres opciones; descarta congelar el alcance al marcar cada día (FR-045).
  21. **Marcar días históricos:** un editor puede marcar como revisado cualquier día ya terminado, de cualquier fecha pasada. El panel muestra por defecto los últimos 31 días y ofrece un selector de mes para el histórico, como el de octubre de 2026 (FR-044).

  Además, la tabla de hallazgos de la spec ya no incluye nombres ni Códigos asignados reales de los puntos, porque el repositorio es público.

## CC-PRD-006-20261104 — Registro semanal de uptime Enerlink

**Estado:** seis decisiones previas y la transición de históricos aprobadas explícitamente por el responsable del producto el 2026-11-04, conservadas en `specs/006-registro-semanal-uptime/spec.md`. Aclaración funcional concluida y plan técnico elaborado en Feature-006; pendientes tareas y análisis de consistencia antes de implementar.

**Base:** PRD v1.1 §8.1/8.2; Constitución 1.2.0, principios I–III y jerarquía documental. 005 permanece como entrega técnica publicada; no se reescribe su evidencia ni se dan sus limitaciones por resueltas.

**Excepciones aprobadas:** admitir Excel semanal sin horario real, con referencia independiente y sin Ocupado inventado; identidad por conector/fuente/ventana 7 d/referencia, separada de captura real; promedio aritmético de porcentajes validados rotulado Promedio del informe, como excepción al agregado por minutos de las capturas reales; apertura provisional por referencia reciente con ambos apartados separados. Captura pegada conserva límites reales por conector. Pastel en dashboard/detalle declara completitud y duraciones conocidas. No convertir móviles en semanas exactas.

**Conservación:** valores, revisiones, permisos, trazabilidad y copias archivadas. La transición aprobada en FR-020 traslada los Excel de 005 con horario asignado al apartado sin horario real, conserva porcentajes/validaciones/historial y traza el cambio. Esas fechas no respaldan semanas oficiales en consultas nuevas; las capturas reales verificadas se conservan. Los conflictos o procedencias ambiguas exigen conciliación explícita, sin fusión, borrado o selección automática. No se modifica el PDF maestro del PRD ni una regla constitucional mediante este registro.
