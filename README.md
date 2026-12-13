# AWOS SaaS

API SaaS multi-tenant em **Spring Boot 4 / Java 21 / PostgreSQL**, com isolamento **schema-por-tenant**,
autenticação **JWT** e migrations **Flyway**.

## Arquitetura

```
public (schema)                          tenant_acme (schema)      tenant_globex (schema)
├─ users      (todos os usuários)        ├─ projects               ├─ projects
├─ tenants    (registro dos tenants)     └─ flyway_schema_history  └─ flyway_schema_history
└─ flyway_schema_history
```

* **Login não precisa de tenant**: `users` fica em `public` (username único global). O JWT carrega
  `tenant_id` e `tenant` (slug).
* **Tenant da requisição vem do token**, não do header. `TenantFilter` lê o usuário autenticado e
  coloca o schema em `TenantContext`; `TenantIdentifierResolver` + `SchemaMultiTenantConnectionProvider`
  fazem `SET search_path TO <schema>, public` na conexão. `X-Tenant-ID` só é aceito de um
  `PLATFORM_ADMIN` (para "entrar" num tenant) ou, para usuários de tenant, se for igual ao do token.
* **Dois conjuntos de migrations**:
  * `db/migration` → schema `public` (aplicado pelo Flyway do Spring Boot);
  * `db/tenant` → aplicado em cada schema de tenant (no cadastro e, a cada boot, em todos os existentes).
* Papéis: `PLATFORM_ADMIN` (sem tenant), `TENANT_ADMIN`, `MEMBER`.
* Para criar um novo módulo por tenant: entidade sem `tenant_id` + migration em `db/tenant`
  (veja `project/` como referência).

## Rodando

```bash
docker compose up --build            # app em :8080 e Postgres em :5432
# ou localmente (Postgres do compose): docker compose up db -d && ./mvnw spring-boot:run
```

Variáveis úteis: `JWT_SECRET` (≥ 32 chars), `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_PASSWORD`.

## Endpoints

| Método | Rota | Acesso |
|---|---|---|
| POST | `/api/auth/register-tenant` | público: cria tenant + 1º admin, devolve token |
| POST | `/api/auth/login` | público |
| GET | `/api/me` | autenticado |
| GET/POST/DELETE | `/api/users` | `TENANT_ADMIN` (usuários do próprio tenant) |
| GET/POST/PUT/DELETE | `/api/projects` | usuário do tenant (ou `PLATFORM_ADMIN` + `X-Tenant-ID`) |
| GET | `/api/admin/tenants` | `PLATFORM_ADMIN` |
| PATCH | `/api/admin/tenants/{id}/status` | `PLATFORM_ADMIN` (`{"active": false}` bloqueia o tenant na hora) |
| GET | `/actuator/health`, `/actuator/info` | público |
| GET | `/actuator/prometheus` | `PLATFORM_ADMIN` |

## Exemplo

```bash
# 1) cria o tenant "acme" e já recebe o token
TOKEN=$(curl -s -X POST localhost:8080/api/auth/register-tenant \
  -H 'Content-Type: application/json' \
  -d '{"tenantName":"Acme Inc","slug":"acme","adminUsername":"maria","adminPassword":"senha-forte-123"}' \
  | jq -r .accessToken)

# 2) cria e lista projetos (isolados no schema tenant_acme)
curl -s -X POST localhost:8080/api/projects -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"name":"Primeiro projeto"}'
curl -s localhost:8080/api/projects -H "Authorization: Bearer $TOKEN"

# 3) adiciona um membro ao tenant
curl -s -X POST localhost:8080/api/users -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"username":"joao","password":"outra-senha-123"}'
```

## Testes

```bash
./mvnw test
```

* `JwtServiceTest` — unitário, sem dependências externas.
* `TenantIsolationTest` / `AwosApplicationTests` — integração com **Testcontainers** (precisa de Docker):
  isolamento entre tenants, bloqueio de `X-Tenant-ID` forjado, RBAC e desativação de tenant.

## Pontos de atenção para produção

* O pool Hikari é compartilhado e o `search_path` é trocado por conexão; o provider o restaura ao devolver.
* `TenantFilter` consulta `tenants` a cada requisição autenticada de tenant (para bloquear tenants
  desativados imediatamente). Se virar gargalo, troque por um cache com TTL curto.
* Migrar todos os tenants no boot é simples, mas com centenas de tenants vale mover para um job.
* Não há refresh token / revogação individual: o JWT vale até expirar (`app.security.jwt.expiration`).
