CREATE TABLE participation_policy
(
    id                         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    max_concurrent_experiments INTEGER     NOT NULL DEFAULT 5,
    cooldown_seconds           INTEGER     NOT NULL DEFAULT 0,
    is_global                  BOOLEAN     NOT NULL DEFAULT true,
    created_at                 TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO participation_policy (max_concurrent_experiments, cooldown_seconds, is_global)
VALUES (5, 0, true);

-- ----------------------------------------------------------------

CREATE TABLE decisions
(
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    subject_id  VARCHAR(255) NOT NULL,
    flag_key    VARCHAR(255) NOT NULL,
    experiment_id UUID,
    variant_id  UUID,
    variant_key VARCHAR(100),
    value       TEXT         NOT NULL DEFAULT '',
    reason      VARCHAR(30)  NOT NULL,
    metadata    JSONB,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_decisions_subject_flag ON decisions (subject_id, flag_key);
CREATE INDEX idx_decisions_experiment ON decisions (experiment_id) WHERE experiment_id IS NOT NULL;
CREATE INDEX idx_decisions_created_at ON decisions (created_at);

-- ----------------------------------------------------------------

CREATE TABLE subject_participations
(
    subject_id    VARCHAR(255) NOT NULL,
    experiment_id UUID         NOT NULL REFERENCES experiments (id),
    variant_id    UUID         NOT NULL,
    assigned_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    released_at   TIMESTAMPTZ,
    PRIMARY KEY (subject_id, experiment_id)
);

CREATE INDEX idx_sp_subject_active ON subject_participations (subject_id) WHERE released_at IS NULL;
CREATE INDEX idx_sp_subject_released ON subject_participations (subject_id, released_at DESC) WHERE released_at IS NOT NULL;
