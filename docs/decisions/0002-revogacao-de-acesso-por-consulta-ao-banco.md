---
status: accepted
date: 2026-12-25
area: security
decision-makers: Allan Giaretta
---

# Conferir a conta no banco a cada requisição autenticada

## Context and Problem Statement
O token JWT vale por 24 h e carrega a role. Como fazer a desativação de uma conta, ou a troca de role, valer antes de o token expirar?

## Decision Drivers
- Conta desativada perde o acesso — eliminatório
- Tempo até o bloqueio valer
- Não exigir mudança de quem integra com a API
- Custo por requisição

## Considered Options
- A: consultar o usuário no banco a cada requisição com token
- B: token curto (15 min), sem consulta
- C: lista de tokens revogados

## Decision Outcome
Chosen option: "A", porque o bloqueio é imediato e nenhum cliente precisa mudar. O custo é uma consulta por índice único em cada requisição autenticada.

Regras:
- Usuário inexistente ou inativo, ou `userId` do token diferente do banco: a requisição segue sem autenticação e, nas rotas protegidas, recebe `403`, como um token inválido.
- A role usada é a do banco; a do token é ignorada.

### Consequences
- Good, porque desativar ou rebaixar uma conta vale na requisição seguinte.
- Bad, porque toda requisição autenticada passa a depender do banco.

### Confirmation
Testes em `SecurityFlowTest`: conta desativada, rebaixada, e apagada e recriada com o mesmo nome.

### Revisit when
A consulta pesar na latência, ou a autenticação migrar para o Entra ID (Fase 2).

## Pros and Cons of the Options
| Driver | A | B | C |
|---|---|---|---|
| Tempo até o bloqueio | ++ | − | ++ |
| Sem mudança para o cliente | + | − | + |
| Custo por requisição | − | + | − |

- B: não há refresh token, então o lojista refaria o login a cada 15 min.
- C: também consulta a cada requisição e ainda exige guardar e limpar a lista.

## More Information
Independent review: not reviewed — registro escrito depois da revisão do plano
