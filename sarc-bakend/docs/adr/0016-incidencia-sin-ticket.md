# ADR 0016: Incidencia sin ticket

- Estado: sustituida el 2026-12-05. El responsable aclaró que la incidencia sin ticket sigue el mismo flujo que un
  ticket; se modela como `inc_ticket` con `ticket_number` nulo (V026) y «Asignar ticket» le da número después. V027
  retira las tablas `inc_ticketless_*` y `inc_ticket.source_ticketless_id`. Lo que sigue queda como registro histórico.
- Contexto: `specs/012-incidencias-uptime-controles/` (spec FR-101 a FR-119, research R1 a R7, data-model §1)

## Decisión

1. **Agregado propio, no un ticket sin número.** `TicketlessIncident` vive en el módulo `incident` con tablas
   `inc_ticketless_*` (migración V024, aditiva). `inc_ticket.ticket_number` sigue `NOT NULL` y ninguna consulta de 010
   (Control de tickets, tablero, KPI, estado al corte) cambia ni necesita excluir registros sin número. Reutiliza los
   tipos de dominio de 010 (`AffectedElement`, `ElementClass`, `IncidentType.allowedFor`, `ReportOrigin`,
   `DuplicateKey`) y copia sus `CHECK` por clase.
2. **Elección explícita y resultado cerrado.** El formulario no preselecciona «Abrir ticket» ni «Sin ticket». Sin
   ticket guarda `outcome` = `RESOLVED` (acción, confirmación y hora de solución) o `NO_ACTION_REQUIRED` (motivo). El
   estado `status` (`RECORDED`, `ANNULLED`, `CONVERTED`) es independiente del resultado, que no se pierde al anular o
   convertir.
3. **Sin numeración.** Registrar sin ticket no toca `inc_ticket_numbering`; funciona con la numeración sin configurar.
4. **Apertura posterior una sola vez.** `POST /ticketless/{id}/open-ticket` corre en una transacción: bloquea la fila,
   toma el número, crea el ticket con `source_ticketless_id UNIQUE`, enlaza las evidencias sin duplicar archivos,
   escribe el evento `PRIOR_HANDLING` y marca la incidencia `CONVERTED`. Un reintento con el mismo `clientRequestId`
   devuelve el mismo ticket; otra solicitud recibe 409 `TICKETLESS_ALREADY_CONVERTED`. Un fallo no consume número.
5. **Registro unificado por `UNION ALL` nativo** de tickets e incidencias sin ticket, con filtro «Todas / Con ticket /
   Sin ticket», sin duplicar la fila convertida. «Control de tickets» sigue mostrando solo tickets.
6. **Conteo separado** en tablero y reporte de gestión, con las mismas reglas para pantalla, PDF y Excel; nunca se
   mezcla con los indicadores de tiempo de tickets.

## Consecuencias

- 010 queda sin regresión: sus pruebas se ejecutan sin cambiar valores esperados.
- Los datos previos se conservan como cronología del ticket (evento `PRIOR_HANDLING`), no como hitos T1 a T3.
- Alternativas descartadas: `ticket_number` nulo con estado `TICKETLESS` (invade ~30 consultas y rompe la garantía de
  secuencia), tabla padre común (refactor grande de 010 publicado) y mover las evidencias al ticket (altera el
  registro original).
