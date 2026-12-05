-- Feature 012, correccion del 2026-12-05: la incidencia sin ticket es un inc_ticket sin numero (V026) y sigue el mismo
-- flujo que un ticket. Las tablas aparte de V024 (resultado, correccion, anulacion y conversion) quedan sin uso y se
-- retiran. V024 nunca llego a produccion, asi que solo se pierden registros de prueba. El tipo de evento PRIOR_HANDLING
-- se conserva en ck_inc_event_type para no romper la cronologia de un ticket convertido en desarrollo.

ALTER TABLE inc_ticket DROP CONSTRAINT uq_inc_ticket_source_ticketless;
ALTER TABLE inc_ticket DROP COLUMN source_ticketless_id;

DROP TABLE inc_ticketless_evidence;
DROP TABLE inc_ticketless_event;
DROP TABLE inc_ticketless_connector;
DROP TABLE inc_ticketless_incident;
