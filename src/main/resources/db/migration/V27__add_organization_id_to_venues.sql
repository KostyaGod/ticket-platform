
ALTER TABLE venue_snapshot
    ADD COLUMN organization_id BIGINT NOT NULL DEFAULT 1;
ALTER TABLE venue_snapshot
    ALTER COLUMN organization_id DROP DEFAULT;
CREATE INDEX idx_venue_snapshot_organization_id ON venue_snapshot (organization_id);

ALTER TABLE order_session_snapshots
    ADD COLUMN organization_id BIGINT NOT NULL DEFAULT 1;
ALTER TABLE order_session_snapshots
    ALTER COLUMN organization_id DROP DEFAULT;
CREATE INDEX idx_order_session_snapshots_org_venue
    ON order_session_snapshots (organization_id, venue_id);