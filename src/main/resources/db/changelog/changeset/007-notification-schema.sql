CREATE TABLE notification_channels
(
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    name         VARCHAR(255) NOT NULL,
    channel_type VARCHAR(50)  NOT NULL,
    config       JSONB,
    is_active    BOOLEAN      NOT NULL DEFAULT true,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ----------------------------------------------------------------

CREATE TABLE notification_rules
(
    id                   UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    name                 VARCHAR(255)  NOT NULL,
    source_type          VARCHAR(50)   NOT NULL,
    source_id            UUID,
    event_type           VARCHAR(100)  NOT NULL,
    severity_filter      VARCHAR(50),
    channel_id           UUID          NOT NULL REFERENCES notification_channels(id),
    message_template     TEXT,
    rate_limit_count     INT,
    rate_limit_window_seconds INT,
    dedup_window_seconds INT,
    is_active            BOOLEAN       NOT NULL DEFAULT true,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_notification_rules_active ON notification_rules (is_active)
    WHERE is_active = true;

-- ----------------------------------------------------------------

CREATE TABLE notification_log
(
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    rule_id         UUID          REFERENCES notification_rules(id),
    channel_id      UUID          REFERENCES notification_channels(id),
    event_type      VARCHAR(100)  NOT NULL,
    severity        VARCHAR(50)   NOT NULL,
    subject         VARCHAR(1000),
    body            TEXT,
    fingerprint     VARCHAR(255),
    source_type     VARCHAR(50),
    source_id       UUID,
    experiment_id   UUID,
    status          VARCHAR(50)   NOT NULL,
    error_message   TEXT,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_notification_log_fingerprint ON notification_log (fingerprint, created_at);
CREATE INDEX idx_notification_log_rule_status ON notification_log (rule_id, status, created_at);
CREATE INDEX idx_notification_log_experiment ON notification_log (experiment_id, created_at)
    WHERE experiment_id IS NOT NULL;
