--liquibase formatted sql

--changeset halcyon:008-learnings-schema

CREATE TABLE experiment_learnings
(
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    experiment_id   UUID        NOT NULL UNIQUE REFERENCES experiments (id),
    hypothesis      TEXT,
    main_metric_key VARCHAR(255),
    guardrails_summary JSONB,
    result          VARCHAR(50),
    outcome_summary TEXT,
    tags            JSONB,
    links           JSONB,
    notes           TEXT,
    is_complete     BOOLEAN     NOT NULL DEFAULT FALSE,
    created_by      UUID        NOT NULL REFERENCES users (id),
    updated_by      UUID        NOT NULL REFERENCES users (id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_learnings_experiment_id ON experiment_learnings (experiment_id);
CREATE INDEX idx_learnings_result ON experiment_learnings (result);
CREATE INDEX idx_learnings_created_by ON experiment_learnings (created_by);
CREATE INDEX idx_learnings_created_at ON experiment_learnings (created_at);
CREATE INDEX idx_learnings_main_metric_key ON experiment_learnings (main_metric_key);
CREATE INDEX idx_learnings_fts ON experiment_learnings
    USING GIN (to_tsvector('english', coalesce(hypothesis, '') || ' ' || coalesce(notes, '') || ' ' || coalesce(outcome_summary, '')));

CREATE TABLE learning_change_log
(
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    learning_id  UUID        NOT NULL REFERENCES experiment_learnings (id),
    changed_by   UUID        NOT NULL REFERENCES users (id),
    changed_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    action       VARCHAR(50) NOT NULL,
    old_snapshot JSONB,
    new_snapshot JSONB       NOT NULL
);

CREATE INDEX idx_learning_changelog_learning_id ON learning_change_log (learning_id);
