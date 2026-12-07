ALTER TABLE seats
    ADD COLUMN seat_type VARCHAR(32) NOT NULL DEFAULT 'STANDARD';

ALTER TABLE seats
    ADD CONSTRAINT chk_seats_seat_type
        CHECK (seat_type IN ('STANDARD', 'COMFORT', 'VIP', 'ACCESSIBLE'));