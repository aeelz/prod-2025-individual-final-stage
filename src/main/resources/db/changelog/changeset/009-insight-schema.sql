--liquibase formatted sql

--changeset insight:009-event-audit-log
CREATE TABLE event_audit_log (
    id              UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    experiment_id   UUID,
    event_id        UUID,
    event_type_key  VARCHAR(255),
    subject_id      VARCHAR(255),
    outcome         VARCHAR(32)  NOT NULL,
    reason          VARCHAR(512),
    created_at      TIMESTAMPTZ  DEFAULT now() NOT NULL
);

CREATE INDEX idx_audit_experiment ON event_audit_log(experiment_id);
CREATE INDEX idx_audit_outcome    ON event_audit_log(experiment_id, outcome);
CREATE INDEX idx_audit_created    ON event_audit_log(created_at);
