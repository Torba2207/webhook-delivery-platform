-- Supports the fan-out lookup of enabled endpoints by event type
CREATE INDEX endpoints_event_types_idx ON endpoints USING gin (event_types) WHERE enabled;
