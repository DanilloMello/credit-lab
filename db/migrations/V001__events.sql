-- The Event Store (ADR 006): one append-only table, one stream per aggregate.
-- The API writes catalogue streams, the engine writes contract streams.
CREATE TABLE events (
    position       bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    stream_id      text        NOT NULL,
    version        bigint      NOT NULL CHECK (version > 0),
    type           text        NOT NULL,
    schema_version integer     NOT NULL CHECK (schema_version > 0),
    data           jsonb       NOT NULL,
    metadata       jsonb       NOT NULL DEFAULT '{}',
    occurred_at    timestamptz NOT NULL,

    -- Optimistic concurrency: two writers can never both write version N of a stream.
    -- The name is part of the contract: the writers look for it to recognise a conflict.
    CONSTRAINT events_stream_version_key UNIQUE (stream_id, version),

    -- The body describes itself (ADR 004); the columns repeat it for queries and must agree.
    CONSTRAINT events_type_matches_data CHECK (data ->> 'type' IS NOT DISTINCT FROM type),
    CONSTRAINT events_schema_version_matches_data
        CHECK (data ->> 'schemaVersion' IS NOT DISTINCT FROM schema_version::text)
);
