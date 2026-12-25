# Decisões

Como adicionar um registro: uma decisão por arquivo, `NNNN-titulo-em-kebab.md`, próximo número livre. Registre quando um leitor futuro perguntaria "por que é assim?". Decisões caras de reverter começam como `proposed` e esperam aprovação; um registro aceito não é editado, é substituído por outro.

| # | Decisão | Status | Área |
|---|---|---|---|
| [0001](0001-autorizacao-e-segredo-de-webhook.md) | Acesso a pagamentos por dono e segredo de webhook por lojista | accepted | security |
| [0002](0002-revogacao-de-acesso-por-consulta-ao-banco.md) | Conferir a conta no banco a cada requisição autenticada | accepted | security |
| [0003](0003-corpo-do-webhook-igual-ao-da-api.md) | Webhook envia o mesmo corpo de `GET /payments/{id}` | accepted | security |
| [0004](0004-pagamento-pertence-ao-id-da-conta.md) | Pagamento pertence ao ID da conta, não ao username | accepted | security |
