-- Trilha de auditoria do tenant (quem fez o quê).
CREATE TABLE audit_events (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id       UUID,
    actor_username VARCHAR(255),
    action         VARCHAR(30) NOT NULL,
    entity_type    VARCHAR(50) NOT NULL,
    entity_id      UUID,
    details        TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_events_created_at ON audit_events (created_at DESC);
CREATE INDEX idx_audit_events_entity ON audit_events (entity_type, entity_id);
