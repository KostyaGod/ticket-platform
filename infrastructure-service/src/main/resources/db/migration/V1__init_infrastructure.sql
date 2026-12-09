CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE SEQUENCE IF NOT EXISTS city_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS venue_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS hall_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS seat_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE cities
(
    id                    BIGINT       NOT NULL DEFAULT nextval('city_seq'),
    name                  VARCHAR(255) NOT NULL,
    timezone              VARCHAR(64)  NOT NULL,
    status                VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_cities PRIMARY KEY (id)
);

CREATE TABLE venues
(
    id                    BIGINT       NOT NULL DEFAULT nextval('venue_seq'),
    city_id               BIGINT       NOT NULL,
    organization_id       BIGINT       NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    status                VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_venues PRIMARY KEY (id),
    CONSTRAINT fk_venues_city FOREIGN KEY (city_id) REFERENCES cities (id)
);

CREATE TABLE halls
(
    id                    BIGINT       NOT NULL DEFAULT nextval('hall_seq'),
    venue_id              BIGINT       NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    status                VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_halls PRIMARY KEY (id),
    CONSTRAINT fk_halls_venue FOREIGN KEY (venue_id) REFERENCES venues (id)
);

CREATE TABLE seats
(
    id                    BIGINT      NOT NULL DEFAULT nextval('seat_seq'),
    hall_id               BIGINT      NOT NULL,
    row_number            INTEGER     NOT NULL,
    seat_number           INTEGER     NOT NULL,
    seat_type             VARCHAR(32) NOT NULL DEFAULT 'STANDARD',
    status                VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_seats PRIMARY KEY (id),
    CONSTRAINT fk_seats_hall FOREIGN KEY (hall_id) REFERENCES halls (id),
    CONSTRAINT chk_seats_seat_type CHECK (seat_type IN ('STANDARD', 'COMFORT', 'VIP', 'ACCESSIBLE'))
);

CREATE UNIQUE INDEX uq_venues_city_name_active ON venues (city_id, name) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_halls_venue_name_active ON halls (venue_id, name) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_seats_hall_row_number_active ON seats (hall_id, row_number, seat_number) WHERE deleted_at IS NULL;

CREATE INDEX idx_venues_city_id ON venues (city_id);
CREATE INDEX idx_venues_organization_id ON venues (organization_id);
CREATE INDEX idx_halls_venue_id ON halls (venue_id);
CREATE INDEX idx_seats_hall_id ON seats (hall_id);
CREATE INDEX idx_cities_lower_name_trgm ON cities USING gin (lower(name) gin_trgm_ops);
CREATE INDEX idx_venues_lower_name_trgm ON venues USING gin (lower(name) gin_trgm_ops);
CREATE INDEX idx_halls_lower_name_trgm ON halls USING gin (lower(name) gin_trgm_ops);