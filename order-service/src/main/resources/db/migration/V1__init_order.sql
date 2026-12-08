CREATE SEQUENCE IF NOT EXISTS ticket_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE IF NOT EXISTS order_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE IF NOT EXISTS order_item_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE order_session_snapshots
(
    session_id      BIGINT       PRIMARY KEY,
    organization_id BIGINT       NOT NULL,
    venue_id        BIGINT       NOT NULL,
    event_name      VARCHAR(255) NOT NULL,
    venue_name      VARCHAR(255) NOT NULL,
    hall_name       VARCHAR(255) NOT NULL,
    scheduled       BOOLEAN      NOT NULL,
    sales_start_at  TIMESTAMPTZ  NOT NULL,
    sales_end_at    TIMESTAMPTZ  NOT NULL,
    start_at        TIMESTAMPTZ  NOT NULL,
    synced_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_order_session_snapshots_org_venue
    ON order_session_snapshots (organization_id, venue_id);

CREATE TABLE tickets
(
    id               BIGINT PRIMARY KEY      DEFAULT nextval('ticket_seq'),
    event_session_id BIGINT         NOT NULL,
    seat_id          BIGINT         NOT NULL,
    row_number       INT            NOT NULL,
    seat_number      INT            NOT NULL,
    seat_type        VARCHAR(32)    NOT NULL,
    price            NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    ticket_status    VARCHAR(32)    NOT NULL,
    version          BIGINT         NOT NULL DEFAULT 0,
    status           VARCHAR(50)    NOT NULL DEFAULT 'ACTIVE',
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_tickets_session_seat UNIQUE (event_session_id, seat_id),
    CONSTRAINT chk_tickets_status CHECK (ticket_status IN ('AVAILABLE', 'RESERVED', 'SOLD', 'BLOCKED'))
);

CREATE TABLE orders
(
    id              BIGINT PRIMARY KEY      DEFAULT nextval('order_seq'),
    user_id         BIGINT,
    cashier_id      BIGINT,
    order_number    VARCHAR(32)    NOT NULL UNIQUE,
    total_amount    NUMERIC(10, 2) NOT NULL CHECK (total_amount >= 0),
    refunded_amount NUMERIC(10, 2) NOT NULL DEFAULT 0.00
        CHECK (refunded_amount >= 0 AND refunded_amount <= total_amount),
    order_status    VARCHAR(50)    NOT NULL,
    expires_at      TIMESTAMPTZ,
    failure_reason  VARCHAR(255),
    status          VARCHAR(50)    NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT chk_orders_actor CHECK (user_id IS NOT NULL OR cashier_id IS NOT NULL),
    CONSTRAINT chk_orders_status CHECK (
        order_status IN (
                         'PENDING_PAYMENT', 'PAID', 'PARTIALLY_REFUNDED',
                         'REFUNDED', 'FAILED', 'CANCELLED', 'EXPIRED'
            )
        )
);

CREATE TABLE order_items
(
    id               BIGINT PRIMARY KEY      DEFAULT nextval('order_item_seq'),
    order_id         BIGINT         NOT NULL,
    ticket_id        BIGINT         NOT NULL,
    ticket_code      UUID           NOT NULL,
    item_status      VARCHAR(32)    NOT NULL,
    price            NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    event_session_id BIGINT         NOT NULL,
    event_name       VARCHAR(255)   NOT NULL,
    venue_name       VARCHAR(255)   NOT NULL,
    hall_name        VARCHAR(255)   NOT NULL,
    session_start_at TIMESTAMPTZ    NOT NULL,
    row_number       INT            NOT NULL,
    seat_number      INT            NOT NULL,
    seat_type        VARCHAR(32)    NOT NULL,
    status           VARCHAR(50)    NOT NULL DEFAULT 'ACTIVE',
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_order_items_ticket_code UNIQUE (ticket_code),
    CONSTRAINT chk_order_items_status CHECK (
        item_status IN ('PENDING', 'ACTIVE', 'REFUND_PENDING', 'REFUNDED', 'CANCELLED')
        )
);

CREATE UNIQUE INDEX uq_order_items_active_ticket
    ON order_items (ticket_id)
    WHERE item_status IN ('PENDING', 'ACTIVE', 'REFUND_PENDING');

CREATE INDEX idx_tickets_session_id ON tickets (event_session_id);
CREATE INDEX idx_orders_user_id ON orders (user_id);
CREATE INDEX idx_orders_cashier_id ON orders (cashier_id);
CREATE INDEX idx_orders_pending_expires ON orders (expires_at) WHERE order_status = 'PENDING_PAYMENT';
CREATE INDEX idx_order_items_order_id ON order_items (order_id);
CREATE INDEX idx_order_items_session_id ON order_items (event_session_id);