-- Plano de cobrança do tenant (define os limites de usuários/projetos).
ALTER TABLE tenants ADD COLUMN plan VARCHAR(20) NOT NULL DEFAULT 'FREE';
