---
status: accepted
date: 2026-12-25
area: security
decision-makers: Allan Giaretta
---

# Acesso a pagamentos por dono e segredo de webhook por lojista

## Context and Problem Statement
Os pagamentos precisam ficar restritos ao lojista dono, e cada lojista precisa verificar os próprios webhooks sem um segredo compartilhado no código. São duas escolhas (autorização e segredo), aprovadas juntas porque entram na mesma entrega.

## Decision Drivers
- Um lojista não age sobre pagamento de outro — eliminatório
- O segredo de um lojista não serve para outro — eliminatório
- Trocar o segredo de um lojista sem afetar os demais
- Manter o papel `ADMIN` já descrito no README
- Pouca infraestrutura nova

## Considered Options
Autorização:
- A1: dono, e `ADMIN` com acesso por ID
- A2: somente o dono, sem exceção para `ADMIN`

Segredo de webhook:
- B1: segredo aleatório por lojista no banco, entregue por `POST /webhook-secret`
- B2: segredo derivado de uma chave mestra, do ID do lojista e de uma versão guardada no banco
- B3: segredos no Azure Key Vault

## Decision Outcome
Chosen option: "A1 + B1". A1 mantém o papel documentado. B1 isola e troca o segredo de cada lojista sem chave mestra para guardar.

Regras:
- Pagamento alheio responde `404`, para não revelar que existe.
- Todo `POST` em `/payments/**` (criar, cancelar, estornar) e em `/webhook-secret` exige `MERCHANT` ou `ADMIN`.
- Cadastro público sempre cria `MERCHANT`, porque a role não pode ser escolhida por quem se cadastra.
- Cada `POST /webhook-secret` gera um segredo novo e invalida o anterior; não há leitura do atual.
- Para verificar webhooks o lojista precisa chamar o endpoint ao menos uma vez.
- Quem já verificava precisa trocar o segredo e o formato: a assinatura cobre `{timestamp}.{corpo}`.

### Consequences
- Good, porque o acesso cruzado entre lojistas fica fechado e cada segredo é independente.
- Bad, porque o segredo fica legível no banco (o HMAC exige o valor original): um vazamento do banco o expõe.
- Bad, porque é uma mudança incompatível para quem consome os webhooks.
- Bad, porque uma conta `ADMIN` indevida já existente no banco alcança todos os pagamentos até ser rebaixada.

### Confirmation
`SecurityFlowTest`, `WebhookServiceTest` e `CallbackUrlPolicyTest` rodam em `./mvnw test`.

### Revisit when
A aplicação for para a Azure (mover ou cifrar os segredos com o Key Vault) ou `ADMIN` passar a exigir trilha de auditoria.

## Pros and Cons of the Options
| Driver | B1 | B2 | B3 |
|---|---|---|---|
| Isolamento entre lojistas | + | + | + |
| Troca individual | + | + | + |
| Pouca infraestrutura | + | − | − − |
| Proteção em repouso | − | + | ++ |

- A2 não escolhida: retira um acesso que o projeto já documenta.
- B2 não escolhida: exige gerir a chave mestra, e o vazamento dela expõe todos os segredos.
- B3 não escolhida: depende do deploy na Azure, que ainda não existe.

## More Information
A1 + B1 entrou na `main` pelo PR #1, em 2026-12-25. A aprovação foi registrada no mesmo dia, depois do merge.

Independent review: design-reviewer — approve with changes (ajustes aplicados)
