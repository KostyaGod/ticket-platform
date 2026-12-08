CREATE SEQUENCE IF NOT EXISTS user_seq START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE;
CREATE SEQUENCE IF NOT EXISTS organization_seq START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE;
CREATE SEQUENCE IF NOT EXISTS user_scope_seq START WITH 1 INCREMENT BY 1 NO MINVALUE NO MAXVALUE;

CREATE TABLE users
(
    id                    BIGINT       NOT NULL DEFAULT nextval('user_seq'),
    username              VARCHAR(80)  NOT NULL,
    email                 VARCHAR(255) NOT NULL,
    password_hash         VARCHAR(255) NOT NULL,
    role                  VARCHAR(80)  NOT NULL DEFAULT 'ROLE_CLIENT',
    user_status           VARCHAR(80)  NOT NULL DEFAULT 'ACTIVE',
    status                VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_users PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uq_users_username_active ON users (username) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_users_email_active ON users (email) WHERE deleted_at IS NULL;

CREATE TABLE organizations
(
    id                    BIGINT       NOT NULL DEFAULT nextval('organization_seq'),
    name                  VARCHAR(255) NOT NULL,
    description           TEXT,
    status                VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_organizations PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uq_organizations_name_active
    ON organizations (LOWER(name))
    WHERE deleted_at IS NULL;

CREATE TABLE user_scopes
(
    id                    BIGINT      NOT NULL DEFAULT nextval('user_scope_seq'),
    user_id               BIGINT      NOT NULL,
    organization_id       BIGINT      NOT NULL,
    venue_id              BIGINT,
    scoped_role           VARCHAR(50) NOT NULL,
    status                VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at            TIMESTAMPTZ,
    deletion_operation_id UUID,
    CONSTRAINT pk_user_scopes PRIMARY KEY (id),
    CONSTRAINT fk_user_scopes_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_scopes_organization FOREIGN KEY (organization_id) REFERENCES organizations (id)
);

CREATE INDEX idx_user_scopes_user_id ON user_scopes (user_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_user_scopes_org_id ON user_scopes (organization_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_user_scopes_venue_id ON user_scopes (venue_id) WHERE venue_id IS NOT NULL AND deleted_at IS NULL;

CREATE UNIQUE INDEX uq_user_scopes_org_level_active
    ON user_scopes (user_id, organization_id, scoped_role)
    WHERE venue_id IS NULL AND deleted_at IS NULL;

CREATE UNIQUE INDEX uq_user_scopes_venue_level_active
    ON user_scopes (user_id, organization_id, venue_id, scoped_role)
    WHERE venue_id IS NOT NULL AND deleted_at IS NULL;