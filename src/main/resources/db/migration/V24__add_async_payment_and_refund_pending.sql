ALTER TABLE orders
    ADD COLUMN failure_reason VARCHAR(255);

ALTER TABLE order_items
    DROP CONSTRAINT chk_order_items_status;

ALTER TABLE order_items
    ADD CONSTRAINT chk_order_items_status
        CHECK (item_status IN ('PENDING', 'ACTIVE', 'REFUND_PENDING', 'REFUNDED', 'CANCELLED'));

DROP INDEX uq_order_items_active_ticket;

CREATE UNIQUE INDEX uq_order_items_active_ticket
    ON order_items (ticket_id)
    WHERE item_status IN ('PENDING', 'ACTIVE', 'REFUND_PENDING');