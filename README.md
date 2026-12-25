# 💳 API Gateway de Pagamentos

![Java](https://img.shields.io/badge/Java-25-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.6-brightgreen)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue)
![JWT](https://img.shields.io/badge/Auth-JWT-yellow)
![Status](https://img.shields.io/badge/status-em%20desenvolvimento-yellow)
![License](https://img.shields.io/badge/licença-MIT-green)

> API REST de gateway de pagamentos simplificado, desenvolvida em Spring Boot com foco em segurança, boas práticas e integração com serviços Azure.

---

## 📖 Descrição

Este projeto simula um gateway de pagamentos no estilo "Mercado Pago em miniatura". A API recebe pedidos de pagamento, processa via mock, persiste no banco de dados e notifica o lojista via webhook.

Foi desenvolvido como projeto de portfólio com foco em:
- Segurança com autenticação JWT e controle de acesso por roles
- Boas práticas de API REST (idempotência, rate limiting, tratamento de erros)
- Integração com serviços Azure (planejado para as próximas fases)

---

## 🚦 Status do Projeto

| Fase | Descrição | Status |
|---|---|---|
| Fase 1 | Desenvolvimento local completo | ✅ Concluída |
| Fase 2 | Migração para Microsoft Entra ID | 🔜 Planejada |
| Fase 3 | Deploy na Azure | 🔜 Planejada |

---

## 🛠️ Tecnologias

| Tecnologia | Versão | Uso |
|---|---|---|
| Java | 25 | Linguagem principal |
| Spring Boot | 4.0.6 | Framework principal |
| Spring Security | — | Autenticação e autorização |
| Spring Data JPA | — | Acesso ao banco de dados |
| PostgreSQL | 16 | Banco de dados |
| JJWT | 0.12.5 | Geração e validação de tokens JWT |
| Bucket4j | 8.10.1 | Rate limiting |
| Caffeine | — | Cache dos clientes do rate limiting |
| Lombok | — | Redução de boilerplate |
| Docker | — | Banco local em container |
| JUnit 5 + Mockito | — | Testes unitários e de controller |
| H2 | — | Banco em memória para testes |

---

## ⚙️ Como Instalar e Rodar

### Pré-requisitos

- Java 25+
- Maven (ou usar o `mvnw` incluído)
- Docker Desktop

### 1. Clone o repositório

```bash
git clone https://github.com/AllanGiaretta26/api-pagamentos.git
cd api-pagamentos
```

### 2. Configure o arquivo de propriedades

Copie o arquivo de exemplo e preencha com suas configurações:

```bash
cp src/main/resources/application-examples.yaml src/main/resources/application.yaml
```

Edite o `application.yaml` com suas credenciais:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/pagamentos_db
    username: seu_usuario
    password: sua_senha

app:
  jwt:
    secret: "sua_chave_secreta_aqui"
    expiration-ms: 86400000
```

### 3. Suba o banco de dados

```bash
docker run --name pagamentos-db \
  -e POSTGRES_DB=pagamentos_db \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -p 5432:5432 -d postgres:16
```

> Nas próximas vezes, basta rodar `docker start pagamentos-db`

### 4. Rode a aplicação

```bash
./mvnw spring-boot:run
```

A API estará disponível em: `http://localhost:8080`

### 5. Rode os testes

```bash
./mvnw test
```

> Os testes usam banco H2 em memória — não precisam do Docker.

---

## 📡 Endpoints da API

### Autenticação

| Método | Rota | Descrição | Auth |
|---|---|---|---|
| `POST` | `/auth/register` | Registra um novo lojista | ❌ |
| `POST` | `/auth/login` | Realiza login e retorna token JWT | ❌ |

**Exemplo de registro:**
```json
POST /auth/register
{
  "username": "lojista1",
  "password": "uma-senha-bem-longa",
  "email": "lojista1@email.com"
}
```

O cadastro público sempre cria um usuário `MERCHANT`. `ADMIN` e `READ_ONLY` são atribuídos por processo administrativo (direto no banco).

**Exemplo de login:**
```json
POST /auth/login
{
  "username": "lojista1",
  "password": "uma-senha-bem-longa"
}
```

**Resposta:**
```json
{
  "token": "eyJhbGciOiJIUzM4NCJ9...",
  "type": "Bearer",
  "username": "lojista1",
  "role": "MERCHANT"
}
```

### Pagamentos

> Todos os endpoints abaixo exigem o header: `Authorization: Bearer {token}`

| Método | Rota | Descrição |
|---|---|---|
| `POST` | `/payments` | Cria um novo pagamento |
| `GET` | `/payments` | Lista pagamentos do lojista autenticado |
| `GET` | `/payments/{id}` | Consulta um pagamento pelo ID |
| `POST` | `/payments/{id}/cancel` | Cancela um pagamento pendente |
| `POST` | `/payments/{id}/refund` | Estorna um pagamento aprovado |

**Exemplo de criação de pagamento:**
```json
POST /payments
Authorization: Bearer {token}
Idempotency-Key: pedido-001  ← opcional, evita cobranças duplicadas

{
  "amount": 150.00,
  "paymentMethod": "PIX",
  "description": "Pedido #001",
  "callbackUrl": "https://minha-loja.com/webhook"
}
```

**Resposta:**
```json
{
  "id": "6728b079-66e8-4080-a1c0-6bb1d2967bd5",
  "merchantId": "lojista1",
  "amount": 150.00,
  "currency": "BRL",
  "paymentMethod": "PIX",
  "status": "APPROVED",
  "description": "Pedido #001",
  "createdAt": "2026-05-02T13:20:48",
  "processedAt": "2026-05-02T13:20:48"
}
```

### Status de pagamento

| Status | Descrição |
|---|---|
| `PENDING` | Aguardando processamento |
| `PROCESSING` | Em processamento |
| `APPROVED` | Aprovado |
| `FAILED` | Recusado |
| `CANCELLED` | Cancelado |
| `REFUNDED` | Estornado |

### Métodos de pagamento

| Valor | Descrição |
|---|---|
| `PIX` | Transferência via PIX (simulado) |
| `CREDIT_CARD` | Cartão de crédito (simulado) |
| `DEBIT_CARD` | Cartão de débito (simulado) |

---

## 🔒 Autenticação e Roles

A API usa **JWT (JSON Web Token)** para autenticação. Envie o token no header de todas as requisições protegidas:

```
Authorization: Bearer eyJhbGciOiJIUzM4NCJ9...
```

| Role | Permissões |
|---|---|
| `MERCHANT` | Cria, consulta, cancela e estorna apenas os próprios pagamentos |
| `ADMIN` | Consulta, cancela e estorna pagamentos de qualquer lojista (por ID) |
| `READ_ONLY` | Somente leitura dos próprios pagamentos |

Pagamento de outro lojista responde `404`.

A conta é conferida no banco a cada requisição: desativá-la (`active = false`) ou trocar a role vale na hora, mesmo para tokens já emitidos. Token inválido ou de conta sem acesso responde `403`.

---

## 🔁 Idempotência

Para evitar cobranças duplicadas, envie o header `Idempotency-Key` nas requisições de criação de pagamento. Requisições com a mesma chave retornam o resultado original sem reprocessar. A chave vale por lojista; repetir a chave com um corpo diferente responde `409`, e uma chave vazia responde `400`. Vale também para pedidos simultâneos: todos recebem o mesmo pagamento, que pode vir ainda como `PROCESSING` se o primeiro não terminou.

```
Idempotency-Key: pedido-unico-001
```

---

## 🔔 Webhooks

Quando um pagamento é processado, a API envia um `POST` para o `callbackUrl` informado com os dados do pagamento. A requisição é assinada com **HMAC-SHA256** nos headers:

```
X-Webhook-Timestamp: 1798156800
X-Webhook-Signature: sha256=4383cd6fe351d6c6...
```

O corpo é o mesmo de `GET /payments/{id}`. **Mudança incompatível:** os campos `idempotencyKey`, `callbackUrl` e `updatedAt`, enviados antes, não fazem mais parte dele; use o `id` para identificar o pagamento.

O envio acontece em segundo plano, então a resposta de `POST /payments` não espera o seu servidor, e o webhook pode chegar antes ou depois dela. São até 3 tentativas, de no máximo 5 segundos cada. As entregas ficam só em memória: ao desligar normalmente, a API termina as que estão em andamento, mas uma queda as perde. Na dúvida, consulte `GET /payments/{id}`.

Cada lojista tem seu próprio segredo. Para obtê-lo (ou trocá-lo), chame `POST /webhook-secret` autenticado: a resposta é `{"secret": "..."}` e o segredo anterior deixa de valer.

Para verificar: calcule o HMAC-SHA256 de `{timestamp}.{corpo recebido}` com o segredo (como texto UTF-8), compare com a assinatura em tempo constante e recuse timestamps com mais de 5 minutos.

O `callbackUrl` precisa ser HTTPS e resolver para um endereço público; caso contrário a criação responde `400`. Redirects não são seguidos.

### Atualizando um banco já existente

O `ddl-auto: update` cria as colunas e restrições novas, mas **não remove** a antiga restrição que tornava a chave de idempotência única entre todos os lojistas. Remova-a manualmente:

```sql
-- descubra o nome: é a restrição UNIQUE só sobre idempotency_key
SELECT conname, pg_get_constraintdef(oid) FROM pg_constraint
WHERE conrelid = 'payments'::regclass AND contype = 'u';

ALTER TABLE payments DROP CONSTRAINT <nome>;
```

Revise também as contas com role diferente de `MERCHANT` e troque `app.jwt.secret`, o que invalida os tokens já emitidos:

```sql
SELECT username, role, created_at FROM users WHERE role <> 'MERCHANT';
```

---

## ❗ Erros e Limites

Todo erro da API tem o mesmo formato. Em erros de validação, `fieldErrors` lista cada campo inválido.

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Email já está em uso",
  "timestamp": "2026-12-25T13:20:48",
  "fieldErrors": null
}
```

Um erro interno responde `500` com mensagem fixa; o detalhe fica só no log. No login, usuário inexistente e senha errada recebem o mesmo `401`.

| Campo | Limite |
|---|---|
| `amount` | mínimo 0,01; até 17 dígitos inteiros e 2 casas decimais (não arredonda; zeros à direita são aceitos) |
| `description` | 500 caracteres |
| `callbackUrl` | 255 caracteres |
| `Idempotency-Key` | 255 caracteres |
| `username` | 100 caracteres |
| `email` | 200 caracteres |
| `password` | no cadastro, de 15 caracteres a 72 bytes |

---

## ⚡ Rate Limiting

A API limita **60 requisições por minuto** por IP. Login e cadastro (`/auth/**`) têm, somados, um limite menor: **10 por minuto** por IP. Ao exceder um dos limites, a API retorna:

```json
HTTP 429 Too Many Requests
{
  "status": 429,
  "error": "Too Many Requests",
  "message": "Limite de requisições excedido. Tente novamente em 1 minuto."
}
```

### Atrás de um proxy ou balanceador

Com `server.forward-headers-strategy: none`, como no arquivo de exemplo, o cabeçalho `X-Forwarded-For` é ignorado, porque qualquer cliente pode escrevê-lo. **Mantenha essa linha no seu `application.yaml`**, e acrescente-a se o arquivo for antigo: sem ela, o Spring Boot aceita o cabeçalho ao detectar plataformas como Kubernetes ou Azure App Service.

Atrás de um proxy, configure o endereço dele **antes do deploy**; sem isso, todos os clientes dividem um só limite, e um deles consegue bloquear o login dos outros:

```yaml
server:
  forward-headers-strategy: native
  tomcat:
    remoteip:
      internal-proxies: "10\\.0\\.0\\.4"   # regex com o IP do proxy
```

---

## 🗂️ Variáveis de Ambiente

| Variável | Descrição | Exemplo |
|---|---|---|
| `spring.datasource.url` | URL do banco de dados | `jdbc:postgresql://localhost:5432/pagamentos_db` |
| `spring.datasource.username` | Usuário do banco | `postgres` |
| `spring.datasource.password` | Senha do banco | `postgres` |
| `app.jwt.secret` | Chave secreta para assinar tokens JWT | `MinhaChaveSecreta123` |
| `server.forward-headers-strategy` | De onde vem o IP do cliente: `none` ou, atrás de um proxy, `native` | `none` |
| `server.tomcat.remoteip.internal-proxies` | Regex com os IPs dos proxies confiáveis | `10\.0\.0\.4` |
| `app.jwt.expiration-ms` | Tempo de expiração do token em ms | `86400000` (24h) |

> ⚠️ Nunca suba o `application.yaml` com credenciais reais para o repositório. Use o `application-examples.yaml` como referência.

---

## 🧪 Testes

Os testes automatizados, por classe:

| Classe | Tipo | Cobre |
|---|---|---|
| `SecurityFlowTest` | Aplicação inteira | Autorização, idempotência, estorno simultâneo, conta desativada |
| `ErrorResponseTest` | Aplicação inteira | Respostas de erro e limites dos campos |
| `ClientIpTest` | Servidor real | IP do cliente atrás de um proxy |
| `AuthControllerTest` | Controller | Login e cadastro |
| `RateLimitFilterTest` | Unitário | Limite de requisições |
| `CallbackUrlPolicyTest` | Unitário | Destinos permitidos para webhook |
| `WebhookDeliveryTest`, `WebhookServiceTest` | Servidor local | Entrega, corpo e assinatura do webhook |
| `PaymentServiceImplTest` | Unitário | Regras de pagamento |
| `JwtUtilTest` | Unitário | Tokens JWT |

```bash
# Rodar todos os testes
./mvnw test

# Rodar uma classe específica
./mvnw test -Dtest="JwtUtilTest"
```

---

## 📁 Estrutura do Projeto

```
src/main/java/com/pagamentos/api/
├── config/          → Configuração do Spring Security
├── controller/      → Endpoints REST
├── dto/
│   ├── request/     → Objetos de entrada da API
│   └── response/    → Objetos de saída da API
├── entity/          → Entidades JPA (tabelas do banco)
├── exception/       → Tratamento global de erros
├── filter/          → Filtros JWT e Rate Limiting
├── repository/      → Acesso ao banco de dados
├── security/        → (Fase 2 — Entra ID)
├── service/         → Regras de negócio
└── util/            → Utilitários (JwtUtil)
```

---

## 📄 Licença

Este projeto está sob a licença MIT. Veja o arquivo [LICENSE](LICENSE) para mais detalhes.

---

Desenvolvido por [Allan Giaretta](https://github.com/AllanGiaretta26).