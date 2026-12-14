# SVA — Sua Vaga Aqui

![CI](https://github.com/adanwilliamdev/sva-platform/actions/workflows/ci.yml/badge.svg)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![License MIT](https://img.shields.io/badge/license-MIT-blue)

Plataforma de recrutamento que conecta candidatos e recrutadores por meio de um sistema de análise de compatibilidade entre currículos e vagas, utilizando um algoritmo de matching baseado em processamento de texto.

A aplicação é desenvolvida integralmente em **Java 21**, com backend e frontend integrados em uma única aplicação, renderização HTML no servidor e persistência de dados via JDBC.

## 🚀 Executando o projeto

### Docker

```bash
docker compose up --build
```

Após iniciar, acesse:

**http://localhost:8080**

O ambiente de demonstração é inicializado automaticamente quando `RUN_SEED=true`.

### Execução local

**Requisitos:**
- Java 21
- Maven
- PostgreSQL

Configure as variáveis de ambiente:

```bash
export DB_URL=jdbc:postgresql://localhost:5432/sva_db
export DB_USER=sva_user
export DB_PASSWORD=sva_password
export RUN_SEED=true
```

Compile e execute:

```bash
mvn package
java -jar target/sva.jar
```

### Testes

```bash
mvn test
```

A integração contínua (GitHub Actions) compila, roda os testes, valida a imagem Docker e sobe a aplicação com PostgreSQL para checar as rotas principais.

A suíte de testes contempla o algoritmo de compatibilidade, segurança, endpoints HTTP, renderização de páginas e processamento de arquivos.

## 🔐 Credenciais de demonstração

| Perfil | Usuário | Senha |
|---|---|---|
| Recrutador | `recrutador` | `123456` |
| Candidato | `adan` | `123456` |

## ✨ Funcionalidades

### 👤 Candidatos
- Cadastro e autenticação de usuários.
- Gerenciamento e upload de currículos.
- Extração de texto de arquivos PDF e DOCX.
- Busca e filtros de vagas por título, empresa, habilidades e localização.
- Paginação dos resultados.
- Visualização detalhada das oportunidades.
- Análise de compatibilidade antes da candidatura.
- Score de compatibilidade entre currículo e vaga.
- Identificação de habilidades correspondentes e ausentes.
- Feedback sobre compatibilidade.
- Acompanhamento das candidaturas.
- Possibilidade de retirar candidaturas conforme as regras de status.
- Comunicação com recrutadores.

### 🏢 Recrutadores
- Cadastro e gerenciamento de vagas.
- Visualização e gerenciamento de candidaturas.
- Análise de compatibilidade dos candidatos.
- Identificação de habilidades atendidas e requisitos ausentes.
- Atualização de status das candidaturas.
- Agendamento de entrevistas.
- Comunicação com candidatos.
- Edição de vagas já publicadas.
- Candidaturas ordenadas por compatibilidade, com filtro por status.
- Conclusão ou cancelamento de entrevistas.
- Dashboard com indicadores e gráficos.
- Notificações e controle de mensagens não lidas.

### 🎯 Motor de compatibilidade

O sistema utiliza um algoritmo de matching textual que combina diferentes técnicas de análise para calcular a compatibilidade entre currículos e descrições de vagas.

- **TF-IDF:** ponderação da relevância dos termos.
- **Similaridade por cosseno:** comparação entre representações textuais.
- **Fuzzy matching:** identificação de correspondências aproximadas entre termos.
- **Análise de habilidades:** identificação de requisitos atendidos e ausentes.
- **Score de compatibilidade:** percentual de aderência entre candidato e oportunidade.

A análise é apresentada de forma explicativa, permitindo que candidatos e recrutadores compreendam os fatores que influenciam o resultado.

## 🛡️ Segurança

- Autenticação baseada em JWT.
- Cookies de sessão `HttpOnly` e `SameSite=Lax`.
- Hash de senhas utilizando PBKDF2-HMAC-SHA256.
- Proteção CSRF com double-submit cookie e token nos formulários.
- Validação de `Origin` e `Referer` em requisições POST.
- Content Security Policy (CSP).
- Cabeçalhos de segurança HTTP.
- Rate limiting.
- Escape de HTML para prevenção de XSS.
- Controle de acesso baseado em perfil.
- Renovação deslizante de sessão.
- Validação de transições de status das candidaturas.

## 🏗️ Arquitetura

A aplicação utiliza uma arquitetura organizada por responsabilidades, com servidor HTTP, regras de negócio, persistência e renderização de páginas integrados.

| Pacote | Responsabilidade |
|---|---|
| `sva.web` | Servidor HTTP, roteamento, processamento multipart, CSRF, cabeçalhos de segurança, rate limiting e definição de rotas |
| `sva.view` | Renderização HTML, componentes de páginas, formatação e escape de conteúdo |
| `sva.service` | Regras de negócio, processamento de currículos, notificações e funcionalidades da aplicação |
| `sva.db` | Conexão e pool JDBC, persistência, consultas SQL e modelos de dados |
| `sva.security` | Autenticação, JWT e hashing de senhas |
| `sva.matcher` | Algoritmo de compatibilidade entre currículos e vagas |

### Banco de dados

O schema é definido em `resources/schema.sql` e aplicado durante a inicialização da aplicação.

As instruções de criação utilizam operações idempotentes, permitindo inicialização segura e preservando estruturas existentes.

## 🔄 Regras de negócio

### Fluxo das candidaturas

```text
PENDING → REVIEWED → ACCEPTED / REJECTED
```

- Os status seguem transições controladas.
- Status finais não podem ser alterados.
- Candidaturas aprovadas ou com entrevista agendada não podem ser retiradas.
- Entrevistas são permitidas somente para candidaturas elegíveis.
- A data da entrevista deve ser futura.

### Pré-visualização de compatibilidade

Antes de se candidatar, o usuário pode visualizar:

- Score de compatibilidade.
- Feedback sobre o nível de aderência.
- Habilidades identificadas na vaga e no currículo.
- Requisitos atendidos.
- Habilidades ausentes.

## 📄 Processamento de currículos

O sistema permite upload e extração de conteúdo textual de currículos para utilização no mecanismo de compatibilidade.

| Formato | Processamento |
|---|---|
| PDF | Extração de texto |
| DOCX | Leitura e extração do conteúdo XML |

Os arquivos são processados para extrair informações relevantes utilizadas na comparação com os requisitos das vagas.

## 📊 Dashboard e monitoramento

- Indicadores de recrutamento.
- Gráficos SVG gerados no servidor.
- Registro de acessos por requisição.
- Logs contendo método HTTP, caminho, status, duração e IP.
- Endpoint de saúde da aplicação: `GET /health`.

## 💬 Comunicação

O sistema possui comunicação entre candidatos e recrutadores com:

- Mensagens entre usuários.
- Indicador de mensagens não lidas.
- Atualização automática da conversa.
- Exibição das mensagens mais recentes.

## 📦 Dependências

O projeto utiliza apenas duas dependências principais de produção:

| Biblioteca | Finalidade |
|---|---|
| PostgreSQL JDBC Driver | Conectividade com o banco de dados PostgreSQL |
| Apache PDFBox | Extração de texto de documentos PDF |

Os testes utilizam JUnit.

## 🛠️ Tecnologias

| Tecnologia | Aplicação |
|---|---|
| Java 21 | Linguagem e runtime |
| JDK HttpServer | Servidor HTTP |
| JDBC | Persistência e consultas SQL |
| PostgreSQL | Banco de dados relacional |
| Apache PDFBox | Processamento de arquivos PDF |
| Maven | Build e gerenciamento de dependências |
| HTML | Interface da aplicação |
| SVG | Gráficos renderizados no servidor |
| Docker | Containerização e execução do ambiente |

## 📌 Objetivo do projeto

O SVA — Sua Vaga Aqui foi desenvolvido para explorar uma plataforma de recrutamento completa, combinando processamento de currículos, análise de compatibilidade, gerenciamento de candidaturas, segurança, persistência relacional e renderização de interfaces.

O projeto demonstra a construção de uma aplicação Java integrada, com foco em organização de código, regras de negócio, segurança, processamento de dados e experiência do usuário.

---

**SVA — Sua Vaga Aqui**  
*Conectando talentos e oportunidades através da tecnologia.*

## 📄 Licença

Distribuído sob a licença MIT. Veja [LICENSE](LICENSE).
