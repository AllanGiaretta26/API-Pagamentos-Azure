---
status: accepted
date: 2026-12-25
area: security
decision-makers: Allan Giaretta
---

# Pagamento pertence ao ID da conta, não ao username

## Context and Problem Statement
`payments.merchant_id` guarda o username, que pode ser cadastrado de novo depois que a conta é apagada no banco. A conta nova passa a ver e estornar os pagamentos da antiga. O que deve identificar o dono?

## Decision Drivers
- Conta recriada não alcança pagamentos da antiga — eliminatório
- A resposta da API e o corpo do webhook não mudam (decisão 0003) — eliminatório
- Valer também para contas criadas ou renomeadas direto no banco
- Poder apagar uma conta sem apagar os pagamentos dela
- Pouco trabalho manual ao atualizar (os dados atuais são descartáveis: não há o que migrar)

## Considered Options
- A: coluna `owner_id` com o UUID da conta; `merchant_id` continua como nome exibido
- B: recusar o cadastro de um username que já tenha pagamentos
- C: chave estrangeira de `merchant_id` para `users.username`, que impede apagar conta com pagamentos

## Decision Outcome
Chosen option: "A", porque corrige a causa: o dono passa a ser um valor que nunca é reutilizado. O custo é recriar o banco ao atualizar, aceitável porque os dados atuais são descartáveis e ainda não houve deploy.

Regras:
- Busca, listagem, cancelamento, estorno e chave de idempotência usam `owner_id`. `ADMIN` continua com acesso por ID (decisão 0001).
- A API continua devolvendo o username em `merchantId`.
- `owner_id` é obrigatório: todo pagamento tem dono.
- Não há migração: o banco é recriado ao atualizar.

### Consequences
- Good, porque apagar, recriar ou renomear uma conta não transfere pagamentos.
- Bad, porque a versão nova não funciona com um banco da versão anterior que tenha pagamentos.

### Confirmation
`SecurityFlowTest`: conta recriada com o mesmo nome recebe 404 e lista vazia, e pode repetir uma chave de idempotência da conta antiga; conta renomeada mantém os seus pagamentos.

### Revisit when
A autenticação migrar para o Entra ID (Fase 2) e o identificador da conta mudar.

## Pros and Cons of the Options
| Driver | A | C |
|---|---|---|
| Vale para contas mexidas no banco | + | + |
| Permite apagar contas com histórico | + | − |
| Pouco trabalho manual | 0 | 0 |

- B eliminada: só protege o cadastro público; uma conta recriada direto no banco ainda herda os pagamentos.
- C não escolhida: é a mais simples, mas impede apagar contas com histórico, e o dono continua sendo um nome que pode mudar.

## More Information
Independent review: design-reviewer — approve with changes, 2026-12-25 (ajustes aplicados depois; a migração saiu do registro na aprovação, a pedido do usuário)
