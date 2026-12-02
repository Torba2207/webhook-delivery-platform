CREATE TABLE deliveries (
    id              uuid        PRIMARY KEY,
    event_id        uuid        NOT NULL REFERENCES events (id),
    endpoint_id     uuid        NOT NULL REFERENCES endpoints (id),
    status          varchar(16) NOT NULL CHECK (status IN ('PENDING', 'IN_PROGRESS', 'SUCCEEDED', 'DEAD')),
    next_attempt_at timestamptz NOT NULL,
    created_at      timestamptz NOT NULL,
    version         bigint      NOT NULL,
    UNIQUE (event_id, endpoint_id)
);
