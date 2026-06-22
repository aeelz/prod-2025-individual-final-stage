CREATE TABLE experiments
(
    id                 UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    flag_key           VARCHAR(255) NOT NULL REFERENCES feature_flags (flag_key),
    name               VARCHAR(500) NOT NULL,
    description        TEXT,
    status             VARCHAR(30)  NOT NULL DEFAULT 'DRAFT',
    conflict_domains   JSONB        NOT NULL DEFAULT '[]',
    priority           INTEGER      NOT NULL DEFAULT 0,
    bid                DECIMAL(15,4) NOT NULL DEFAULT 0,
    version            INTEGER      NOT NULL DEFAULT 1,
    traffic_percentage DECIMAL(5,4) NOT NULL CHECK (traffic_percentage > 0 AND traffic_percentage <= 1),
    targeting_rules    JSONB,
    outcome            VARCHAR(30),
    outcome_comment    TEXT,
    winner_variant_id  UUID,
    owner_id           UUID         NOT NULL REFERENCES users (id),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    started_at         TIMESTAMPTZ,
    completed_at       TIMESTAMPTZ,
    salt               VARCHAR(64)  NOT NULL DEFAULT encode(gen_random_bytes(16), 'hex')
);

CREATE INDEX idx_exp_active_by_flag ON experiments (flag_key) WHERE status = 'RUNNING';
CREATE UNIQUE INDEX idx_exp_one_active_per_flag ON experiments (flag_key) WHERE status IN ('RUNNING', 'PAUSED', 'ROLLBACK');
CREATE INDEX idx_exp_conflict_domains ON experiments USING gin (conflict_domains) WHERE status IN ('RUNNING', 'PAUSED', 'ROLLBACK');
CREATE INDEX idx_exp_owner ON experiments (owner_id);
CREATE INDEX idx_exp_status ON experiments (status);

CREATE TABLE variants
(
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    experiment_id UUID         NOT NULL REFERENCES experiments (id) ON DELETE CASCADE,
    variant_key   VARCHAR(100) NOT NULL,
    value         TEXT         NOT NULL,
    weight        DECIMAL(5,4) NOT NULL CHECK (weight > 0 AND weight <= 1),
    is_control    BOOLEAN      NOT NULL DEFAULT false,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    UNIQUE (experiment_id, variant_key)
);

CREATE INDEX idx_variants_experiment ON variants (experiment_id);

CREATE TABLE experiment_versions
(
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    experiment_id   UUID        NOT NULL REFERENCES experiments (id),
    version         INTEGER     NOT NULL,
    config_snapshot JSONB       NOT NULL,
    changed_by      UUID REFERENCES users (id),
    changed_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    UNIQUE (experiment_id, version)
);

CREATE INDEX idx_exp_versions_experiment ON experiment_versions (experiment_id);

CREATE TABLE guardrails
(
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    experiment_id UUID         NOT NULL REFERENCES experiments (id) ON DELETE CASCADE,
    metric_key    VARCHAR(255) NOT NULL,
    threshold     DECIMAL      NOT NULL,
    window_seconds INTEGER     NOT NULL,
    action        VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT chk_guardrail_action CHECK (action IN ('PAUSE', 'ROLLBACK')),
    CONSTRAINT chk_guardrail_window CHECK (window_seconds > 0)
);

CREATE INDEX idx_guardrails_experiment ON guardrails (experiment_id);

CREATE TABLE experiment_metrics
(
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    experiment_id UUID         NOT NULL REFERENCES experiments (id) ON DELETE CASCADE,
    metric_key    VARCHAR(255) NOT NULL,
    is_primary    BOOLEAN      NOT NULL DEFAULT false,

    CONSTRAINT uq_metric_per_exp UNIQUE (experiment_id, metric_key)
);

CREATE INDEX idx_exp_metrics_experiment ON experiment_metrics (experiment_id);

CREATE TABLE experiment_reviews
(
    id                 UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    experiment_id      UUID        NOT NULL REFERENCES experiments (id) ON DELETE CASCADE,
    reviewer_id        UUID        NOT NULL REFERENCES users (id),
    experiment_version INTEGER     NOT NULL DEFAULT 1,
    decision           VARCHAR(30) NOT NULL,
    comment       TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_review_decision CHECK (decision IN ('APPROVED', 'CHANGES_REQUESTED', 'REJECTED'))
);

CREATE INDEX idx_reviews_experiment ON experiment_reviews (experiment_id);

CREATE TABLE approver_groups
(
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    experimenter_id UUID        NOT NULL REFERENCES users (id),
    min_approvals   INTEGER     NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_approver_group_per_experimenter UNIQUE (experimenter_id),
    CONSTRAINT chk_min_approvals CHECK (min_approvals >= 1)
);

CREATE TABLE approver_group_members
(
    group_id    UUID NOT NULL REFERENCES approver_groups (id) ON DELETE CASCADE,
    approver_id UUID NOT NULL REFERENCES users (id),
    PRIMARY KEY (group_id, approver_id)
);

CREATE TABLE guardrail_triggers
(
    id             UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    experiment_id  UUID         NOT NULL REFERENCES experiments (id),
    guardrail_id   UUID REFERENCES guardrails (id),
    metric_key     VARCHAR(255) NOT NULL,
    threshold      DECIMAL      NOT NULL,
    window_seconds INTEGER      NOT NULL,
    actual_value   DECIMAL      NOT NULL,
    action         VARCHAR(20)  NOT NULL,
    triggered_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT chk_gt_action CHECK (action IN ('PAUSE', 'ROLLBACK'))
);

CREATE INDEX idx_gt_experiment ON guardrail_triggers (experiment_id);
CREATE INDEX idx_gt_triggered_at ON guardrail_triggers (triggered_at);
