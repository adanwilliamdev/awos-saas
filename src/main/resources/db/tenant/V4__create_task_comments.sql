-- Comentários de tarefas. Executado dentro do schema de CADA tenant.
-- author_id referencia public.users, que mora em outro schema: sem FK, a regra fica no service.
-- author_username é denormalizado de propósito: o histórico continua legível se o usuário for removido.
CREATE TABLE task_comments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id         UUID        NOT NULL REFERENCES tasks (id) ON DELETE CASCADE,
    author_id       UUID,
    author_username VARCHAR(255),
    body            TEXT        NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_task_comments_task_created ON task_comments (task_id, created_at);
