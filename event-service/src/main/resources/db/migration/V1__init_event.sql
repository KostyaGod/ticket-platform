CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE SEQUENCE IF NOT EXISTS event_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS event_session_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE city_snapshot
(
    city_id               BIGINT       NOT NULL,
    city_name             VARCHAR(255) NOT NULL,
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    synced_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_city_snapshot PRIMARY KEY (city_id)
);

CREATE TABLE venue_snapshot
(
    venue_id              BIGINT       NOT NULL,
    city_id               BIGINT       NOT NULL,
    organization_id       BIGINT       NOT NULL,
    venue_name            VARCHAR(255) NOT NULL,
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    synced_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_venue_snapshot PRIMARY KEY (venue_id),
    CONSTRAINT fk_venue_snapshot_city FOREIGN KEY (city_id) REFERENCES city_snapshot (city_id) ON DELETE CASCADE
);

CREATE INDEX idx_venue_snapshot_city_id ON venue_snapshot (city_id);
CREATE INDEX idx_venue_snapshot_organization_id ON venue_snapshot (organization_id);

CREATE TABLE hall_snapshot
(
    hall_id               BIGINT       NOT NULL,
    venue_id              BIGINT       NOT NULL,
    hall_name             VARCHAR(255) NOT NULL,
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    synced_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_hall_snapshot PRIMARY KEY (hall_id),
    CONSTRAINT fk_hall_snapshot_venue FOREIGN KEY (venue_id) REFERENCES venue_snapshot (venue_id) ON DELETE CASCADE
);

CREATE TABLE events
(
    id                    BIGINT       NOT NULL DEFAULT nextval('event_seq'),
    name                  VARCHAR(255) NOT NULL,
    description           TEXT,
    duration              INTEGER,
    category              VARCHAR(100),
    age_limit             INTEGER,
    organizer             VARCHAR(255),
    release_date          DATE,
    status                VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_events PRIMARY KEY (id),
    CONSTRAINT age_limit_check CHECK (age_limit >= 0 AND age_limit <= 150)
);

CREATE INDEX idx_events_lower_name_trgm ON events USING gin (lower(name) gin_trgm_ops);

CREATE TABLE event_sessions
(
    id                    BIGINT      NOT NULL DEFAULT nextval('event_session_seq'),
    event_id              BIGINT      NOT NULL,
    hall_id               BIGINT      NOT NULL,
    venue_id              BIGINT      NOT NULL,
    city_id               BIGINT      NOT NULL,
    organization_id       BIGINT      NOT NULL,
    event_status          VARCHAR(50) NOT NULL,
    status                VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
    sales_start_at        TIMESTAMPTZ NOT NULL,
    sales_end_at          TIMESTAMPTZ NOT NULL,
    start_at              TIMESTAMPTZ NOT NULL,
    end_at                TIMESTAMPTZ NOT NULL,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_event_sessions PRIMARY KEY (id),
    CONSTRAINT fk_event_sessions_event FOREIGN KEY (event_id) REFERENCES events (id),
    CONSTRAINT fk_event_sessions_city FOREIGN KEY (city_id) REFERENCES city_snapshot (city_id),
    CONSTRAINT fk_event_sessions_venue FOREIGN KEY (venue_id) REFERENCES venue_snapshot (venue_id),
    CONSTRAINT fk_event_sessions_hall FOREIGN KEY (hall_id) REFERENCES hall_snapshot (hall_id),
    CONSTRAINT chk_event_sessions_sales_period CHECK (sales_start_at < sales_end_at),
    CONSTRAINT chk_event_sessions_period CHECK (start_at < end_at)
);

CREATE INDEX idx_event_sessions_event_id ON event_sessions (event_id);
CREATE INDEX idx_event_sessions_hall_id ON event_sessions (hall_id);
CREATE INDEX idx_event_sessions_venue_id ON event_sessions (venue_id);
CREATE INDEX idx_event_sessions_city_status_start ON event_sessions (city_id, event_status, start_at);
CREATE INDEX idx_event_sessions_organization_city_status_start ON event_sessions (organization_id, city_id, event_status, start_at);