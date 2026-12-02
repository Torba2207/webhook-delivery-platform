CREATE TABLE endpoints (
    id          uuid          PRIMARY KEY,
    url         varchar(2048) NOT NULL,
    event_types varchar(128)[] NOT NULL CHECK (cardinality(event_types) > 0),
    secret      varchar(128)  NOT NULL,
    enabled     boolean       NOT NULL,
    created_at  timestamptz   NOT NULL,
    updated_at  timestamptz   NOT NULL,
    version     bigint        NOT NULL
);
