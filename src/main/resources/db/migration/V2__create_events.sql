CREATE TABLE events (
    id              uuid         PRIMARY KEY DEFAULT uuidv7(),
    type            varchar(128) NOT NULL,
    -- text, not jsonb: every delivery attempt must send exactly the same JSON
    data            text         NOT NULL,
    idempotency_key varchar(255) UNIQUE,
    created_at      timestamptz  NOT NULL DEFAULT now()
);
