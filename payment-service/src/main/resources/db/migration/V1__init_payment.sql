CREATE SEQUENCE IF NOT EXISTS payment_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE payments
(
    id                      BIGINT PRIMARY KEY      DEFAULT nextval('payment_seq'),
    order_id                BIGINT         NOT NULL,
    amount                  NUMERIC(10, 2) NOT NULL CHECK (amount >= 0),
    refunded_amount         NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    payment_method          VARCHAR(32)    NOT NULL,
    payment_status          VARCHAR(32)    NOT NULL,
    external_transaction_id VARCHAR(128),
    failure_reason          VARCHAR(255),
    status                  VARCHAR(50)    NOT NULL DEFAULT 'ACTIVE',
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT chk_payments_method
        CHECK (payment_method IN ('CARD', 'CASH', 'OTHER')),
    CONSTRAINT chk_payments_status
        CHECK (payment_status IN ('PENDING', 'SUCCEEDED', 'PARTIALLY_REFUNDED', 'FAILED', 'REFUNDED')),
    CONSTRAINT chk_payments_refunded_amount
        CHECK (refunded_amount >= 0 AND refunded_amount <= amount)
);

CREATE INDEX idx_payments_order_id ON payments (order_id);

CREATE UNIQUE INDEX uq_payments_order_active_paid
    ON payments (order_id)
    WHERE payment_status IN ('SUCCEEDED', 'PARTIALLY_REFUNDED', 'REFUNDED');

CREATE TABLE processed_refund_events
(
    event_id     UUID PRIMARY KEY,
    order_id     BIGINT         NOT NULL,
    amount       NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    processed_at TIMESTAMPTZ    NOT NULL DEFAULT now()
);