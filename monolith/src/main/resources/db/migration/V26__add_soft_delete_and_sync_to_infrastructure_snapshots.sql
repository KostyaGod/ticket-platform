ALTER TABLE city_snapshot
    ADD COLUMN deleted_at TIMESTAMPTZ,
    ADD COLUMN deletion_operation_id UUID,
    ADD COLUMN synced_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE venue_snapshot
    ADD COLUMN deleted_at TIMESTAMPTZ,
    ADD COLUMN deletion_operation_id UUID,
    ADD COLUMN synced_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE hall_snapshot
    ADD COLUMN deleted_at TIMESTAMPTZ,
    ADD COLUMN deletion_operation_id UUID,
    ADD COLUMN synced_at TIMESTAMPTZ NOT NULL DEFAULT NOW();