-- attempt_count never decreases and identifies the lease; attempts_in_cycle starts over after a manual retry
ALTER TABLE deliveries ADD COLUMN attempts_in_cycle integer NOT NULL DEFAULT 0;
UPDATE deliveries SET attempts_in_cycle = attempt_count;

CREATE INDEX deliveries_status_idx ON deliveries (status, created_at DESC, id DESC);
