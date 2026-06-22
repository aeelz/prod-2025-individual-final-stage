CREATE TABLE metric_definitions
(
    id                UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    metric_key        VARCHAR(255) NOT NULL UNIQUE,
    name              VARCHAR(500) NOT NULL,
    description       TEXT,
    aggregation       JSONB        NOT NULL,
    requires_exposure BOOLEAN      NOT NULL DEFAULT true,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO metric_definitions (metric_key, name, aggregation, requires_exposure)
VALUES ('conversion_rate', 'Conversion Rate',
        '{"type":"ratio","numerator_event":"conversion","denominator_event":"exposure"}', true),
       ('error_rate', 'Error Rate',
        '{"type":"ratio","numerator_event":"error","denominator_event":"exposure"}', false),
       ('avg_latency', 'Average Latency',
        '{"type":"average","event":"page_load","field":"latency_ms"}', false),
       ('exposure_count', 'Exposure Count',
        '{"type":"count","event":"exposure"}', false);