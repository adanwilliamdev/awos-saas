# AWOS SaaS

API SaaS multi-tenant em **Spring Boot 4 / Java 21 / PostgreSQL**, com isolamento **schema-por-tenant**,
autenticação **JWT** e migrations **Flyway**.

## Arquitetura

```
public (schema)                          tenant_acme (schema)      tenant_globex (schema)
├─ users          (todos os usuários)    ├─ projects               ├─ projects
├─ tenants        (registro + plano)     ├─ tasks                  ├─ tasks
├─ refresh_tokens (sessões)              ├─ audit_events           ├─ audit_events
└─ flyway_schema_history                 └─ flyway_schema_history  └─ flyway_schema_history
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
* **Planos** (`FREE`, `PRO`, `ENTERPRISE`): cada plano limita usuários e projetos do tenant
  (FREE 5/3, PRO 50/100, ENTERPRISE ilimitado). Estourar o limite responde **402**. Só o
  `PLATFORM_ADMIN` troca o plano. Os limites ficam no enum `Plan`.
* **Sessões**: access token JWT curto + **refresh token opaco com rotação**. Só o hash SHA-256 do refresh
  é guardado. Apresentar de novo um refresh já usado (sinal de roubo) revoga todas as sessões do usuário.
  Desabilitar usuário ou trocar a senha também derruba as sessões.
* **Auditoria**: criar/alterar/remover projeto, tarefa ou usuário grava um evento no schema do tenant, na
  mesma transação da operação.
* **Cache de tenant**: o `TenantFilter` usa `TenantDirectory` (TTL curto, `app.tenants.cache-ttl`) em vez de
  consultar `tenants` a cada requisição. Desativar um tenant invalida o cache na hora.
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
| POST | `/api/auth/register-tenant` | público: cria tenant (plano FREE) + 1º admin, devolve tokens |
| POST | `/api/auth/login` | público |
| POST | `/api/auth/refresh` | público: troca o refresh token por um par novo (rotação) |
| POST | `/api/auth/logout` | público: revoga o refresh token enviado |
| GET | `/api/me` | autenticado |
| POST | `/api/me/password` | autenticado: troca a senha e revoga as sessões |
| GET | `/api/tenant` | usuário do tenant: plano e consumo vs. limites |
| GET/POST | `/api/users` | `TENANT_ADMIN` (usuários do próprio tenant) |
| PATCH/DELETE | `/api/users/{id}` | `TENANT_ADMIN` (papel, habilitar/desabilitar, remover) |
| GET/POST/PUT/DELETE | `/api/projects` | usuário do tenant (ou `PLATFORM_ADMIN` + `X-Tenant-ID`); lista paginada (`page`, `size`, `status`) |
| GET/POST | `/api/projects/{id}/tasks` | usuário do tenant; lista paginada (`status`, `assigneeId`, `page`, `size`) |
| GET | `/api/tasks/mine` | tarefas atribuídas a mim (`status`, `page`, `size`) |
| GET/PUT/DELETE | `/api/tasks/{id}` | usuário do tenant |
| PATCH | `/api/tasks/{id}/status` | usuário do tenant (`{"status":"DONE"}`) |
| GET | `/api/audit` | `TENANT_ADMIN` (ou `PLATFORM_ADMIN` + `X-Tenant-ID`); filtro `entityType` = `PROJECT`/`TASK`/`USER` |
| GET | `/api/admin/tenants` | `PLATFORM_ADMIN` |
| PATCH | `/api/admin/tenants/{id}/status` | `PLATFORM_ADMIN` (`{"active": false}` bloqueia o tenant na hora) |
| PATCH | `/api/admin/tenants/{id}/plan` | `PLATFORM_ADMIN` (`{"plan": "PRO"}`) |
| GET | `/actuator/health`, `/actuator/info` | público |
| GET | `/actuator/prometheus` | `PLATFORM_ADMIN` |

Listas paginadas respondem `{ "content": [...], "page", "size", "totalElements", "totalPages" }` (`size` máx. 100).
Erros de negócio seguem RFC 9457 (`application/problem+json`); `402` = limite do plano.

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

# 2b) cria uma tarefa no projeto (use o id devolvido acima) e muda o status
curl -s -X POST localhost:8080/api/projects/$PROJECT_ID/tasks -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"title":"Escrever docs","priority":"HIGH","dueDate":"2030-01-31"}'
curl -s -X PATCH localhost:8080/api/tasks/$TASK_ID/status -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"status":"DONE"}'

# 3) adiciona um membro ao tenant
curl -s -X POST localhost:8080/api/users -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"username":"joao","password":"outra-senha-123"}'

# 4) renova a sessão (o refresh token antigo deixa de valer)
curl -s -X POST localhost:8080/api/auth/refresh -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$REFRESH_TOKEN\"}"
```

## Testes

```bash
./mvnw test
```

* `JwtServiceTest` — unitário, sem dependências externas.
* `PlanTest` — unitário: regras dos limites de plano.
* `TenantIsolationTest` / `AwosApplicationTests` — integração com **Testcontainers** (precisa de Docker):
  isolamento entre tenants, bloqueio de `X-Tenant-ID` forjado, RBAC e desativação de tenant.
* `SaasFeaturesTest` — integração: rotação e reuso de refresh token, logout, troca de senha, tarefas
  (filtros, isolamento, assignee), limites de plano e upgrade, desabilitar usuário, auditoria e paginação.

## Pontos de atenção para produção

* O pool Hikari é compartilhado e o `search_path` é trocado por conexão; o provider o restaura ao devolver.
* O cache de tenants (`TenantDirectory`) é local a cada instância: com várias réplicas, desativar um tenant
  pode levar até `app.tenants.cache-ttl` (5s) para valer nas outras. Use `0s` para desligar o cache.
* Limites de plano são verificados com "contar e depois inserir": duas criações simultâneas no limite podem
  passar por 1 unidade. Se isso importar, trave a linha do tenant (`SELECT ... FOR UPDATE`) na criação.
* Migrar todos os tenants no boot é simples, mas com centenas de tenants vale mover para um job.
* O **access token** continua sem revogação individual: desabilitar um usuário ou trocar a senha derruba
  os refresh tokens, mas o JWT já emitido vale até expirar (`app.security.jwt.expiration`, 60m). Reduza
  esse valor se precisar de corte mais rápido.
* A rotação de refresh token é estrita: duas abas renovando com o mesmo token ao mesmo tempo contam como
  reuso e encerram a sessão. Clientes devem serializar a renovação.
* Falta rate limiting no login e no registro de tenants.
