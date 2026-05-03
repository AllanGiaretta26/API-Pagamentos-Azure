# 💳 API Gateway de Pagamentos

![Java](https://img.shields.io/badge/Java-21-orange)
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
| Java | 21 | Linguagem principal |
| Spring Boot | 4.0.6 | Framework principal |
| Spring Security | — | Autenticação e autorização |
| Spring Data JPA | — | Acesso ao banco de dados |
| PostgreSQL | 16 | Banco de dados |
| JJWT | 0.12.5 | Geração e validação de tokens JWT |
| Bucket4j | 8.10.1 | Rate limiting |
| Lombok | — | Redução de boilerplate |
| Docker | — | Banco local em container |
| JUnit 5 + Mockito | — | Testes unitários e de controller |
| H2 | — | Banco em memória para testes |

---

## ⚙️ Como Instalar e Rodar

### Pré-requisitos

- Java 21+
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
cp src/main/resources/application-example.yaml src/main/resources/application.yaml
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
  "password": "senha123",
  "email": "lojista1@email.com",
  "role": "MERCHANT"
}
```

**Exemplo de login:**
```json
POST /auth/login
{
  "username": "lojista1",
  "password": "senha123"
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
| `MERCHANT` | Cria e consulta seus próprios pagamentos |
| `ADMIN` | Acesso total |
| `READ_ONLY` | Somente leitura |

---

## 🔁 Idempotência

Para evitar cobranças duplicadas, envie o header `Idempotency-Key` nas requisições de criação de pagamento. Requisições com a mesma chave retornam o resultado original sem reprocessar.

```
Idempotency-Key: pedido-unico-001
```

---

## 🔔 Webhooks

Quando um pagamento é processado, a API envia um `POST` para o `callbackUrl` informado com os dados do pagamento. A requisição é assinada com **HMAC-SHA256** no header:

```
X-Webhook-Signature: sha256=4383cd6fe351d6c6...
```

---

## ⚡ Rate Limiting

A API limita **60 requisições por minuto** por IP. Ao exceder o limite, a API retorna:

```json
HTTP 429 Too Many Requests
{
  "status": 429,
  "error": "Too Many Requests",
  "message": "Limite de requisições excedido. Tente novamente em 1 minuto."
}
```

---

## 🗂️ Variáveis de Ambiente

| Variável | Descrição | Exemplo |
|---|---|---|
| `spring.datasource.url` | URL do banco de dados | `jdbc:postgresql://localhost:5432/pagamentos_db` |
| `spring.datasource.username` | Usuário do banco | `postgres` |
| `spring.datasource.password` | Senha do banco | `postgres` |
| `app.jwt.secret` | Chave secreta para assinar tokens JWT | `MinhaChaveSecreta123` |
| `app.jwt.expiration-ms` | Tempo de expiração do token em ms | `86400000` (24h) |

> ⚠️ Nunca suba o `application.yaml` com credenciais reais para o repositório. Use o `application-example.yaml` como referência.

---

## 🧪 Testes

O projeto conta com **19 testes automatizados**:

| Classe | Tipo | Testes |
|---|---|---|
| `JwtUtilTest` | Unitário | 7 |
| `PaymentServiceImplTest` | Unitário | 7 |
| `AuthControllerTest` | Controller | 4 |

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