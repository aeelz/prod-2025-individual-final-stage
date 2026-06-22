--liquibase formatted sql

--changeset insight:010-report-share-links
CREATE TABLE report_share_links (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    token         UUID NOT NULL UNIQUE,
    experiment_id UUID NOT NULL,
    from_ts       TIMESTAMPTZ,
    to_ts         TIMESTAMPTZ,
    created_by    UUID REFERENCES users(id),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_share_links_token      ON report_share_links(token);
CREATE INDEX idx_share_links_experiment ON report_share_links(experiment_id);
