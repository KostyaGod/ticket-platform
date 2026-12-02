CREATE TABLE order_session_snapshots
(
    session_id     BIGINT PRIMARY KEY,
    event_name     VARCHAR(255) NOT NULL,
    venue_name     VARCHAR(255) NOT NULL,
    hall_name      VARCHAR(255) NOT NULL,
    scheduled      BOOLEAN      NOT NULL,
    sales_start_at TIMESTAMPTZ  NOT NULL,
    sales_end_at   TIMESTAMPTZ  NOT NULL,
    start_at       TIMESTAMPTZ  NOT NULL
);