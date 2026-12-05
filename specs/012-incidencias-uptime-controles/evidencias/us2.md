# Evidencia de US2: consultar el «Registro» y abrir un ticket después

Fecha: 2026-12-01. Sin datos reales: equipos y textos sintéticos (`TicketlessFixtures`, `Feature010Fixtures`).

## Verificación automática

| Comprobación | Resultado |
|--------------|-----------|
| Backend `./mvnw test` completo | 1454 pruebas, 0 fallos (la prueba de código anterior al número inicial se agregó después y se ejecutó aparte, verde). Incluye todas las de 010 tras extraer `TicketOpening` de `TicketCreationService` sin cambiar valores esperados (T042) |
| `IncidentRegistryApiTest` | 12 pruebas: totales exactos de «Todas / Con ticket / Sin ticket»; estados; anuladas solo para editores; convertida solo como su ticket; filtros de red, clase, tipo, equipo y texto (código, etiqueta, descripción, acción, motivo); filtros de solo tickets dejan fuera las sin ticket y devuelven `notice`; fechas con fin exclusivo; orden inicial por hora del aviso y `CODE`/`PRIORITY`/`RESPONSIBLE` con las sin ticket al final en cualquier sentido; paginación con tope 100; código anterior al número inicial; `GET /tickets` de 010 sigue con solo tickets |
| `TicketlessConversionApiTest` | 13 pruebas: A9 (número siguiente, mismo elemento, conectores, tipo, origen, descripción; T0 = hora del aviso con el motivo automático; T1 a T4 sin registrar; `PRIOR_HANDLING` con la hora de solución y el autor y hora del registro original; evidencia enlazada con el mismo `storage_ref` y `sha256` como `INITIAL`; incidencia `CONVERTED` con historia y auditoría `TICKETLESS_CONVERTED`); reintento con la misma clave (200, un solo número); otra clave → 409 `TICKETLESS_ALREADY_CONVERTED` con el ticket; anulada → 409; versión vieja → 409; T0 y prioridad distintos exigen motivo; ticket abierto del mismo elemento exige motivo; sin numeración o con otro ambiente no consume número; equipo desactivado después de registrar no bloquea; las otras clases de elemento y «Sin acción requerida» se pueden abrir |
| `TicketlessConversionConcurrencyTest` | 4 aperturas simultáneas con claves distintas: una 201, tres 409, un solo ticket con ese `source_ticketless_id` y la numeración avanza una vez |
| `IncidentSecurityTest` (ampliada) | Los cinco roles leen `/registry`; Gerente, Supervisor y Asistente reciben 403 al abrir ticket y no cambia ninguna tabla; 401 sin sesión; 403 sin CSRF |
| `OpenApiContractTest`, `ArchitectureTest` | verdes con el contrato regenerado |
| Frontend `npm test` | 884 pruebas en 133 archivos, todas verdes (`registry-facade`, `tickets-page`, `open-ticket-dialog`, `ticketless-detail-page`, `incident-timeline`) |
| `npm run lint`, `npm run format:check`, `npm run build` | éxito; bundle inicial 348,30 kB (igual que la línea base) |

## Escenarios del quickstart cubiertos

A9 (abrir ticket desde una incidencia sin ticket), A10 (reintento y apertura simultánea), A11 y A12 (lista única, filtros, orden, paginación, aviso de solo tickets), A14 (permisos por API directa) y A15 (`GET /tickets` y «Control de tickets» no cambian: pruebas de 010 verdes).

## Verificación en navegador

Base desechable de Testcontainers (`Feature012BrowserSandbox`), usuario Analista de prueba, 2 tickets y 2 incidencias sin ticket.

| Comprobación | Resultado |
|--------------|-----------|
| Registro, escritorio oscuro | «Todas / Con ticket / Sin ticket» arranca en «Todas»; columna número con `TICKET-NNN` o «Sin ticket»; estado en texto («Sin ticket · Resuelta», «Sin ticket · Sin acción requerida»); prioridad y condición con la ayuda «Solo tickets» |
| «Sin ticket» | Lista solo las 2 incidencias sin ticket, con prioridad y responsable «—» |
| «Abrir ticket» | El diálogo muestra el resumen, T0 propuesto (la hora del aviso) y prioridad «La propuesta por el tipo»; al abrir lleva a TICKET-9003 con T0 retroactivo y el motivo automático |
| Ticket abierto | Cronología con «Gestión previa sin ticket» (resultado, hora del aviso, acción, confirmación, hora de la solución) y autor |
| Después de abrir | El registro mantiene el mismo total: la incidencia ya no aparece como sin ticket y su ticket sí; la URL vieja de la incidencia redirige al ticket |
| 360 px | Sin desplazamiento horizontal; los casos pasan a tarjetas; el filtro de vista y los filtros apilados son legibles |

## Pendiente y límites

- Sin la pasada completa de `impeccable` (critique y audit con axe) ni capturas en claro a 1440 px del Registro y del diálogo.
- No se probó que el diálogo muestre el aviso de ticket abierto contra un servidor real (cubierto por pruebas de API y de componente).
- No se midió el p95 de `GET /registry` con 5.000 tickets y 5.000 incidencias sin ticket (contrato §6); la consulta usa una unión con un subselect por ticket para la hora del aviso y conviene medirla en T114.
- Revisión de código (`code-review`) de US2 no ejecutada; el diseño se apoyó en las pruebas anteriores.
- Los cinco hallazgos menores de US1 siguen abiertos.

## Desvíos del contrato

- `notice` también devuelve `TICKET_BEFORE_START` cuando se busca un código anterior al número inicial, para conservar el aviso de 010 en el Registro.
- La respuesta del Registro agrega `incidentTypeLabel` a cada fila.
- La pantalla no ofrece filtro por responsable (no existía en 010); el parámetro `responsibleId` sí está en la API.

## Cierre de US2 tras la corrección del 2026-12-05 (T050)

La corrección del responsable (decisión 11 de CC-PRD-012) cambió esta historia. Ya no se «abre un ticket» desde una incidencia: la incidencia sin ticket es el mismo caso, con el mismo flujo, y «Asignar ticket» le da el siguiente número. Por eso A15 cambia a propósito: «Control de tickets» incluye ahora los casos sin ticket con su referencia al corte. `TicketlessConversionApiTest`, `TicketlessConversionConcurrencyTest` y la conversión con «Gestión previa sin ticket» se retiraron junto con la pila aparte.

| Comprobación | Resultado |
|---|---|
| Pruebas de 010 y del Registro | Verdes en la suite completa del backend (1.587 pruebas, 0 fallos). Incluye `IncidentRegistryApiTest`, `TicketlessFlowApiTest` (asignar número una sola vez, versión vieja y ya numerado con 409), `ManagementReportApiTest` (huella de un informe emitido antes de asignar el número) e `IncidentSecurityTest` |
| Revisión de código (corrección y V027) | Un hallazgo corregido: la referencia «Sin ticket · XXXXXXXX» que muestra la pantalla no se podía buscar, porque el Registro y el listado solo indexaban «sin ticket». Ahora indexan la referencia completa; lo prueba `aTicketlessCaseIsFoundByTheReferenceShownOnScreen`. Sin otros hallazgos: no se desempaqueta el número nulo en ningún uso, los informes ordenan por la referencia (texto) y el CSV deja vacío el número nulo |
| Accesibilidad | El Registro con casos con y sin ticket pasa axe (WCAG 2.2 AA, sin contraste, que se revisa en el navegador): nueva prueba en `tickets-page.spec.ts`. El diálogo de registro ya tenía la suya (`ticket-create-dialog.spec.ts`) |
| Navegador (sandbox QA012, 2026-12-05) | Registro sin ticket con hitos T0 a T4; T1 registrado; aviso de caso abierto del mismo elemento con «Registrar de todos modos» y motivo; «Asignar ticket» pasó el caso a TICKET-9001 conservando hitos y cronología; filtro «Sin ticket» del Registro |
| Ensayo sobre copia de producción | Ver [`ensayo-migraciones.md`](ensayo-migraciones.md): Registro p95 88 ms y resumen de gestión p95 101 ms con los datos reales |
