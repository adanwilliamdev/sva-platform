# SVA — Sua Vaga Aqui

![CI](https://github.com/adanwilliamdev/sva-platform/actions/workflows/ci.yml/badge.svg)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)
![License MIT](https://img.shields.io/badge/license-MIT-blue)

Plataforma de recrutamento que conecta candidatos e recrutadores com **compatibilidade explicável** entre currículos e vagas: cada score mostra quais habilidades foram atendidas e quais faltam.

Escrita em **Java 21** com **Spring Boot** (Spring MVC e Spring Security): backend, HTML renderizado no servidor e persistência via JDBC em uma única aplicação.

![Página inicial](docs/screenshots/01-inicio.png)

## Sumário

- [Telas](#telas)
- [Como executar](#como-executar)
- [Funcionalidades](#funcionalidades)
- [Motor de compatibilidade](#motor-de-compatibilidade)
- [Segurança](#segurança)
- [Arquitetura](#arquitetura)
- [Testes](#testes)

## Telas

| Vagas disponíveis | Compatibilidade antes da candidatura |
|---|---|
| ![Vagas](docs/screenshots/02-vagas.png) | ![Compatibilidade](docs/screenshots/04-compatibilidade.png) |

| Currículos | Candidaturas ordenadas por score |
|---|---|
| ![Currículos](docs/screenshots/03-curriculos.png) | ![Candidaturas](docs/screenshots/05-candidaturas.png) |

| Painel do recrutador | Mensagens |
|---|---|
| ![Painel](docs/screenshots/06-painel-recrutador.png) | ![Chat](docs/screenshots/07-chat.png) |

## Como executar

### Docker

```bash
RUN_SEED=true docker compose up --build
```

Acesse <http://localhost:8080>. `RUN_SEED=true` cria os dados de demonstração.

### Execução local

Requisitos: Java 21, Maven e PostgreSQL.

```bash
export DB_URL=jdbc:postgresql://localhost:5432/sva_db
export DB_USER=sva_user
export DB_PASSWORD=sva_password
export RUN_SEED=true

mvn package
java -jar target/sva.jar
```

As demais variáveis estão documentadas em [`.env.example`](.env.example).

### Credenciais de demonstração

| Perfil | Usuário | Senha |
|---|---|---|
| Recrutador | `recrutador` | `123456` |
| Candidato | `adan` | `123456` |

> Use apenas em ambiente local. Em produção, mantenha `RUN_SEED=false`.

## Funcionalidades

**Candidatos**

- Cadastro de currículos, com upload de PDF ou DOCX e extração do texto.
- Busca paginada de vagas por cargo, empresa, habilidade e local.
- Prévia de compatibilidade antes de se candidatar.
- Acompanhamento e retirada de candidaturas.
- Mensagens com recrutadores.

**Recrutadores**

- Publicação, edição, encerramento e reabertura de vagas.
- Candidaturas ordenadas por compatibilidade, com filtro por status.
- Agendamento, conclusão e cancelamento de entrevistas.
- Painel com indicadores e gráficos.
- Mensagens com candidatos.

## Motor de compatibilidade

Roda localmente, sem API externa.

```text
score = 60% habilidades atendidas + 40% similaridade textual (TF-IDF + cosseno)
```

Cada habilidade da vaga é procurada no **campo de habilidades** e no **texto extraído do currículo**.

| Regra | Exemplo | Resultado |
|---|---|---|
| Palavras inteiras | "Spring" × "Spring Boot" | casa |
| Trecho de outra palavra | "Java" × "JavaScript", "SQL" × "NoSQL" | não casa |
| Sinônimos | "JS" × "JavaScript", "K8s" × "Kubernetes" | casa |
| Erro de digitação (campo digitado, nomes com 5+ caracteres) | "Pyhton" × "Python" | casa |
| Nomes curtos no texto | "R$ 4.000", "João R. Silva" × "R" | não casa |

**Sinônimos:** a tabela fica em [`SkillTerms.java`](src/main/java/sva/matcher/SkillTerms.java). Para incluir um termo, acrescente uma linha.

**Limitações conhecidas**

- A análise é lexical: negações comuns ("não conheço Java", "nunca usei Docker") são descartadas do texto, mas outras formas de negar ainda contam como menção. O campo digitado de habilidades é aceito como declarado.
- Habilidades que também são palavras comuns (por exemplo, "Redes") podem casar fora do contexto técnico.
- "R", "C" e "Go" só são reconhecidos no texto em contexto de lista ("Linguagens: R, C e Go"), o que pode deixar passar menções em outras construções.
- PDFs digitalizados como imagem não têm texto a extrair (não há OCR).
- O score gravado em uma candidatura reflete o momento do envio.

## Segurança

- Login por formulário do Spring Security, com sessão expirando por inatividade; logout e troca de senha encerram as sessões em todos os dispositivos.
- Sair encerra as sessões do usuário em todos os dispositivos.
- Sessão no servidor com Spring Security (cookie HttpOnly, SameSite=Lax; Secure em produção) e CSRF. As sessões ficam em memória: rode uma única instância ou adicione o Spring Session.
- Senhas com PBKDF2-HMAC-SHA256 (600 mil iterações; hashes antigos são atualizados no login).
- CSRF do Spring Security em todos os formulários e controle de acesso por perfil.
- Content Security Policy, cabeçalhos de segurança e escape de HTML.
- Rate limiting por IP (geral, login e cadastro) e por conta (tentativas de senha).
- Confirmação de e-mail e aprovação de recrutadores; validação do conteúdo e limites de tamanho dos envios.
- HSTS em produção.

## Arquitetura

| Pacote | Responsabilidade |
|---|---|
| `sva.web` | Controllers, segurança e filtros (Spring) |
| `sva.view` | Renderização HTML, formatação e escape |
| `sva.service` | Regras de negócio, currículos e notificações |
| `sva.db` | Pool JDBC, consultas e modelos |
| `sva.security` | Hash de senhas |
| `sva.matcher` | Compatibilidade entre currículos e vagas |

As migrações (`src/main/resources/db/migration`) são aplicadas pelo Flyway na inicialização; o pool de conexões é o HikariCP. A saúde da aplicação é exposta em `GET /health` (503 quando o banco está fora). A busca de vagas usa a extensão `unaccent` do PostgreSQL (incluída na imagem oficial), criada na inicialização.

**Dependências de produção:** Spring Boot (Web MVC e Security), PostgreSQL JDBC Driver, Apache PDFBox, HikariCP e Flyway. Testes com JUnit e Testcontainers (precisa de Docker).

### Contas

- Novos cadastros precisam confirmar o e-mail. Sem SMTP (só fora de produção), o link aparece no log. Em produção, `SMTP_HOST` é obrigatório.
- Recrutadores precisam de aprovação: cadastre-se com um e-mail listado em `ADMIN_EMAILS`, confirme-o e acesse `/admin/recruiters`.
- Excluir uma conta de recrutador remove os dados pessoais e fecha as vagas, mantendo o histórico dos candidatos. A exclusão de candidato apaga tudo.

### Regras de candidatura

```text
PENDING → REVIEWED → ACCEPTED / REJECTED
```

- Uma candidatura pendente também pode ser recusada diretamente.
- Status finais não mudam.
- Candidaturas aprovadas ou com entrevista agendada não podem ser retiradas.
- Entrevistas exigem candidatura elegível e data futura.

## Testes

```bash
mvn test
```

A integração contínua (GitHub Actions) roda os testes, valida a imagem Docker e sobe a aplicação com PostgreSQL para checar as rotas principais.

## Licença

Distribuído sob a licença MIT. Veja [LICENSE](LICENSE).

## Frontend Angular (em migração)

O app em `frontend/` é servido em `/app/`. Por enquanto cobre login, logout e o usuário atual; o restante continua nas páginas renderizadas pelo servidor.

```bash
mvn spring-boot:run                 # backend em :8080
cd frontend && npm ci && npm start  # Angular em http://localhost:4200/app/
```

O `Dockerfile` já compila o Angular e o inclui no jar.
