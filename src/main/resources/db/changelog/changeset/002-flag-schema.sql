CREATE TABLE feature_flags
(
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    flag_key      VARCHAR(255) NOT NULL UNIQUE,
    value_type    VARCHAR(20)  NOT NULL CHECK (value_type IN ('STRING', 'NUMBER', 'BOOLEAN')),
    default_value TEXT         NOT NULL,
    description   TEXT,
    owner_id      UUID REFERENCES users (id),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_ff_flag_key ON feature_flags (flag_key);