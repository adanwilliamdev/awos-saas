-- Reserva de slug durante o onboarding: o tenant nasce como (active=false, provisioning=true),
-- o schema é criado depois e só então o tenant é ativado. Isso garante que apenas quem
-- reservou o slug (constraint UNIQUE) pode criar ou remover o schema correspondente.
ALTER TABLE tenants ADD COLUMN provisioning BOOLEAN NOT NULL DEFAULT FALSE;
