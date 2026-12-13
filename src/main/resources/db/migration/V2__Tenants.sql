-- Registro dos tenants (schema public). Cada tenant tem um schema próprio.
CREATE TABLE tenants (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(255) NOT NULL,
    slug        VARCHAR(41)  NOT NULL UNIQUE,
    schema_name VARCHAR(63)  NOT NULL UNIQUE,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Usuários continuam em public (login não precisa saber o tenant).
-- tenant_id NULL = administrador da plataforma.
ALTER TABLE users
    ADD COLUMN tenant_id  UUID REFERENCES tenants (id),
    ADD COLUMN enabled    BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE INDEX idx_users_tenant_id ON users (tenant_id);
