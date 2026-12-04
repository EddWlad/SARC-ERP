-- Feature 012: incidencias que se registran sin abrir ticket (FR-101 a FR-119).
-- Migracion aditiva: no cambia ninguna columna de las tablas de V021, salvo la lista de tipos de evento y la columna
-- que enlaza un ticket con la incidencia de la que nacio. No consume ni toca la numeracion de tickets.

CREATE TABLE inc_ticketless_incident (
    id                            UUID         PRIMARY KEY,
    client_request_id             UUID         NOT NULL,
    status                        VARCHAR(10)  NOT NULL,
    outcome                       VARCHAR(20)  NOT NULL,
    element_class                 VARCHAR(20)  NOT NULL,
    equipment_id                  UUID,
    equipment_label_at_report     VARCHAR(150),
    network_at_report             VARCHAR(20),
    infrastructure_type_at_report VARCHAR(20),
    chatbot_scope                 VARCHAR(10),
    site_element_kind             VARCHAR(20),
    element_name                  VARCHAR(120),
    reference_equipment_id        UUID,
    manual_site_name              VARCHAR(150),
    manual_location               VARCHAR(300),
    manual_maps_url               VARCHAR(500),
    site_label_at_report          VARCHAR(150),
    location_at_report            VARCHAR(300),
    maps_url_at_report            VARCHAR(500),
    incident_type                 VARCHAR(40)  NOT NULL,
    report_origin                 VARCHAR(20)  NOT NULL,
    report_origin_detail          VARCHAR(200),
    description                   VARCHAR(500) NOT NULL,
    reported_at                   TIMESTAMPTZ  NOT NULL,
    action_taken                  VARCHAR(500),
    resolution_confirmation       VARCHAR(300),
    resolved_at                   TIMESTAMPTZ,
    no_action_reason              VARCHAR(500),
    duplicate_key                 VARCHAR(200) NOT NULL,
    open_ticket_override_reason   VARCHAR(300),
    converted_ticket_id           UUID,
    converted_at                  TIMESTAMPTZ,
    converted_by                  UUID,
    annulled_at                   TIMESTAMPTZ,
    annulled_by                   UUID,
    annul_reason                  VARCHAR(500),
    created_at                    TIMESTAMPTZ  NOT NULL,
    updated_at                    TIMESTAMPTZ  NOT NULL,
    created_by                    UUID,
    updated_by                    UUID,
    version                       BIGINT       NOT NULL,
    CONSTRAINT uq_inc_ticketless_client_request UNIQUE (client_request_id),
    CONSTRAINT uq_inc_ticketless_converted_ticket UNIQUE (converted_ticket_id),
    CONSTRAINT fk_inc_ticketless_converted_ticket FOREIGN KEY (converted_ticket_id) REFERENCES inc_ticket (id),
    CONSTRAINT ck_inc_ticketless_status CHECK (
        status IN ('RECORDED', 'ANNULLED', 'CONVERTED')
        AND ((status = 'CONVERTED') = (converted_ticket_id IS NOT NULL))
        AND ((converted_ticket_id IS NULL) = (converted_at IS NULL))
        AND ((status = 'ANNULLED') = (annulled_at IS NOT NULL))
        AND ((annulled_at IS NULL) = (annul_reason IS NULL))),
    -- Resuelta exige accion, confirmacion y hora de solucion; Sin accion requerida exige motivo y prohibe las tres (FR-104).
    CONSTRAINT ck_inc_ticketless_outcome CHECK (
        (outcome = 'RESOLVED'
            AND action_taken IS NOT NULL AND length(btrim(action_taken)) > 0
            AND resolution_confirmation IS NOT NULL AND length(btrim(resolution_confirmation)) > 0
            AND resolved_at IS NOT NULL AND no_action_reason IS NULL)
        OR (outcome = 'NO_ACTION_REQUIRED'
            AND no_action_reason IS NOT NULL AND length(btrim(no_action_reason)) > 0
            AND action_taken IS NULL AND resolution_confirmation IS NULL AND resolved_at IS NULL)),
    CONSTRAINT ck_inc_ticketless_resolved_after CHECK (resolved_at IS NULL OR resolved_at >= reported_at),
    CONSTRAINT ck_inc_ticketless_class CHECK (element_class IN ('EQUIPMENT', 'CHATBOT_SERVICE', 'SITE_ELEMENT')),
    CONSTRAINT ck_inc_ticketless_network CHECK (
        network_at_report IS NULL OR network_at_report IN ('KIA', 'JAC', 'CONECTZ')),
    CONSTRAINT ck_inc_ticketless_infrastructure CHECK (
        infrastructure_type_at_report IS NULL
        OR infrastructure_type_at_report IN ('CHARGING_POINT', 'CHARGING_STATION')),
    CONSTRAINT ck_inc_ticketless_chatbot_scope CHECK (chatbot_scope IS NULL OR chatbot_scope IN ('TOTAL', 'PARTIAL')),
    CONSTRAINT ck_inc_ticketless_site_kind CHECK (
        site_element_kind IS NULL OR site_element_kind IN ('VEHICLE_BARRIER', 'OTHER')),
    CONSTRAINT ck_inc_ticketless_origin CHECK (
        report_origin IN ('PLATFORM', 'CHATBOT', 'SITE_STAFF', 'CUSTOMER', 'PROVIDER', 'OTHER')),
    CONSTRAINT ck_inc_ticketless_origin_detail CHECK (
        report_origin <> 'OTHER' OR (report_origin_detail IS NOT NULL AND length(btrim(report_origin_detail)) > 0)),
    CONSTRAINT ck_inc_ticketless_type CHECK (incident_type IN (
        'WAIT_FOR_CONNECTION', 'DISCONNECTION', 'CONNECTOR_FAILURE', 'EMERGENCY_STOP', 'CONNECTOR_STUCK',
        'CANNOT_STOP_CHARGING', 'KIA_PERSISTENT_OUTAGE', 'INTERMITTENCY', 'INSTALLATION_OR_CONNECTIVITY',
        'CHATBOT_SERVICE_FAILURE', 'SITE_ELEMENT_FAILURE', 'UNCATALOGED')),
    -- Mismos tipos por clase que inc_ticket; IncidentType.allowedFor los repite y una prueba comprueba que coincidan.
    CONSTRAINT ck_inc_ticketless_type_class CHECK (
        (element_class = 'EQUIPMENT' AND incident_type NOT IN ('CHATBOT_SERVICE_FAILURE', 'SITE_ELEMENT_FAILURE'))
        OR (element_class = 'CHATBOT_SERVICE' AND incident_type IN ('CHATBOT_SERVICE_FAILURE', 'UNCATALOGED'))
        OR (element_class = 'SITE_ELEMENT' AND incident_type IN ('SITE_ELEMENT_FAILURE', 'UNCATALOGED'))),
    CONSTRAINT ck_inc_ticketless_equipment CHECK (
        element_class <> 'EQUIPMENT'
        OR (equipment_id IS NOT NULL AND equipment_label_at_report IS NOT NULL AND network_at_report IS NOT NULL
            AND infrastructure_type_at_report IS NOT NULL
            AND chatbot_scope IS NULL AND site_element_kind IS NULL AND element_name IS NULL
            AND reference_equipment_id IS NULL AND manual_site_name IS NULL AND manual_location IS NULL
            AND manual_maps_url IS NULL AND site_label_at_report IS NULL AND location_at_report IS NULL
            AND maps_url_at_report IS NULL)),
    CONSTRAINT ck_inc_ticketless_chatbot CHECK (
        element_class <> 'CHATBOT_SERVICE'
        OR (equipment_id IS NULL AND equipment_label_at_report IS NULL AND network_at_report IS NULL
            AND infrastructure_type_at_report IS NULL
            AND site_element_kind IS NULL AND element_name IS NULL
            AND reference_equipment_id IS NULL AND manual_site_name IS NULL AND manual_location IS NULL
            AND manual_maps_url IS NULL AND site_label_at_report IS NULL AND location_at_report IS NULL
            AND maps_url_at_report IS NULL)),
    CONSTRAINT ck_inc_ticketless_site CHECK (
        element_class <> 'SITE_ELEMENT'
        OR (site_element_kind IS NOT NULL
            AND equipment_id IS NULL AND equipment_label_at_report IS NULL AND network_at_report IS NULL
            AND infrastructure_type_at_report IS NULL AND chatbot_scope IS NULL
            AND ((reference_equipment_id IS NOT NULL AND manual_site_name IS NULL AND manual_location IS NULL
                  AND manual_maps_url IS NULL)
                 OR (reference_equipment_id IS NULL AND manual_site_name IS NOT NULL
                     AND manual_location IS NOT NULL)))),
    CONSTRAINT ck_inc_ticketless_site_other_name CHECK (
        element_class <> 'SITE_ELEMENT' OR site_element_kind <> 'OTHER'
        OR (element_name IS NOT NULL AND length(btrim(element_name)) > 0))
);

CREATE INDEX ix_inc_ticketless_reported ON inc_ticketless_incident (reported_at DESC);
CREATE INDEX ix_inc_ticketless_status_reported ON inc_ticketless_incident (status, reported_at);
CREATE INDEX ix_inc_ticketless_duplicate_recorded ON inc_ticketless_incident (duplicate_key) WHERE status = 'RECORDED';
CREATE INDEX ix_inc_ticketless_equipment ON inc_ticketless_incident (equipment_id);

-- Conectores o puestos afectados por identidad (D06), igual que inc_ticket_connector.
CREATE TABLE inc_ticketless_connector (
    incident_id        UUID     NOT NULL REFERENCES inc_ticketless_incident (id),
    connector_id       UUID     NOT NULL,
    position_at_report SMALLINT NOT NULL,
    PRIMARY KEY (incident_id, connector_id),
    CONSTRAINT ck_inc_ticketless_connector_position CHECK (position_at_report BETWEEN 1 AND 3)
);

-- Historia de solo anexion: la aplicacion nunca actualiza ni borra estas filas (FR-119).
CREATE TABLE inc_ticketless_event (
    id            UUID         PRIMARY KEY,
    incident_id   UUID         NOT NULL REFERENCES inc_ticketless_incident (id),
    type          VARCHAR(20)  NOT NULL,
    recorded_at   TIMESTAMPTZ  NOT NULL,
    recorded_by   UUID,
    justification VARCHAR(500),
    details       JSONB,
    CONSTRAINT ck_inc_ticketless_event_type CHECK (
        type IN ('REGISTERED', 'DATA_CORRECTED', 'EVIDENCE_ADDED', 'ANNULLED', 'CONVERTED')),
    CONSTRAINT ck_inc_ticketless_event_justification CHECK (
        type NOT IN ('DATA_CORRECTED', 'ANNULLED')
        OR (justification IS NOT NULL AND length(btrim(justification)) > 0))
);

CREATE INDEX ix_inc_ticketless_event_incident ON inc_ticketless_event (incident_id, recorded_at);

CREATE TABLE inc_ticketless_evidence (
    id            UUID         PRIMARY KEY,
    incident_id   UUID         NOT NULL REFERENCES inc_ticketless_incident (id),
    storage_ref   VARCHAR(255) NOT NULL,
    format        VARCHAR(8)   NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    sha256        CHAR(64)     NOT NULL,
    original_name VARCHAR(200) NOT NULL,
    description   VARCHAR(300),
    uploaded_by   UUID,
    uploaded_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_inc_ticketless_evidence_format CHECK (format IN ('JPEG', 'PNG', 'WEBP', 'PDF')),
    CONSTRAINT ck_inc_ticketless_evidence_size CHECK (size_bytes > 0)
);

CREATE INDEX ix_inc_ticketless_evidence_incident ON inc_ticketless_evidence (incident_id);

-- Un ticket nace como maximo de una incidencia y una incidencia genera como maximo un ticket (FR-113).
ALTER TABLE inc_ticket ADD COLUMN source_ticketless_id UUID REFERENCES inc_ticketless_incident (id);
ALTER TABLE inc_ticket ADD CONSTRAINT uq_inc_ticket_source_ticketless UNIQUE (source_ticketless_id);

-- La gestion previa de una incidencia sin ticket pasa a ser un evento mas de la cronologia del ticket (FR-111, FR-112).
ALTER TABLE inc_event DROP CONSTRAINT ck_inc_event_type;
ALTER TABLE inc_event ADD CONSTRAINT ck_inc_event_type CHECK (type IN (
    'TICKET_CREATED', 'VALIDATION', 'CORRECTIVE_ACTION', 'ESCALATED', 'OBSERVATION', 'DATA_CORRECTED',
    'PRIORITY_CHANGED', 'RESPONSIBLE_ASSIGNED', 'SHIFT_HANDOVER', 'RECLASSIFIED', 'VISIT_STAGE',
    'COMMUNICATION_RECORDED', 'EVIDENCE_ADDED', 'MILESTONE_RECORDED', 'MILESTONE_CORRECTED', 'TICKET_CLOSED',
    'TICKET_REOPENED', 'RELATION_ADDED', 'PRIOR_HANDLING'));
