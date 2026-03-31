# API de Pagamentos Segura com Azure API Management

## Introdução

Este repositório demonstra como implementar uma **API de pagamentos segura** utilizando o **Azure API Management (APIM)**. O Azure API Management é uma plataforma completa para gerenciar, proteger, publicar e monitorar APIs em ambientes híbridos e multi-cloud.

Foco principal deste projeto:
- Proteção de transações sensíveis (cartões, tokens de pagamento, etc.)
- Autenticação forte (OAuth 2.0 / JWT)
- Rate limiting, IP filtering e validação de requisições
- Integração com Azure Key Vault, Entra ID (antigo Azure AD) e Virtual Network
- Boas práticas de segurança e governança para APIs financeiras

## Pré-requisitos

- Conta ativa no Microsoft Azure [](https://azure.microsoft.com/free/)
- Acesso ao **Portal Azure**[](https://portal.azure.com)
- Conhecimentos básicos de Azure (Resource Groups, Regiões, etc.)
- Recursos recomendados para ambiente seguro:
  - Azure Key Vault (armazenamento de segredos)
  - Microsoft Entra ID (autenticação)
  - Virtual Network + Private Endpoint (opcional, mas recomendado para produção)

**Dados fictícios usados neste guia (nunca use em produção!):**

- Nome da instância APIM: `pagamentos-seguros-apim`
- Organização: `Empresa Pagamentos Seguros Ltda`
- Email admin: `admin@empresa-ficticia.com`
- Chave de assinatura exemplo: `abc123-fake-key-456def7890`
- Client ID OAuth fictício: `client-id-fake-789ghi-jkl012`
- Segredo no Key Vault: `my-fake-secret-value-2026`

## Criando o Azure API Management no Portal Azure

Siga o passo a passo abaixo para criar a instância.

### 1. Acesse o Portal e inicie a criação

Faça login em https://portal.azure.com  
Clique em **Criar um recurso** → Categoria **Integração** → **API Management**

![Tela de criação de recurso no Azure Portal - selecionando API Management](https://learn.microsoft.com/en-us/azure/api-management/media/get-started-create-service-instance/create-resource-page.png)

### 2. Configurações Básicas

Preencha os campos na aba **Básico**:

- **Assinatura**: sua assinatura ativa
- **Grupo de recursos**: crie novo → `rg-pagamentos-seguros`
- **Região**: escolha próxima (ex: Brazil South)
- **Nome do serviço**: `pagamentos-seguros-apim`
- **Organização**: `Empresa Pagamentos Seguros Ltda`
- **Email administrador**: `admin@empresa-ficticia.com`
- **Tier**: Developer (para testes) ou Basic/Standard/Consumption para produção

Clique em **Revisar + criar** → **Criar**  
(A implantação pode levar 20–45 minutos dependendo do tier)

### 3. Acesse a instância criada

Após a implantação, vá em **Serviços de API Management** ou busque pelo nome `pagamentos-seguros-apim`.

![Dashboard Overview do Azure API Management](https://learn.microsoft.com/en-us/azure/api-management/media/api-management-howto-use-azure-monitor/apim-monitor-metrics-1.png)

### 4. Configurando APIs, Produtos e Políticas de Segurança

- **APIs** → **+ Adicionar API** (importe OpenAPI/Swagger ou crie manualmente)
- **Produtos** → Crie um produto (ex: `Pagamentos Premium`) e associe a API  
  Marque **Requer assinatura** e **Requer aprovação** para maior controle.

![Exemplo de tela de configuração de produto no APIM](https://www.thinktecture.com/storage/2022/02/azure-api-management-apim-products-768x483.png)

- **Políticas** → Aplique no escopo global, produto, API ou operação:
  - Rate-limit-by-key
  - ip-filter
  - validate-jwt (para OAuth)
  - check-header (exigir X-Request-ID, etc.)

![Diagrama de escopos de políticas no Azure API Management](https://learn.microsoft.com/en-us/azure/api-management/media/api-management-howto-policies/policy-scopes.png)

### 5. Configurando Autenticação OAuth 2.0 (recomendado para pagamentos)

1. Crie um App Registration no **Microsoft Entra ID**
2. No APIM → **OAuth 2.0** → **+ Adicionar**
3. Configure Authorization code + Client Credentials flow
4. Aplique política `validate-jwt` nas operações sensíveis

![Fluxo OAuth 2.0 com Azure API Management e Entra ID](https://learn.microsoft.com/en-us/azure/api-management/media/authentication-authorization-overview/oauth-token-backend.png)

## Boas Práticas de Desenvolvimento e Segurança

| Área                  | Recomendação Principal                                                                 | Por quê?                                      |
|-----------------------|----------------------------------------------------------------------------------------|-----------------------------------------------|
| Rede                  | Usar Virtual Network + Private Endpoint                                                | Evita exposição pública da API                |
| Autenticação          | OAuth 2.0 + JWT (validate-jwt) + Managed Identity                                      | Evita chaves fixas e facilita rotação         |
| Autorização           | RBAC + Azure Policies + APIM Subscriptions                                             | Controle fino de acesso                       |
| Segredos              | Azure Key Vault + Named Values no APIM                                                 | Rotação automática e auditoria                |
| Proteção              | Rate limiting, quota, IP filtering, WAF, validate-client-certificate                  | Previne abuso, DDoS e credential stuffing     |
| Monitoramento         | Azure Monitor + Log Analytics + Application Insights                                   | Detecção rápida de anomalias                  |
| Versionamento         | Usar versões e revisões de API                                                         | Atualizações sem quebrar clientes             |
| Ambiente              | Separar Dev / Staging / Prod (diferentes instâncias ou workspaces)                    | Isolamento de riscos                          |
| Backup / DR           | Exportar configurações periodicamente + Azure Backup                                  | Recuperação rápida em caso de falha           |

## Próximos Passos Sugeridos

- Importar uma API de exemplo (ex: Stripe-like mock)
- Configurar CI/CD com Azure DevOps ou GitHub Actions
- Habilitar o Developer Portal customizado
- Integrar com Azure Front Door + WAF para camada extra de proteção

## Autor
Desenvolvido por Allan Giaretta
