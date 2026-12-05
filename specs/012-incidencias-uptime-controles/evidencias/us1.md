# Evidencia de US1: registrar una incidencia sin ticket

Fecha: 2026-12-01. Sin datos reales: equipos y textos sintéticos (`TicketlessFixtures`).

## Verificación automática

| Comprobación | Resultado |
|--------------|-----------|
| Backend `./mvnw.cmd test` completo | 1424 pruebas, 0 fallos (incluye la regresión de 010 tras mover la validación del elemento a `AffectedElementResolver`) |
| `TicketlessMigrationTest` | 12 pruebas: restricciones de resultado, estado, unicidad, tipo-clase y evento `PRIOR_HANDLING` |
| `TicketlessIncidentTest` (dominio) | 10 pruebas de las reglas del agregado |
| `TicketlessIncidentApiTest` | 12 pruebas: A1 a A4 sin consumir numeración, reintento idempotente, sin numeración configurada, errores, aviso de ticket abierto con motivo auditado, corrección con versión, anulación, evidencia, auditoría |
| `TicketlessSecurityTest` | 4 pruebas: Gerente, Supervisor y Asistente reciben 403 al escribir; 401 sin sesión; 403 sin CSRF; una anulada es 404 para quien no edita |
| Frontend `npm test` | 863 pruebas en 132 archivos, todas verdes |
| `npm run lint`, `npm run format:check`, `npm run build` | éxito; bundle inicial 348,30 kB (igual que la línea base) |

## Escenarios del quickstart cubiertos por pruebas

- A1 y A2 (los dos casos de aceptación), A3 («Sin acción requerida»), A4 (chatbot y barrera, otra clase y otro tipo), A5 (elección explícita en el diálogo), A6 (validaciones), A7 (ticket abierto del mismo elemento con motivo auditado), A8 (registro sin numeración; la parte «Abrir ticket» devuelve 409 pertenece a US2).
- A13 (corrección con justificación y versión vieja) y A17 (permisos por API directa).
- Las partes de A12 que dependen de abrir un ticket (A9 a A12, A14 a A16) llegan con US2 y US6.

## Verificación en navegador (T036)

Base desechable de Testcontainers con `Feature012BrowserSandbox` (equipos sintéticos, usuario de prueba, sin tocar la base de compose). Se registró desde el diálogo el caso de ESTACIÓN 1, conector 2.

| Comprobación | Resultado |
|--------------|-----------|
| Diálogo en oscuro a 1024 px | Ninguna opción marcada; «Guardar» deshabilitado hasta elegir; «Sin ticket» muestra hora del aviso y resultado sin valor inicial |
| Validación | Con «Resuelta» incompleta, el error aparece junto a cada campo («Indique la acción realizada», «Indique cómo se confirmó la solución») y nada se envía |
| «Resuelta» | La hora de la solución se propone con la hora actual |
| Guardado | Abre el detalle: «Sin ticket · Resuelta», acción, confirmación y elemento «… / Conector 2», aviso de confirmación |
| Detalle a 360 px, oscuro | Sin desplazamiento horizontal (`scrollWidth` = `clientWidth` = 360); las acciones se reparten en dos líneas |
| Diálogo a 360 px, tema claro | Opciones, pestañas de clase y campos apilados y legibles; «Guardar» deshabilitado hasta elegir |
| Teclado | Las flechas cambian la opción y habilitan «Guardar» |

No se hicieron: la pasada completa de `impeccable` (critique y audit con axe) ni la captura del detalle a 1440 px en claro.

## Revisión de código (`code-review`, nivel medio)

Siete hallazgos; los dos importantes se corrigieron el mismo día:

1. `UptimeWeeksQuery`: `officialStatus` marcaba OFFICIAL toda semana con lecturas validadas. Corregido: IN_REVIEW si un conector tiene más de una lectura semanal; OFFICIAL solo con el reconocimiento habilitado y todas validadas; en otro caso NONE. Pruebas nuevas para validada sin habilitar, pendiente y duplicado. La política completa llega en US3.
2. `TicketlessIncidentService.register`: dos envíos simultáneos con la misma clave fallaban. Corregido: transacción propia y, ante la clave única, devuelve el registro ganador (200). Prueba con cuatro hilos: una sola 201 y un solo registro; no confirmé que esa prueba falle sin la corrección.
3. Cinco menores: carga de evidencia sin bloqueo frente a una anulación, correcciones que no pueden limpiar campos opcionales, código aún sin uso, aserción de preservación que ignora `states_reported`, y `launch.json` reformateado.

## Desviaciones frente a los documentos

- Los errores de regla de negocio responden 422, como el resto del módulo, no 400 como decía el contrato; el contrato se corrigió.
- El aviso de ticket abierto devuelve `openTickets[]` como en 010.
- `TicketlessSecurityTest` es un archivo propio en lugar de ampliar `IncidentSecurityTest`.
- La ruta del listado pasó a `registro` (con redirección desde `tickets`) y el detalle sin ticket es `registro/sin-ticket/:id`. La lista sigue mostrando solo tickets hasta US2.
