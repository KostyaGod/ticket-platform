ALTER TABLE payments
    ADD COLUMN refunded_amount NUMERIC(10, 2) NOT NULL DEFAULT 0.00;

ALTER TABLE payments
    DROP CONSTRAINT chk_payments_status;

ALTER TABLE payments
    ADD CONSTRAINT chk_payments_status
        CHECK (payment_status IN ('PENDING', 'SUCCEEDED', 'PARTIALLY_REFUNDED', 'FAILED', 'REFUNDED'));

ALTER TABLE payments
    ADD CONSTRAINT chk_payments_refunded_amount
        CHECK (refunded_amount >= 0 AND refunded_amount <= amount);