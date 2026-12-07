ALTER TABLE order_session_snapshots
    ADD COLUMN venue_id BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN synced_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE order_session_snapshots
    ALTER COLUMN venue_id DROP DEFAULT;