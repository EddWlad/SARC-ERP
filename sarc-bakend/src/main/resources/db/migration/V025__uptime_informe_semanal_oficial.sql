-- Feature 012: informe semanal oficial de Uptime, revision de casos y reconocimiento del historico (FR-120 a FR-146).
-- Migracion aditiva. No modifica ningun valor de upt_measurement, upt_measurement_revision, upt_measurement_exclusion ni
-- upt_import_row (FR-122): solo agrega una columna con valor por defecto, su restriccion y tres tablas nuevas.

-- Un 0 % informado sin duraciones (FR-143, FR-145): cuando la fuente solo entrega el porcentaje, los cuatro estados quedan
-- nulos y la bandera lo dice. Todas las filas existentes quedan en TRUE, igual que hoy.
ALTER TABLE upt_measurement_revision
    ADD COLUMN states_reported BOOLEAN NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT ck_upt_revision_states_reported CHECK (
        states_reported
        OR (available_minutes IS NULL AND occupied_minutes IS NULL AND fault_minutes IS NULL
            AND offline_minutes IS NULL AND reported_percent IS NOT NULL
            AND uptime_basis = 'REPORTED_PERCENT'));

ALTER TABLE upt_import_row
    ADD COLUMN states_reported BOOLEAN NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT ck_upt_import_row_states_reported CHECK (
        states_reported
        OR (available_minutes IS NULL AND occupied_minutes IS NULL AND fault_minutes IS NULL
            AND offline_minutes IS NULL AND reported_percent IS NOT NULL
            AND uptime_basis = 'REPORTED_PERCENT'));

-- Decision del analista sobre un caso semanal (duplicado, sin semana de referencia o incoherente).
CREATE TABLE upt_weekly_review_decision (
    id                    UUID         PRIMARY KEY,
    connector_id          UUID         NOT NULL REFERENCES asset_connector (id),
    reference_week        DATE         NOT NULL,
    case_reason           VARCHAR(24)  NOT NULL,
    action                VARCHAR(20)  NOT NULL,
    chosen_measurement_id UUID         REFERENCES upt_measurement (id),
    chosen_route          VARCHAR(12),
    candidate_snapshot    JSONB        NOT NULL,
    justification         VARCHAR(500) NOT NULL,
    decision_batch_id     UUID,
    superseded_at         TIMESTAMPTZ,
    decided_at            TIMESTAMPTZ  NOT NULL,
    decided_by            UUID,
    CONSTRAINT ck_upt_weekly_decision_monday CHECK (extract(isodow from reference_week) = 1),
    CONSTRAINT ck_upt_weekly_decision_reason CHECK (
        case_reason IN ('DUPLICATE', 'NO_REFERENCE_WEEK', 'INCOHERENT_WEEK')),
    CONSTRAINT ck_upt_weekly_decision_action CHECK (action IN ('CHOOSE', 'ASSIGN_WEEK', 'KEEP_PROVISIONAL')),
    CONSTRAINT ck_upt_weekly_decision_choose CHECK (action <> 'CHOOSE' OR chosen_measurement_id IS NOT NULL),
    CONSTRAINT ck_upt_weekly_decision_route CHECK (chosen_route IS NULL OR chosen_route IN ('CAPTURE', 'REPORT_FILE')),
    CONSTRAINT ck_upt_weekly_decision_snapshot CHECK (jsonb_typeof(candidate_snapshot) = 'array'),
    CONSTRAINT ck_upt_weekly_decision_justification CHECK (length(btrim(justification)) > 0)
);

-- Una decision vigente por par conector-semana.
CREATE UNIQUE INDEX uq_upt_weekly_decision_current
    ON upt_weekly_review_decision (connector_id, reference_week) WHERE superseded_at IS NULL;
CREATE INDEX ix_upt_weekly_decision_batch ON upt_weekly_review_decision (decision_batch_id)
    WHERE decision_batch_id IS NOT NULL;

-- Ejecucion del reconocimiento del historico: una sola no revocada por version de politica.
CREATE TABLE upt_weekly_recognition_run (
    id             UUID         PRIMARY KEY,
    policy_version VARCHAR(20)  NOT NULL,
    request_key    VARCHAR(80)  NOT NULL,
    status         VARCHAR(12)  NOT NULL,
    attempt        INTEGER      NOT NULL DEFAULT 1,
    scope_from     DATE,
    scope_to       DATE,
    summary        JSONB,
    before_checksum VARCHAR(64),
    after_checksum  VARCHAR(64),
    failure_reason VARCHAR(20),
    started_at     TIMESTAMPTZ,
    finished_at    TIMESTAMPTZ,
    requested_by   UUID,
    revoked_at     TIMESTAMPTZ,
    revoked_by     UUID,
    revoke_reason  VARCHAR(500),
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    created_by     UUID,
    updated_by     UUID,
    version        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_upt_recognition_request_key UNIQUE (request_key),
    CONSTRAINT ck_upt_recognition_status CHECK (
        status IN ('QUEUED', 'RUNNING', 'COMPLETED', 'FAILED', 'INTERRUPTED', 'REVOKED')),
    CONSTRAINT ck_upt_recognition_attempt CHECK (attempt >= 1),
    CONSTRAINT ck_upt_recognition_failure CHECK (
        (status = 'FAILED') = (failure_reason IS NOT NULL)
        AND (failure_reason IS NULL OR failure_reason IN ('CHECKSUM_CHANGED', 'ERROR'))),
    CONSTRAINT ck_upt_recognition_revoked CHECK (
        (status = 'REVOKED') = (revoked_at IS NOT NULL)),
    CONSTRAINT ck_upt_recognition_summary CHECK (summary IS NULL OR jsonb_typeof(summary) = 'object')
);

-- Una sola ejecucion no revocada por version de politica; INTERRUPTED y FAILED siguen ocupando el lugar.
CREATE UNIQUE INDEX uq_upt_recognition_active
    ON upt_weekly_recognition_run (policy_version) WHERE status <> 'REVOKED';

-- Libro por lectura: que se decidio de cada lectura y por que.
CREATE TABLE upt_weekly_recognition_entry (
    id                  UUID         PRIMARY KEY,
    run_id              UUID         REFERENCES upt_weekly_recognition_run (id),
    measurement_id      UUID         NOT NULL REFERENCES upt_measurement (id),
    measurement_version BIGINT       NOT NULL,
    revision            INTEGER      NOT NULL,
    connector_id        UUID         NOT NULL,
    reference_week      DATE,
    policy_version      VARCHAR(20)  NOT NULL,
    outcome             VARCHAR(16)  NOT NULL,
    reason              VARCHAR(32),
    margin_days         NUMERIC(6, 2),
    trigger             VARCHAR(20)  NOT NULL,
    recorded_at         TIMESTAMPTZ  NOT NULL,
    recorded_by         UUID,
    CONSTRAINT ck_upt_recognition_entry_outcome CHECK (outcome IN ('OFFICIAL', 'IN_REVIEW', 'NOT_ELIGIBLE')),
    CONSTRAINT ck_upt_recognition_entry_reason CHECK (
        reason IS NULL OR reason IN ('DUPLICATE', 'NO_REFERENCE_WEEK', 'INCOHERENT_WEEK', 'NOT_VALIDATED',
            'HAS_OBSERVATIONS', 'EXCLUDED', 'OUT_OF_SCOPE', 'NOT_WEEKLY', 'WEEK_NOT_CLOSED', 'WINDOW_MARGIN')),
    CONSTRAINT ck_upt_recognition_entry_trigger CHECK (
        trigger IN ('HISTORICAL_RUN', 'VALIDATION', 'CORRECTION', 'EXCLUSION', 'RESTORATION', 'IMPORT_CONFIRMED',
            'REVIEW_DECISION')),
    CONSTRAINT ck_upt_recognition_entry_monday CHECK (
        reference_week IS NULL OR extract(isodow from reference_week) = 1)
);

-- Un reintento de la misma ejecucion no duplica filas y una ejecucion nueva escribe las suyas sin chocar con las de
-- una revocada. Las filas de la operacion diaria (run_id nulo) no llevan restriccion unica.
CREATE UNIQUE INDEX uq_upt_recognition_entry_run
    ON upt_weekly_recognition_entry (run_id, measurement_id, measurement_version) WHERE run_id IS NOT NULL;
CREATE INDEX ix_upt_recognition_entry_pair ON upt_weekly_recognition_entry (connector_id, reference_week);
CREATE INDEX ix_upt_recognition_entry_run ON upt_weekly_recognition_entry (run_id);
