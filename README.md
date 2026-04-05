# 💳 API de Pagamentos Segura com Azure API Management

> Guia prático e didático para iniciantes no Azure aprenderem a proteger e gerenciar uma API de pagamentos com o **Azure API Management (APIM)**.

---

## 🤔 O que é o Azure API Management?

Antes de começar, vamos entender o que é o APIM e **por que ele existe**.

Imagine que você tem uma API de pagamentos que processa cartões de crédito, transferências e tokens sensíveis. Sem proteção, qualquer pessoa na internet poderia enviar milhares de requisições por segundo (ataque DDoS), tentar acessar sem autenticação ou roubar dados trafegados.

O **Azure API Management** funciona como um **porteiro inteligente** entre quem consome sua API e o seu servidor:

```
👤 Usuário / App
      │
      ▼
┌─────────────────────────────────┐
│   🛡️ Azure API Management       │
│                                  │
│  ✔ Verifica identidade (OAuth)   │
│  ✔ Limita requisições excessivas │
│  ✔ Bloqueia IPs suspeitos        │
│  ✔ Registra tudo em logs         │
└────────────┬────────────────────┘
             │
             ▼
   ⚙️ Sua API de Pagamentos
   (protegida e nunca exposta diretamente)
```

> 💡 **Resumindo:** O APIM é a camada de segurança e controle que fica na frente da sua API, protegendo-a sem que você precise reescrever código.

---

## 📋 O que você vai aprender neste projeto

- ✅ Criar uma instância do Azure API Management no Portal Azure
- ✅ Configurar autenticação forte com OAuth 2.0 + JWT
- ✅ Aplicar políticas de segurança (rate limiting, filtro de IP)
- ✅ Integrar com Azure Key Vault para guardar segredos com segurança
- ✅ Monitorar sua API com logs e alertas em tempo real

---

## ✅ Pré-requisitos

Antes de começar, você precisa ter:

| Requisito | Para que serve |
|-----------|----------------|
| [Conta gratuita no Azure](https://azure.microsoft.com/free/) | Acessar todos os serviços |
| Acesso ao [Portal Azure](https://portal.azure.com) | Interface visual para criar recursos |
| Noções básicas de Azure | Saber o que são Resource Groups e Regiões |

> 🆓 **Dica para iniciantes:** A conta gratuita do Azure oferece créditos iniciais suficientes para seguir este guia inteiro!

### Serviços Azure que serão usados

```
📦 Recursos do Projeto
├── 🔧 Azure API Management    → O núcleo do projeto
├── 🔑 Azure Key Vault         → Guarda senhas e segredos com segurança
├── 👤 Microsoft Entra ID      → Gerencia identidade e autenticação (antigo Azure AD)
└── 🌐 Virtual Network         → Isola sua API da internet pública (opcional, recomendado)
```

---

## 🚀 Passo a Passo: Criando o Azure API Management

### Passo 1 — Acesse o Portal Azure e crie o recurso

1. Faça login em [portal.azure.com](https://portal.azure.com)
2. No menu superior, clique em **"Criar um recurso"**
3. Na categoria **Integração**, selecione **"API Management"**

![Tela de criação de recurso no Azure Portal](https://learn.microsoft.com/en-us/azure/api-management/media/get-started-create-service-instance/create-resource-page.png)
*📷 Tela de criação de recurso — clique em "API Management" dentro da categoria Integração*

---

### Passo 2 — Preencha as configurações básicas

Na aba **"Básico"**, preencha os campos conforme a tabela:

| Campo | Valor de Exemplo | O que significa |
|-------|-----------------|-----------------|
| Assinatura | Sua assinatura ativa | A conta que será cobrada pelos recursos |
| Grupo de recursos | `rg-pagamentos-seguros` | Uma "pasta" que agrupa recursos relacionados |
| Região | `Brazil South` | Escolha a região mais próxima dos seus usuários |
| Nome do serviço | `pagamentos-seguros-apim` | Nome único global (vai aparecer na URL pública) |
| Organização | `Empresa Pagamentos Seguros Ltda` | Nome exibido no portal do desenvolvedor |
| Email administrador | `admin@sua-empresa.com` | Recebe alertas e notificações do serviço |
| **Tier (Camada)** | `Developer` para testes | Veja a tabela de tiers abaixo ↓ |

> ⚠️ **Sobre o Tier:** Para aprender e testar, use o **Developer**. Para uma API real de pagamentos em produção, use **Basic** ou **Standard**.

| Tier | Ideal para | Observação |
|------|-----------|------------|
| Developer | Aprendizado e testes | Não tem SLA — não use em produção |
| Basic | Projetos pequenos em produção | Tem SLA de 99,9% |
| Standard | Empresas com mais tráfego | Recursos avançados de cache |
| Premium | Grandes corporações | Multi-região e Virtual Network |

Clique em **"Revisar + criar"** → **"Criar"**

> ⏳ **Atenção:** A criação do APIM pode levar entre **20 a 45 minutos**. É normal! Aproveite para ler os próximos passos enquanto aguarda.

---

### Passo 3 — Acesse sua instância criada

Após a implantação ser concluída:

1. Clique em **"Ir para o recurso"** ou busque por `pagamentos-seguros-apim` na barra de pesquisa do Portal
2. Você verá o painel principal (dashboard) do seu APIM

![Dashboard principal do Azure API Management](https://learn.microsoft.com/en-us/azure/api-management/media/api-management-howto-use-azure-monitor/apim-monitor-metrics-1.png)
*📷 Dashboard do APIM — aqui você gerencia APIs, monitora tráfego e configura toda a segurança*

O painel exibe em tempo real:
- 📊 Quantidade total de requisições recebidas
- ❌ Erros e falhas nas chamadas
- ⚡ Latência média das respostas

---

### Passo 4 — Registrando sua API de Pagamentos

Agora vamos cadastrar sua API dentro do APIM para que ele passe a gerenciá-la:

1. No menu lateral esquerdo, clique em **"APIs"**
2. Clique em **"+ Adicionar API"**
3. Escolha uma das opções de importação:

| Opção | Use quando... |
|-------|--------------|
| **OpenAPI / Swagger** | Sua API já tem um arquivo de documentação `.json` ou `.yaml` |
| **HTTP** | Quer configurar as rotas manualmente |
| **Azure Function App** | Seu backend usa Azure Functions |

> 💡 **O que é OpenAPI/Swagger?** É um arquivo padrão da indústria que descreve todas as rotas, parâmetros e respostas da sua API. A maioria dos frameworks (Spring, .NET, FastAPI, etc.) consegue gerar esse arquivo automaticamente.

---

### Passo 5 — Criando um Produto (controle de acesso)

**Produtos** no APIM são agrupadores de APIs que controlam o acesso. Pense neles como "planos de assinatura" — você decide quem pode usar e com quais limites.

1. Vá em **"Produtos"** → **"+ Adicionar"**
2. Configure:
   - **Nome:** `Pagamentos Premium`
   - ☑️ **Requer assinatura** — usuários precisam de uma chave de acesso (subscription key)
   - ☑️ **Requer aprovação** — você aprova manualmente cada novo acesso

![Configuração de Produtos no Azure API Management](https://www.thinktecture.com/storage/2022/02/azure-api-management-apim-products-768x483.png)
*📷 Tela de produtos — aqui você define quem pode acessar sua API e quais restrições se aplicam*

---

### Passo 6 — Aplicando Políticas de Segurança

**Políticas** são regras executadas automaticamente em cada requisição que passa pelo APIM. São o coração da segurança do serviço.

![Diagrama de escopos de políticas no Azure API Management](https://learn.microsoft.com/en-us/azure/api-management/media/api-management-howto-policies/policy-scopes.png)
*📷 As políticas podem ser aplicadas em 4 níveis: Global (todas as APIs), Produto, API específica ou Operação individual*

As políticas mais importantes para uma API de pagamentos:

```xml
<!-- Exemplo de política com Rate Limiting e validação JWT -->
<policies>
  <inbound>

    <!-- 🚦 Limitar a 100 chamadas por minuto por IP -->
    <rate-limit-by-key calls="100" renewal-period="60"
      counter-key="@(context.Request.IpAddress)" />

    <!-- 🌍 Bloquear IPs suspeitos específicos -->
    <ip-filter action="forbid">
      <address>203.0.113.0</address>
    </ip-filter>

    <!-- 🔐 Validar token JWT (OAuth 2.0) em toda requisição -->
    <validate-jwt header-name="Authorization" failed-validation-httpcode="401">
      <openid-config url="https://login.microsoftonline.com/{seu-tenant-id}/.well-known/openid-configuration" />
      <required-claims>
        <claim name="aud">
          <value>seu-client-id-aqui</value>
        </claim>
      </required-claims>
    </validate-jwt>

  </inbound>
</policies>
```

| Política | O que faz na prática |
|----------|---------------------|
| `rate-limit-by-key` | Bloqueia automaticamente quem faz requisições em excesso |
| `ip-filter` | Permite ou bloqueia origens específicas |
| `validate-jwt` | Rejeita qualquer chamada sem token válido |
| `check-header` | Garante que cabeçalhos obrigatórios estejam presentes |

---

### Passo 7 — Configurando Autenticação OAuth 2.0

OAuth 2.0 é o padrão de autenticação mais seguro e amplamente adotado para APIs financeiras. Em vez de usar senhas fixas, ele usa **tokens temporários** que expiram automaticamente.

![Fluxo OAuth 2.0 com Azure API Management e Entra ID](https://learn.microsoft.com/en-us/azure/api-management/media/authentication-authorization-overview/oauth-token-backend.png)
*📷 Fluxo completo: o usuário se autentica no Entra ID, recebe um token temporário e usa esse token para chamar a API através do APIM*

**Como funciona o fluxo, passo a passo:**

```
1. 👤 Usuário faz login
         │
         ▼
2. 🏢 Microsoft Entra ID verifica a identidade
         │
         ▼
3. 🎫 Usuário recebe um TOKEN JWT (válido por tempo limitado)
         │
         ▼
4. 📨 Usuário envia requisição com o token no cabeçalho:
       Authorization: Bearer eyJhbGciOiJSUzI1NiJ9...
         │
         ▼
5. 🛡️ APIM valida o token automaticamente
         │
    ┌────┴────┐
    ✅ Válido  ❌ Inválido
    │          │
    ▼          ▼
Requisição  Retorna erro
chega ao    401 Unauthorized
backend
```

**Para configurar:**
1. Crie um **App Registration** no [Microsoft Entra ID](https://entra.microsoft.com)
2. No APIM → **"OAuth 2.0 + OpenID Connect"** → **"+ Adicionar"**
3. Configure os flows: `Authorization Code` e `Client Credentials`
4. Aplique a política `validate-jwt` nas operações sensíveis

---

## 🔒 Boas Práticas de Segurança

### Nunca faça isso ❌
```
❌ Armazenar senhas e chaves diretamente no código
❌ Deixar a API sem rate limiting ativo
❌ Usar o Tier Developer em produção real com dados reais
❌ Ignorar os logs e não configurar alertas
❌ Expor o backend diretamente sem o APIM como intermediário
```

### Sempre faça isso ✅
```
✅ Usar Azure Key Vault para guardar todos os segredos
✅ Ativar Virtual Network para isolar o APIM da internet pública
✅ Configurar alertas automáticos no Azure Monitor
✅ Usar versões de API para não quebrar integrações existentes
✅ Separar ambientes: Dev / Staging / Produção
```

### Resumo de boas práticas por área

| Área | Recomendação | Por que é importante |
|------|-------------|----------------------|
| 🌐 Rede | Virtual Network + Private Endpoint | Evita que a API fique exposta publicamente |
| 🔐 Autenticação | OAuth 2.0 + JWT com validate-jwt | Elimina o uso de chaves fixas e estáticas |
| 🔑 Segredos | Azure Key Vault + Named Values no APIM | Permite rotação automática de credenciais |
| 🚦 Proteção | Rate limiting + IP filtering + WAF | Previne abusos, DDoS e ataques de força bruta |
| 📊 Monitoramento | Azure Monitor + Application Insights | Detecta anomalias e fraudes rapidamente |
| 📌 Versionamento | Revisões e versões de API | Permite atualizações sem impacto nos clientes |
| 🏗️ Ambientes | Instâncias separadas por ambiente | Isola riscos entre Dev, Staging e Produção |
| 💾 Backup | Exportar configurações periodicamente | Garante recuperação rápida em caso de falha |

---

## 📊 Monitorando sua API

Após configurar tudo, acompanhe a saúde da sua API:

1. No painel do APIM, vá em **"Monitoramento"** → **"Métricas"**
2. Acompanhe em tempo real:

| Métrica | O que indica |
|---------|-------------|
| **Requests** | Total de chamadas recebidas |
| **Failed Requests** | Erros e falhas — investigue se subir |
| **Gateway Capacity** | Uso de capacidade do serviço |
| **Latency** | Tempo médio de resposta para os clientes |

> 💡 **Dica essencial:** Configure **alertas automáticos por e-mail** para ser notificado quando a taxa de erros ultrapassar 5%. Para APIs de pagamento, cada erro pode significar uma transação perdida!

---

## 🗺️ Dados fictícios usados neste guia

> ⚠️ **Atenção:** Os dados abaixo são **apenas para fins didáticos**. Nunca os utilize em produção!

| Campo | Valor de Exemplo |
|-------|-----------------|
| Nome da instância APIM | `pagamentos-seguros-apim` |
| Grupo de recursos | `rg-pagamentos-seguros` |
| Organização | `Empresa Pagamentos Seguros Ltda` |
| Email admin | `admin@empresa-ficticia.com` |
| Chave de assinatura | `abc123-fake-key-456def7890` |
| Client ID OAuth | `client-id-fake-789ghi-jkl012` |
| Segredo no Key Vault | `my-fake-secret-value-2026` |

---

## 🗺️ Próximos Passos

Agora que você configurou o básico, continue evoluindo o projeto:

- [ ] 📥 Importar uma API de exemplo (mock estilo Stripe) para testar as políticas
- [ ] 🤖 Configurar CI/CD com Azure DevOps ou GitHub Actions para automatizar deploys
- [ ] 🖥️ Personalizar o **Developer Portal** para os consumidores da sua API
- [ ] 🛡️ Integrar com **Azure Front Door + WAF** para uma camada extra de proteção
- [ ] 📈 Criar dashboards personalizados no **Azure Monitor**

---

## 📚 Recursos para aprender mais

- 📖 [Documentação oficial do Azure API Management](https://learn.microsoft.com/pt-br/azure/api-management/)
- 📋 [Biblioteca completa de políticas de segurança](https://learn.microsoft.com/pt-br/azure/api-management/policies/)
- 🎓 [Tutorial: Proteger APIs com OAuth 2.0 e Entra ID](https://learn.microsoft.com/pt-br/azure/api-management/api-management-howto-protect-backend-with-aad)
- 💰 [Calculadora de preços do Azure](https://azure.microsoft.com/pt-br/pricing/calculator/)

---

## 👤 Autor

Desenvolvido por **Allan Giaretta**

---

*⭐ Se este projeto foi útil para você, deixe uma estrela no repositório!*
