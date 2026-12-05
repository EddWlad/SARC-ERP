-- Feature 012, correccion del 2026-12-05: una incidencia sin ticket sigue el mismo flujo que un ticket (episodios,
-- hitos T0 a T4, cronologia, evidencias, visitas, cierre y reapertura); lo unico que no tiene es numero. Se guarda en
-- inc_ticket con ticket_number nulo, y la columna generada ticket_code queda nula con el. Si despues necesita ticket,
-- se le asigna el siguiente numero y queda el evento TICKET_NUMBER_ASSIGNED. Migracion aditiva: las tablas de V024
-- quedan sin uso y no se tocan.

ALTER TABLE inc_ticket ALTER COLUMN ticket_number DROP NOT NULL;

-- Cuando un caso sin ticket recibio su numero: los informes nombran el caso como se conocia en su corte (FR-086).
ALTER TABLE inc_ticket ADD COLUMN number_assigned_at timestamptz;
ALTER TABLE inc_ticket ADD CONSTRAINT ck_inc_ticket_number_assigned
    CHECK (number_assigned_at IS NULL OR ticket_number IS NOT NULL);

ALTER TABLE inc_event DROP CONSTRAINT ck_inc_event_type;
ALTER TABLE inc_event ADD CONSTRAINT ck_inc_event_type CHECK (type IN (
    'TICKET_CREATED', 'VALIDATION', 'CORRECTIVE_ACTION', 'ESCALATED', 'OBSERVATION', 'DATA_CORRECTED',
    'PRIORITY_CHANGED', 'RESPONSIBLE_ASSIGNED', 'SHIFT_HANDOVER', 'RECLASSIFIED', 'VISIT_STAGE',
    'COMMUNICATION_RECORDED', 'EVIDENCE_ADDED', 'MILESTONE_RECORDED', 'MILESTONE_CORRECTED', 'TICKET_CLOSED',
    'TICKET_REOPENED', 'RELATION_ADDED', 'PRIOR_HANDLING', 'TICKET_NUMBER_ASSIGNED'));

-- El Registro lista y filtra por «con ticket / sin ticket».
CREATE INDEX ix_inc_ticket_without_number ON inc_ticket (created_at DESC) WHERE ticket_number IS NULL;
