# Revisión de seguridad de la Feature 012 (T114)

Fecha: 2026-12-05. Alcance: todo el diff de `012-incidencias-uptime-controles` contra `main`, revisado con la skill `security-review`.

## Resultado

No se encontró ninguna vulnerabilidad explotable de severidad alta o media.

Hubo un hallazgo de severidad baja, y ya está corregido.

| # | Hallazgo | Severidad | Corrección |
|---|---|---|---|
| 1 | El motivo para registrar una incidencia aunque haya un ticket abierto del mismo elemento (`openTicketOverrideReason`) se guardaba también en el evento `REGISTERED`. El detalle oculta ese motivo a Gerente, Supervisor y Asistente, pero ellos podían leerlo en `history[].details`. | Baja (exposición de un texto interno; no son credenciales ni datos personales) | El evento guarda solo la marca `openTicketOverride: true`, igual que la auditoría. Prueba en `TicketlessIncidentApiTest.anOpenTicketOfTheSameElementWarnsAndAllowsAnAuditedOverride`: falla sin la corrección y pasa con ella. |

## Lo revisado y por qué es seguro

- **Permisos.**
  - Registrar, corregir y anular una incidencia sin ticket, abrir un ticket desde ella y adjuntar evidencias son operaciones solo para editores (Administrador y Analista).
  - El detalle y el Registro son para los cinco roles de lectura.
  - Los casos semanales y sus decisiones son solo para editores. El reconocimiento del histórico, incluidas sus lecturas, es solo para el Administrador.
  - `/uptime/weeks` solo devuelve rótulos y estados de semanas.
- **Anuladas.**
  - El Registro las excluye para quien no edita, y el detalle responde 404.
  - El reporte de gestión solo cuenta las incidencias vigentes al corte.
  - Las incidencias convertidas aparecen únicamente como su ticket.
- **SQL.** Todos los valores del usuario van como parámetros: estados con `= ANY`, enums, red, ids, fechas y la búsqueda, con `LIKE` escapado. Lo único que se concatena son constantes y `switch` sobre enums (orden y condiciones).
- **Evidencias.**
  - La ruta del archivo la arma el servidor (UUID de la incidencia, UUID aleatorio y una extensión detectada por los bytes mágicos).
  - El nombre del cliente solo se usa para mostrarlo: se le quitan rutas y caracteres de control y se recorta su largo.
  - Solo se aceptan PDF, JPEG, PNG y WEBP, con límite de tamaño.
- **Idempotencia.**
  - `Idempotency-Key` es un UUID, solo para el Administrador, y devuelve solo los metadatos de la ejecución.
  - `clientRequestId` solo lo usan los editores. Al repetir la apertura de un ticket, el mismo ticket se devuelve solo si salió de la misma incidencia.
- **Frontend.** No hay `bypassSecurityTrust*` ni `innerHTML` con datos.

## Arquitectura y migraciones (T115)

- **`ArchitectureTest`: 13 de 13 reglas en verde.** La regla `domain_is_free_of_spring_and_outer_layers` abarca `..modules..domain..`, así que cubre:
  - `incident/domain/model/ticket/` (la incidencia sin ticket es el mismo agregado desde el 2026-12-05);
  - `uptime/domain/model/weekly/`;
  - `uptime/domain/policy/WeeklyOfficial*`.
- **`Feature012MigrationOrderTest`: 2 de 2 en verde.**
- **`.github/scripts/check-migrations-immutable.sh origin/main`: «migraciones correctas»** (el último número en la base es 23).
  - Contra `origin/main`, la rama solo agrega V024, V025 y V026 (esta del 2026-12-05), y de V001 a V023 no hay cambios.
  - La V023, de Enerlink, viene de `main` y está intacta. Por eso las migraciones de la 012 se renumeraron a V024 y V025.
