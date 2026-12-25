---
status: accepted
date: 2026-12-25
area: security
decision-makers: Allan Giaretta
---

# Webhook envia o mesmo corpo de `GET /payments/{id}`

## Context and Problem Statement
O webhook serializa a entidade do banco inteira, então todo campo interno, atual ou futuro, vai para o servidor do lojista. Qual deve ser o corpo?

## Decision Drivers
- Campo interno novo não vaza sozinho — eliminatório
- Um só formato de pagamento para quem integra
- Quebrar o mínimo para quem já consome

## Considered Options
- A: o mesmo `PaymentResponse` da API
- B: DTO próprio do webhook, que mantém `updatedAt`

## Decision Outcome
Chosen option: "A", porque o lojista lê o mesmo formato na API e no webhook. O custo é que uma mudança na resposta da API também muda o webhook.

Saem do corpo: `idempotencyKey`, `callbackUrl` e `updatedAt`. A assinatura e os cabeçalhos da decisão 0001 não mudam.

### Consequences
- Good, porque só campos públicos saem da API.
- Bad, porque é incompatível para quem lê os três campos removidos.

### Confirmation
`WebhookDeliveryTest` confere a lista exata de campos recebidos.

### Revisit when
O webhook precisar de dados que a API não devolve, como o tipo do evento.

## Pros and Cons of the Options
| Driver | A | B |
|---|---|---|
| Formato único | + | − |
| Quebra menos | − | 0 |

## More Information
Independent review: not reviewed — registro escrito depois da revisão do plano
