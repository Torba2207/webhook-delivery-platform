ALTER TABLE deliveries
    ADD COLUMN attempt_count    integer NOT NULL DEFAULT 0,
    ADD COLUMN lease_expires_at timestamptz,
    ADD CHECK ((status = 'IN_PROGRESS') = (lease_expires_at IS NOT NULL));

CREATE INDEX deliveries_pending_idx ON deliveries (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX deliveries_leased_idx ON deliveries (lease_expires_at) WHERE status = 'IN_PROGRESS';

CREATE TABLE delivery_attempts (
    delivery_id     uuid        NOT NULL REFERENCES deliveries (id),
    attempt_number  integer     NOT NULL,
    started_at      timestamptz NOT NULL,
    duration_ms     bigint      NOT NULL,
    response_status integer,
    error           varchar(32),
    PRIMARY KEY (delivery_id, attempt_number),
    CHECK ((response_status IS NULL) <> (error IS NULL))
);
