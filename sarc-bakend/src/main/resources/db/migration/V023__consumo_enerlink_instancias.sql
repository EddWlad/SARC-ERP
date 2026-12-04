-- Feature 014: estructuras aditivas. Los datos historicos conservan su identidad y sus valores.
ALTER TABLE energy_import_row ADD COLUMN declared_start_date DATE;

CREATE TABLE asset_enerlink_portal_identity (
    id UUID PRIMARY KEY,
    portal VARCHAR(20) NOT NULL CHECK (portal IN ('AUTOEASTERN', 'JAC_ECUADOR', 'KIA_ECUADOR')),
    equipment_id UUID NOT NULL REFERENCES asset_equipment(id),
    asset_name VARCHAR(100) NOT NULL CHECK (length(btrim(asset_name)) > 0),
    charger_name VARCHAR(150) NOT NULL CHECK (length(btrim(charger_name)) > 0),
    normalized_asset VARCHAR(300) NOT NULL CHECK (length(btrim(normalized_asset)) > 0),
    normalized_charger VARCHAR(450) NOT NULL CHECK (length(btrim(normalized_charger)) > 0),
    state VARCHAR(20) NOT NULL CHECK (state IN ('PROPOSED', 'VERIFIED', 'RETIRED')),
    legacy_identity_id UUID REFERENCES asset_external_identity(id),
    verified_by UUID,
    verified_at TIMESTAMPTZ,
    verification_reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    version BIGINT NOT NULL DEFAULT 0,
    CHECK (state <> 'VERIFIED' OR (verified_by IS NOT NULL AND verified_at IS NOT NULL AND verification_reason IS NOT NULL
        AND length(btrim(verification_reason)) BETWEEN 1 AND 500))
);

CREATE UNIQUE INDEX uq_enerlink_portal_identity_active
    ON asset_enerlink_portal_identity (portal, normalized_asset, normalized_charger, equipment_id)
    WHERE state <> 'RETIRED';
CREATE UNIQUE INDEX uq_enerlink_portal_identity_verified
    ON asset_enerlink_portal_identity (portal, normalized_asset, normalized_charger)
    WHERE state = 'VERIFIED';

CREATE TABLE energy_import_succession (
    successor_id UUID PRIMARY KEY REFERENCES energy_import_batch(id),
    root_id UUID NOT NULL REFERENCES energy_import_batch(id),
    predecessor_id UUID NOT NULL UNIQUE REFERENCES energy_import_batch(id),
    reason VARCHAR(30) NOT NULL CHECK (reason IN ('PORTAL_CHANGED', 'LEGACY_CONTINUATION')),
    predecessor_version BIGINT NOT NULL,
    portal VARCHAR(20) NOT NULL CHECK (portal IN ('AUTOEASTERN', 'JAC_ECUADOR', 'KIA_ECUADOR')),
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CHECK (successor_id <> predecessor_id)
);
CREATE INDEX ix_energy_import_succession_root ON energy_import_succession(root_id);

CREATE TABLE energy_import_protection (
    batch_id UUID PRIMARY KEY REFERENCES energy_import_batch(id),
    preview_version BIGINT NOT NULL,
    original_checksum VARCHAR(64) NOT NULL,
    policy_version INTEGER NOT NULL,
    evaluation_state VARCHAR(20) NOT NULL CHECK (evaluation_state IN ('COMPLETE', 'INCOMPLETE')),
    protected_rows INTEGER NOT NULL CHECK (protected_rows >= 0),
    evaluated_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE energy_import_protected_row (
    batch_id UUID NOT NULL REFERENCES energy_import_protection(batch_id),
    row_number INTEGER NOT NULL,
    declared_start_date DATE NOT NULL,
    PRIMARY KEY (batch_id, row_number)
);

CREATE TABLE energy_physical_review (
    id UUID PRIMARY KEY,
    source_scope VARCHAR(100) NOT NULL,
    external_session_id VARCHAR(100) NOT NULL,
    batch_id UUID NOT NULL REFERENCES energy_import_batch(id),
    row_id UUID REFERENCES energy_import_row(id),
    session_id UUID REFERENCES energy_session(id),
    session_version BIGINT,
    reading_fingerprint VARCHAR(64) NOT NULL,
    equipment_id UUID NOT NULL REFERENCES asset_equipment(id),
    connector VARCHAR(450) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    ended_at TIMESTAMPTZ,
    energy_kwh NUMERIC(12,3),
    operation VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'DUPLICATE', 'DISTINCT', 'SUPERSEDED')),
    original_session_id UUID REFERENCES energy_session(id),
    decision_reason VARCHAR(500),
    decided_by UUID,
    decided_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CHECK (status NOT IN ('DUPLICATE', 'DISTINCT') OR
        (decided_by IS NOT NULL AND decided_at IS NOT NULL AND decision_reason IS NOT NULL
            AND length(btrim(decision_reason)) BETWEEN 1 AND 500)),
    CHECK (status <> 'DUPLICATE' OR original_session_id IS NOT NULL)
);
CREATE UNIQUE INDEX uq_energy_physical_review_active
    ON energy_physical_review(source_scope, external_session_id) WHERE status <> 'SUPERSEDED';
CREATE INDEX ix_energy_session_physical_candidate
    ON energy_session(equipment_id, started_at) WHERE source = 'ENERLINK' AND equipment_id IS NOT NULL;

CREATE TABLE energy_physical_review_candidate (
    review_id UUID NOT NULL REFERENCES energy_physical_review(id),
    session_id UUID NOT NULL REFERENCES energy_session(id),
    session_version BIGINT NOT NULL,
    evidence JSONB NOT NULL,
    PRIMARY KEY (review_id, session_id),
    CHECK (jsonb_typeof(evidence) = 'object')
);
-- Conservar la evidencia revisada en versiones anteriores cuando cambia una candidata.
CREATE TABLE energy_physical_review_candidate_history (
    review_id UUID NOT NULL REFERENCES energy_physical_review(id),
    review_version BIGINT NOT NULL,
    session_id UUID NOT NULL REFERENCES energy_session(id),
    session_version BIGINT NOT NULL,
    evidence JSONB NOT NULL CHECK (jsonb_typeof(evidence) = 'object'),
    superseded_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (review_id, review_version, session_id)
);
CREATE TABLE energy_physical_review_occurrence (
    review_id UUID NOT NULL REFERENCES energy_physical_review(id),
    row_id UUID NOT NULL REFERENCES energy_import_row(id),
    PRIMARY KEY (review_id, row_id),
    UNIQUE (row_id)
);
