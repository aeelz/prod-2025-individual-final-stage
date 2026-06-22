CREATE TABLE event_types
(
    id                UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    event_key         VARCHAR(255) NOT NULL UNIQUE,
    name              VARCHAR(500) NOT NULL,
    description       TEXT,
    required_fields   TEXT,
    requires_exposure BOOLEAN      NOT NULL DEFAULT false,
    is_active         BOOLEAN      NOT NULL DEFAULT true,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ----------------------------------------------------------------

CREATE TABLE events
(
    id                 UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id           UUID         NOT NULL UNIQUE,
    event_type         VARCHAR(255) NOT NULL,
    subject_id         VARCHAR(255) NOT NULL,
    decision_id        UUID,
    properties         JSONB,
    event_timestamp    TIMESTAMPTZ  NOT NULL,
    received_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    exposure_confirmed BOOLEAN      NOT NULL DEFAULT false,
    experiment_id      UUID,
    variant_id         UUID,

    CONSTRAINT fk_events_event_type FOREIGN KEY (event_type) REFERENCES event_types (event_key)
);

CREATE UNIQUE INDEX idx_events_event_id ON events (event_id);
CREATE INDEX idx_events_decision ON events (decision_id) WHERE decision_id IS NOT NULL;
CREATE INDEX idx_events_experiment_type_ts ON events (experiment_id, event_type, event_timestamp)
    WHERE experiment_id IS NOT NULL;
CREATE INDEX idx_events_subject ON events (subject_id, event_timestamp);