package sva.view;

import static sva.view.Format.e;

import java.util.List;
import java.util.Map;
import java.util.Set;
import sva.db.Model.*;
import sva.matcher.AiMatcher.MatchResult;
import sva.service.ChatService;
import sva.service.Lists;
import sva.web.Request;

/** Todas as páginas HTML (renderizadas no servidor, sem JavaScript). */
public final class Views {
    private static final int MAX_SKILL_CHIPS = 6;

    private Views() {}

    // ================================================================== layout

    public static String page(Request req, String title, String body) {
        return page(req, title, body, "");
    }

    private static String page(Request req, String title, String body, String headExtra) {
        User user = req == null ? null : req.user();
        StringBuilder sb = new StringBuilder(4096);
        sb.append("<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<title>").append(e(title)).append(" · SVA</title>")
                .append("<link rel=\"icon\" href=\"/favicon.ico\"><link rel=\"stylesheet\" href=\"/static/style.css\">")
                .append(headExtra).append("</head><body>");
        sb.append("<nav class=\"nav\"><div class=\"nav-inner\"><a class=\"brand\" href=\"/\"><span class=\"dot\">S</span>SVA</a>")
                .append("<div class=\"nav-links\"><a href=\"/jobs\">Vagas</a>");
        if (user != null) {
            long unread = req.unread();
            sb.append("<a href=\"/dashboard\">Dashboard</a><a href=\"/chat\">Mensagens")
                    .append(unread > 0 ? " <span class=\"badge b-warning\">" + unread + "</span>" : "").append("</a>");
        }
        sb.append("</div>");
        if (user != null) {
            sb.append("<div class=\"nav-user\"><span class=\"chip-user\">").append(e(user.firstName())).append("</span>")
                    .append("<form class=\"inline\" method=\"post\" action=\"/logout\">")
                    .append("<button class=\"btn ghost sm\" type=\"submit\" aria-label=\"Sair\">Sair</button></form></div>");
        } else {
            sb.append("<div class=\"nav-user\"><a class=\"btn ghost sm\" href=\"/login\">Entrar</a>")
                    .append("<a class=\"btn sm\" href=\"/register\">Cadastrar</a></div>");
        }
        sb.append("</div></nav>").append(flash(req)).append(body).append("</body></html>");
        return injectCsrf(sb.toString(), req);
    }

    private static final java.util.regex.Pattern POST_FORM =
            java.util.regex.Pattern.compile("(<form[^>]*method=\"post\"[^>]*>)");

    /** Coloca o token CSRF em todo formulário POST da página. */
    private static String injectCsrf(String html, Request req) {
        if (req == null || req.csrf == null) {
            return html;
        }
        return POST_FORM.matcher(html).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(
                m.group(1) + "<input type=\"hidden\" name=\"_csrf\" value=\"" + e(req.csrf) + "\">"));
    }

    private static String flash(Request req) {
        if (req == null || req.flash == null) {
            return "";
        }
        int bar = req.flash.indexOf('|');
        if (bar < 0) {
            return "";
        }
        String type = "ok".equals(req.flash.substring(0, bar)) ? "ok" : "error";
        return "<div class=\"flash " + type + "\" role=\"status\">" + e(req.flash.substring(bar + 1)) + "</div>";
    }

    private static String container(String inner) {
        return "<main class=\"container\">" + inner + "</main>";
    }

    public static String error(Request req, int status, String message) {
        String title = switch (status) {
            case 403 -> "Acesso negado";
            case 404 -> "Página não encontrada";
            case 405 -> "Método não permitido";
            case 413 -> "Arquivo muito grande";
            case 429 -> "Muitas requisições";
            default -> status >= 500 ? "Algo deu errado" : "Não foi possível concluir";
        };
        return page(req, title, container("<div class=\"empty\"><div class=\"big display\">" + status + "</div>"
                + "<h1>" + e(title) + "</h1><p class=\"muted\" style=\"margin:8px 0 20px\">" + e(message) + "</p>"
                + "<a class=\"btn\" href=\"/\">Voltar ao início</a></div>"));
    }

    // ================================================================== componentes

    private static String field(String label, String id, String control, String hint) {
        return "<div class=\"field\"><label for=\"" + id + "\">" + label + "</label>" + control
                + (hint == null ? "" : "<div class=\"hint\">" + e(hint) + "</div>") + "</div>";
    }

    private static String input(String type, String id, String value, String placeholder, boolean required) {
        return "<input type=\"" + type + "\" id=\"" + id + "\" name=\"" + id + "\" value=\"" + e(value)
                + "\" placeholder=\"" + e(placeholder) + "\"" + (required ? " required" : "") + ">";
    }

    private static String textarea(String id, String value, int rows, boolean required) {
        return "<textarea id=\"" + id + "\" name=\"" + id + "\" rows=\"" + rows + "\"" + (required ? " required" : "")
                + ">" + e(value) + "</textarea>";
    }

    private static String formError(String error) {
        return error == null ? "" : "<p class=\"form-error\" role=\"alert\">" + e(error) + "</p>";
    }

    private static String stat(String label, Object value, String tone, String sub) {
        return "<div class=\"card stat " + tone + "\"><div class=\"v\">" + e(value) + "</div><div class=\"l\">"
                + e(label) + "</div>" + (sub == null ? "" : "<div class=\"subtle small\">" + e(sub) + "</div>") + "</div>";
    }

    private static String scoreCircle(double score) {
        double c = 2 * Math.PI * 22;
        double dash = Math.max(0, Math.min(100, score)) / 100 * c;
        return "<svg width=\"56\" height=\"56\" viewBox=\"0 0 56 56\" role=\"img\" aria-label=\"Compatibilidade "
                + Format.pct(score) + "%\"><circle cx=\"28\" cy=\"28\" r=\"22\" fill=\"none\" stroke=\"#2a2732\" stroke-width=\"5\"/>"
                + "<circle cx=\"28\" cy=\"28\" r=\"22\" fill=\"none\" stroke=\"#c9a227\" stroke-width=\"5\" stroke-linecap=\"round\" "
                + "stroke-dasharray=\"" + String.format(java.util.Locale.ROOT, "%.1f %.1f", dash, c)
                + "\" transform=\"rotate(-90 28 28)\"/><text x=\"28\" y=\"32\" text-anchor=\"middle\" font-size=\"12\" "
                + "font-weight=\"700\" fill=\"#f4efe6\">" + Format.pct(score) + "%</text></svg>";
    }

    private static String chips(String listValue, int max) {
        List<String> items = Lists.parse(listValue);
        if (items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<ul class=\"chips\" aria-label=\"Habilidades\">");
        for (String s : items.stream().limit(max).toList()) {
            sb.append("<li><span class=\"badge b-muted\">").append(e(s)).append("</span></li>");
        }
        if (items.size() > max) {
            sb.append("<li class=\"subtle small\">+").append(items.size() - max).append("</li>");
        }
        return sb.append("</ul>").toString();
    }

    private static String postButton(String action, String label, String cls, String... hidden) {
        StringBuilder sb = new StringBuilder("<form class=\"inline\" method=\"post\" action=\"" + e(action) + "\">");
        for (int i = 0; i + 1 < hidden.length; i += 2) {
            sb.append("<input type=\"hidden\" name=\"").append(e(hidden[i])).append("\" value=\"")
                    .append(e(hidden[i + 1])).append("\">");
        }
        return sb.append("<button class=\"btn ").append(cls).append("\" type=\"submit\">").append(label)
                .append("</button></form>").toString();
    }

    private static String empty(String icon, String title, String description, String actionText, String actionHref) {
        return "<div class=\"card empty\"><div class=\"big\">" + icon + "</div><h2>" + e(title) + "</h2><p class=\"muted\">"
                + e(description) + "</p>" + (actionText == null ? "" : "<p style=\"margin-top:16px\"><a class=\"btn\" href=\""
                + e(actionHref) + "\">" + e(actionText) + "</a></p>") + "</div>";
    }

    // ================================================================== home / auth

    public static String home(Request req) {
        boolean logged = req.user() != null;
        String[][] stats = {{"95%", "precisão", "gold"}, {"70%", "mais rápido", "green"}, {"10k+", "candidatos", "terra"},
                {"98%", "satisfação", "blue"}};
        String[][] features = {{"Match Perfeito", "IA analisa currículos e vagas"},
                {"Ranking Inteligente", "Candidatos ranqueados por compatibilidade"},
                {"Processo Ágil", "Análises automatizadas de currículos"}};
        StringBuilder sb = new StringBuilder("<section class=\"hero center\" style=\"margin-bottom:48px\">")
                .append("<p class=\"eyebrow\" style=\"margin-bottom:16px\">Recrutamento orientado por inteligência artificial</p>")
                .append("<h1>Sua Vaga Aqui, <em>com precisão</em></h1>")
                .append("<p class=\"muted\" style=\"margin:20px auto 32px;max-width:520px;font-size:1.1rem\">")
                .append("Conectamos talentos às melhores oportunidades usando inteligência artificial.</p>");
        if (!logged) {
            sb.append("<div class=\"row\" style=\"justify-content:center\"><a class=\"btn lg\" href=\"/register\">Começar Agora →</a>")
                    .append("<a class=\"btn outline lg\" href=\"/login\">Já tenho conta</a></div>");
        } else {
            sb.append("<a class=\"btn lg\" href=\"/dashboard\">Ir para o Dashboard</a>");
        }
        sb.append("</section><section class=\"grid g4\" style=\"margin-bottom:48px\">");
        for (String[] s : stats) {
            sb.append(stat(s[1], s[0], s[2], null));
        }
        sb.append("</section><section><div class=\"center\" style=\"margin-bottom:24px\"><h1 style=\"font-size:1.7rem\">")
                .append("Por que escolher o SVA?</h1><p class=\"muted small\">Tecnologia de ponta para conectar talentos</p></div>")
                .append("<div class=\"grid g3\">");
        for (String[] f : features) {
            sb.append("<div class=\"card center\"><h2>").append(e(f[0])).append("</h2><p class=\"muted small\" style=\"margin-top:6px\">")
                    .append(e(f[1])).append("</p></div>");
        }
        return page(req, "Início", container(sb.append("</div></section>").toString()));
    }

    public static String login(Request req, String username, String error) {
        return page(req, "Entrar", "<main class=\"container narrow\"><div class=\"card\"><h1 class=\"center\">Bem-vindo de volta</h1>"
                + "<p class=\"muted small center\" style=\"margin:4px 0 20px\">Faça login para continuar</p>" + formError(error)
                + "<form method=\"post\" action=\"/login\">"
                + field("Usuário", "username", input("text", "username", username, "Digite seu usuário", true)
                        .replace("<input ", "<input autocomplete=\"username\" autofocus "), null)
                + field("Senha", "password", input("password", "password", "", "Digite sua senha", true)
                        .replace("<input ", "<input autocomplete=\"current-password\" "), null)
                + "<div style=\"margin-top:18px\"><button class=\"btn block\" type=\"submit\">Entrar</button></div></form>"
                + "<p class=\"muted small center\" style=\"margin-top:16px\">Não tem uma conta? <a href=\"/register\">Cadastre-se</a></p>"
                + "</div></main>");
    }

    public static String register(Request req, Map<String, String> v, String error) {
        String type = v.getOrDefault("user_type", "candidate");
        String select = "<select id=\"user_type\" name=\"user_type\"><option value=\"candidate\""
                + ("candidate".equals(type) ? " selected" : "") + ">Candidato</option><option value=\"recruiter\""
                + ("recruiter".equals(type) ? " selected" : "") + ">Recrutador</option></select>";
        return page(req, "Cadastro", "<main class=\"container narrow\"><div class=\"card\"><h1 class=\"center\">Crie sua conta</h1>"
                + "<p class=\"muted small center\" style=\"margin:4px 0 20px\">Comece a usar o SVA agora</p>" + formError(error)
                + "<form method=\"post\" action=\"/register\">"
                + field("Nome completo", "full_name", input("text", "full_name", v.get("full_name"), "Seu nome", true), null)
                + field("E-mail", "email", input("email", "email", v.get("email"), "voce@exemplo.com", true), null)
                + field("Usuário", "username", input("text", "username", v.get("username"), "Escolha um usuário", true), null)
                + field("Senha", "password", input("password", "password", "", "Mínimo de 6 caracteres", true), null)
                + field("Eu sou", "user_type", select, null)
                + "<div style=\"margin-top:18px\"><button class=\"btn block\" type=\"submit\">Criar conta</button></div></form>"
                + "<p class=\"muted small center\" style=\"margin-top:16px\">Já tem conta? <a href=\"/login\">Entrar</a></p>"
                + "</div></main>");
    }

    // ================================================================== vagas

    public static String jobs(Request req, Page<Job> page, List<Resume> resumes, Set<Integer> appliedJobIds) {
        User user = req.user();
        boolean candidate = user != null && user.isCandidate();
        StringBuilder sb = new StringBuilder("<div style=\"margin-bottom:20px\"><h1>Vagas Disponíveis</h1>")
                .append("<p class=\"muted small\">Encontre a oportunidade perfeita para você</p></div>")
                .append("<form method=\"get\" action=\"/jobs\" class=\"card row\" style=\"margin-bottom:20px;flex-wrap:nowrap\">")
                .append("<input type=\"text\" name=\"q\" value=\"").append(e(page.q())).append("\" placeholder=\"Cargo, empresa ou habilidade\" aria-label=\"Buscar\">")
                .append("<input type=\"text\" name=\"location\" value=\"").append(e(page.location())).append("\" placeholder=\"Local\" aria-label=\"Local\" style=\"max-width:200px\">")
                .append("<button class=\"btn\" type=\"submit\">Buscar</button>")
                .append(page.q().isEmpty() && page.location().isEmpty() ? "" : "<a class=\"btn ghost\" href=\"/jobs\">Limpar</a>")
                .append("</form><p class=\"muted small\" style=\"margin-bottom:12px\">").append(page.total())
                .append(page.total() == 1 ? " vaga encontrada" : " vagas encontradas").append("</p><div class=\"stack\">");
        for (Job job : page.items()) {
            sb.append("<article class=\"card\"><div class=\"row between\" style=\"align-items:flex-start\"><h2 style=\"font-size:1.2rem\"><a href=\"/jobs/")
                    .append(job.id()).append("\" style=\"color:inherit\">").append(e(job.title())).append("</a></h2>")
                    .append(job.active() ? "<span class=\"badge b-success\">Ativa</span>" : "")
                    .append("</div><p class=\"muted\" style=\"margin:6px 0\">").append(e(job.company())).append("</p>")
                    .append("<div class=\"row muted small\">");
            if (job.location() != null && !job.location().isEmpty()) {
                sb.append("<span>📍 ").append(e(job.location())).append("</span>");
            }
            if (job.salaryRange() != null && !job.salaryRange().isEmpty()) {
                sb.append("<span>💰 ").append(e(job.salaryRange())).append("</span>");
            }
            sb.append("<span>🗓 ").append(Format.date(job.createdAt())).append("</span></div>")
                    .append("<p class=\"muted small\" style=\"margin-top:10px\">").append(e(truncate(job.description(), 280)))
                    .append("</p>").append(chips(job.skillsRequired(), MAX_SKILL_CHIPS));
            sb.append("<div class=\"row\" style=\"margin-top:14px\"><a class=\"btn outline\" href=\"/jobs/").append(job.id()).append("\">Ver detalhes</a>");
            if (candidate) {
                if (appliedJobIds.contains(job.id())) {
                    sb.append("<span class=\"btn secondary\" aria-disabled=\"true\">✓ Candidatura enviada</span>");
                } else if (resumes.isEmpty()) {
                    sb.append("<a class=\"btn outline\" href=\"/resume\">Cadastrar Currículo</a>");
                } else {
                    sb.append("<form method=\"post\" action=\"/jobs/").append(job.id()).append("/apply\" class=\"row\">")
                            .append("<select name=\"resume_id\" aria-label=\"Currículo\" style=\"width:auto;min-width:200px\">");
                    for (Resume r : resumes) {
                        sb.append("<option value=\"").append(r.id()).append("\">").append(e(r.title())).append("</option>");
                    }
                    sb.append("</select><button class=\"btn\" type=\"submit\">Candidatar-se</button></form>");
                }
            } else if (user != null && user.isRecruiter() && job.recruiterId() == user.id()) {
                sb.append("<a class=\"btn outline sm\" href=\"/applications?jobId=").append(job.id()).append("\">Ver candidaturas</a>");
            }
            sb.append("</div></article>");
        }
        if (page.items().isEmpty()) {
            sb.append(empty("💼", "Nenhuma vaga encontrada", page.q().isEmpty() && page.location().isEmpty()
                    ? "Volte em breve para novas oportunidades!" : "Tente outros termos de busca.", null, null));
        }
        return page(req, "Vagas", container(sb.append("</div>").append(pager(page)).toString()));
    }

    private static String pager(Page<?> p) {
        if (p.pages() <= 1) {
            return "";
        }
        String base = "/jobs?q=" + urlEncode(p.q()) + "&location=" + urlEncode(p.location()) + "&page=";
        return "<nav class=\"row\" style=\"justify-content:center;margin-top:24px\" aria-label=\"Paginação\">"
                + (p.hasPrev() ? "<a class=\"btn outline sm\" href=\"" + e(base + (p.page() - 1)) + "\">← Anterior</a>" : "<span class=\"btn ghost sm\" aria-disabled=\"true\">← Anterior</span>")
                + "<span class=\"muted small\">Página " + p.page() + " de " + p.pages() + "</span>"
                + (p.hasNext() ? "<a class=\"btn outline sm\" href=\"" + e(base + (p.page() + 1)) + "\">Próxima →</a>" : "<span class=\"btn ghost sm\" aria-disabled=\"true\">Próxima →</span>")
                + "</nav>";
    }

    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Habilidades que casam (verde) e que faltam (amarelo) numa comparação currículo × vaga. */
    private static String skillBlock(MatchResult m) {
        StringBuilder sb = new StringBuilder();
        List<String> matched = m.breakdown().matchedSkillNames();
        List<String> missing = sva.service.MatchService.missingSkills(m);
        if (m.breakdown().totalSkills() == 0) {
            return "<p class=\"subtle small\">A vaga não lista habilidades; o score usa só a similaridade de texto.</p>";
        }
        sb.append("<p class=\"small\" style=\"margin-top:10px\"><strong>Habilidades:</strong> ").append(m.breakdown().matchedSkills())
                .append(" de ").append(m.breakdown().totalSkills()).append(" exigidas</p><ul class=\"chips\" style=\"margin-top:6px\">");
        for (String s : matched) {
            sb.append("<li><span class=\"badge b-success\">✓ ").append(e(s)).append("</span></li>");
        }
        for (String s : missing) {
            sb.append("<li><span class=\"badge b-warning\">✗ ").append(e(s)).append("</span></li>");
        }
        return sb.append("</ul>").toString();
    }

    /** Detalhe da vaga; para candidatos, mostra a prévia de compatibilidade do currículo escolhido. */
    public static String jobDetail(Request req, Job job, List<Resume> resumes, String appliedStatus,
                                   Integer selectedResumeId, MatchResult preview) {
        User user = req.user();
        StringBuilder sb = new StringBuilder("<div class=\"card\"><div class=\"row between\" style=\"align-items:flex-start\"><div><h1>")
                .append(e(job.title())).append("</h1><p class=\"muted\" style=\"margin-top:4px\">").append(e(job.company())).append("</p></div>")
                .append(job.active() ? "<span class=\"badge b-success\">Ativa</span>" : "<span class=\"badge b-danger\">Encerrada</span>")
                .append("</div><div class=\"row muted small\" style=\"margin-top:10px\">");
        if (job.location() != null && !job.location().isEmpty()) {
            sb.append("<span>📍 ").append(e(job.location())).append("</span>");
        }
        if (job.salaryRange() != null && !job.salaryRange().isEmpty()) {
            sb.append("<span>💰 ").append(e(job.salaryRange())).append("</span>");
        }
        sb.append("<span>🗓 Publicada em ").append(Format.date(job.createdAt())).append("</span></div>")
                .append("<h2 style=\"margin-top:20px\">Descrição</h2><p style=\"white-space:pre-wrap;margin-top:6px\">").append(e(job.description())).append("</p>")
                .append(bulletSection("Requisitos", Lists.parse(job.requirements())));
        if (!Lists.parse(job.skillsRequired()).isEmpty()) {
            sb.append("<h2 style=\"margin-top:20px\">Habilidades</h2>").append(chips(job.skillsRequired(), 100));
        }
        sb.append("</div>");

        sb.append("<div class=\"card\">");
        if (user == null) {
            sb.append("<p>Para se candidatar, <a href=\"/login\">entre</a> ou <a href=\"/register\">crie sua conta</a>.</p>");
        } else if (user.isRecruiter()) {
            sb.append(job.recruiterId() == user.id()
                    ? "<a class=\"btn\" href=\"/applications?jobId=" + job.id() + "\">Ver candidaturas desta vaga</a>"
                    : "<p class=\"muted\">Você está logado como recrutador.</p>");
        } else if (appliedStatus != null) {
            sb.append("<div class=\"row between\"><p><strong>Você já se candidatou a esta vaga.</strong></p>")
                    .append(Format.applicationBadge(appliedStatus)).append("</div><p style=\"margin-top:10px\"><a href=\"/applications\">Ver minhas candidaturas →</a></p>");
        } else if (!job.active()) {
            sb.append("<p class=\"muted\">Esta vaga não está mais recebendo candidaturas.</p>");
        } else if (resumes.isEmpty()) {
            sb.append("<p class=\"muted\" style=\"margin-bottom:12px\">Cadastre um currículo para ver sua compatibilidade e se candidatar.</p><a class=\"btn\" href=\"/resume\">Cadastrar Currículo</a>");
        } else {
            sb.append("<h2>Sua compatibilidade</h2><form method=\"get\" action=\"/jobs/").append(job.id())
                    .append("\" class=\"row\" style=\"margin-top:10px\"><select name=\"resume_id\" aria-label=\"Currículo\" style=\"width:auto;min-width:240px\">");
            for (Resume r : resumes) {
                sb.append("<option value=\"").append(r.id()).append("\"").append(selectedResumeId != null && selectedResumeId == r.id() ? " selected" : "")
                        .append(">").append(e(r.title())).append("</option>");
            }
            sb.append("</select><button class=\"btn secondary\" type=\"submit\">Calcular</button></form>");
            if (preview != null && selectedResumeId != null) {
                sb.append("<div class=\"row\" style=\"margin-top:16px;align-items:flex-start;flex-wrap:nowrap\">").append(scoreCircle(preview.score()))
                        .append("<div><p>").append(e(preview.feedback())).append("</p>").append(skillBlock(preview)).append("</div></div>")
                        .append("<form method=\"post\" action=\"/jobs/").append(job.id()).append("/apply\" style=\"margin-top:16px\">")
                        .append("<input type=\"hidden\" name=\"resume_id\" value=\"").append(selectedResumeId).append("\">")
                        .append("<button class=\"btn\" type=\"submit\">Candidatar-se com este currículo</button></form>");
            }
        }
        sb.append("</div><p style=\"margin-top:16px\"><a class=\"btn outline\" href=\"/jobs\">← Todas as vagas</a></p>");
        return page(req, job.title(), container("<div class=\"stack\">" + sb + "</div>"));
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max).stripTrailing() + "…";
    }

    public static String postJob(Request req, Map<String, String> v, String error) {
        return page(req, "Publicar vaga", "<main class=\"container\" style=\"max-width:760px\"><div class=\"card\">"
                + "<h1>Publicar Nova Vaga</h1><p class=\"muted small\" style=\"margin:4px 0 20px\">Descreva a oportunidade para atrair os melhores candidatos</p>"
                + formError(error) + "<form method=\"post\" action=\"/post-job\">"
                + field("Título", "title", input("text", "title", v.get("title"), "Ex.: Desenvolvedor Java Pleno", true), null)
                + field("Empresa", "company", input("text", "company", v.get("company"), "Nome da empresa", true), null)
                + "<div class=\"grid g2\">"
                + field("Local", "location", input("text", "location", v.get("location"), "Remoto, São Paulo…", false), null)
                + field("Faixa salarial", "salary_range", input("text", "salary_range", v.get("salary_range"), "R$ 8.000 - R$ 12.000", false), null)
                + "</div>" + field("Descrição", "description", textarea("description", v.get("description"), 6, true), null)
                + field("Requisitos (um por linha)", "requirements", textarea("requirements", v.get("requirements"), 4, false), null)
                + field("Habilidades (separadas por vírgula)", "skills_required",
                        input("text", "skills_required", v.get("skills_required"), "Python, React, SQL, Docker", false),
                        "Usadas no cálculo de compatibilidade com os currículos.")
                + "<div class=\"row\" style=\"margin-top:18px\"><button class=\"btn\" type=\"submit\">Publicar vaga</button>"
                + "<a class=\"btn outline\" href=\"/dashboard\">Cancelar</a></div></form></div></main>");
    }

    // ================================================================== currículos

    public static String resumes(Request req, List<Resume> list, Map<String, String> v, String error) {
        StringBuilder sb = new StringBuilder("<div style=\"margin-bottom:24px\"><h1>Meus Currículos</h1>")
                .append("<p class=\"muted small\">Mantenha seus dados atualizados para melhores resultados</p></div>")
                .append("<div class=\"grid g2\" style=\"align-items:start\"><div class=\"card\"><h2>Novo currículo</h2>")
                .append("<div style=\"margin-top:14px\">").append(formError(error))
                .append("<form method=\"post\" action=\"/resume\" enctype=\"multipart/form-data\">")
                .append(field("Título", "title", input("text", "title", v.get("title"), "Ex.: Desenvolvedor Backend", true), null))
                .append(field("Habilidades (separadas por vírgula)", "skills", input("text", "skills", v.get("skills"), "Python, React, SQL, Git", false), null))
                .append(field("Experiência (uma por linha)", "experience", textarea("experience", v.get("experience"), 4, false), null))
                .append(field("Formação (uma por linha)", "education", textarea("education", v.get("education"), 3, false), null))
                .append(field("Arquivo (PDF ou DOCX)", "file", "<input type=\"file\" id=\"file\" name=\"file\" accept=\".pdf,.docx\">",
                        "O texto do arquivo é extraído e usado no cálculo de compatibilidade."))
                .append("<div style=\"margin-top:18px\"><button class=\"btn\" type=\"submit\">Salvar currículo</button></div></form></div></div>")
                .append("<div class=\"stack-sm\">");
        for (Resume r : list) {
            sb.append("<div class=\"card\"><div class=\"row between\"><div><h2>").append(e(r.title())).append("</h2>")
                    .append("<p class=\"subtle small\">Criado em ").append(Format.date(r.createdAt()))
                    .append(r.fileName() != null ? " · 📎 " + e(r.fileName()) : "").append("</p></div><div class=\"row\">")
                    .append("<a class=\"btn secondary sm\" href=\"/resumes/").append(r.id()).append("\">Ver</a>")
                    .append(postButton("/resume/" + r.id() + "/delete", "Excluir", "danger sm")).append("</div></div>")
                    .append(chips(r.skills(), 10)).append("</div>");
        }
        if (list.isEmpty()) {
            sb.append(empty("📄", "Nenhum currículo ainda", "Cadastre seu primeiro currículo ao lado.", null, null));
        }
        return page(req, "Currículos", container(sb.append("</div></div>").toString()));
    }

    public static String resumeDetail(Request req, Resume r, String ownerName) {
        StringBuilder sb = new StringBuilder("<div class=\"card\"><div class=\"row between\"><div><h1>")
                .append(e(r.title())).append("</h1><p class=\"muted small\">").append(e(ownerName == null ? "" : ownerName))
                .append(" · criado em ").append(Format.date(r.createdAt())).append(r.fileName() != null ? " · 📎 " + e(r.fileName()) : "")
                .append("</p></div></div>");
        List<String> skills = Lists.parse(r.skills());
        if (!skills.isEmpty()) {
            sb.append("<h2 style=\"margin-top:20px\">Habilidades</h2>").append(chips(r.skills(), 100));
        }
        sb.append(bulletSection("Experiência", Lists.parse(r.experience()))).append(bulletSection("Formação", Lists.parse(r.education())));
        if (r.rawText() != null && !r.rawText().isBlank()) {
            sb.append("<h2 style=\"margin-top:20px;margin-bottom:8px\">Texto do currículo</h2><pre class=\"text\">")
                    .append(e(truncate(r.rawText(), 6000))).append("</pre>");
        }
        String back = req.user() != null && req.user().isRecruiter() ? "/applications" : "/resume";
        return page(req, r.title(), container(sb.append("</div><p style=\"margin-top:16px\"><a class=\"btn outline\" href=\"")
                .append(back).append("\">← Voltar</a></p>").toString()));
    }

    private static String bulletSection(String title, List<String> items) {
        if (items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<h2 style=\"margin-top:20px;margin-bottom:8px\">" + e(title) + "</h2><ul>");
        for (String i : items) {
            sb.append("<li>").append(e(i)).append("</li>");
        }
        return sb.append("</ul>").toString();
    }

    // ================================================================== dashboards

    public static String candidateDashboard(Request req, List<Resume> resumes, List<MyApplication> apps,
                                            List<InterviewView> interviews) {
        User user = req.user();
        double avg = apps.isEmpty() ? 0 : apps.stream().mapToDouble(a -> a.app().scoreOrZero()).average().orElse(0);
        double best = apps.stream().mapToDouble(a -> a.app().scoreOrZero()).max().orElse(0);
        List<InterviewView> upcoming = interviews.stream().filter(i -> "scheduled".equals(i.interview().status()))
                .sorted(java.util.Comparator.comparing(i -> i.interview().scheduledAt())).toList();
        StringBuilder sb = new StringBuilder("<div class=\"row between\" style=\"margin-bottom:24px\"><div><h1>Olá, ")
                .append(e(user.firstName())).append("</h1><p class=\"muted small\">Acompanhe suas candidaturas</p></div>")
                .append("<span class=\"muted small\">").append(Format.date(java.time.Instant.now())).append("</span></div>")
                .append("<div class=\"grid g4\" style=\"margin-bottom:24px\">")
                .append(stat("Currículos", resumes.size(), "gold", null)).append(stat("Candidaturas", apps.size(), "green", null))
                .append(stat("Score Médio", Format.pct(avg) + "%", "terra", null))
                .append(stat("Melhor Score", Format.pct(best) + "%", "blue", null)).append("</div>");
        if (!upcoming.isEmpty()) {
            sb.append("<div class=\"card\" style=\"margin-bottom:24px\"><h2>Próximas Entrevistas</h2><ul class=\"list\" style=\"margin-top:12px\">");
            for (InterviewView iv : upcoming) {
                Interview i = iv.interview();
                sb.append("<li><div><p><strong>").append(e(iv.jobTitle() != null ? iv.jobTitle() : "Vaga #" + i.jobId()))
                        .append("</strong></p><p class=\"muted small\">").append(Format.dateTime(i.scheduledAt()))
                        .append(i.location() != null && !i.location().isEmpty() ? " • " + e(i.location()) : "")
                        .append("</p></div>").append(Format.interviewBadge(i.status())).append("</li>");
            }
            sb.append("</ul></div>");
        }
        if (apps.isEmpty()) {
            sb.append(empty("📋", "Nenhuma candidatura ainda", "Comece a buscar vagas agora!", "Buscar Vagas", "/jobs"));
        } else {
            sb.append("<div class=\"card\"><div class=\"row between\"><div><h2>Últimas Candidaturas</h2>")
                    .append("<p class=\"subtle small\">Suas candidaturas mais recentes</p></div><a href=\"/applications\">Ver todas →</a></div>")
                    .append("<ul class=\"list\" style=\"margin-top:12px\">");
            List<MyApplication> latest = new java.util.ArrayList<>(apps);
            java.util.Collections.reverse(latest);
            for (MyApplication a : latest.stream().limit(5).toList()) {
                sb.append("<li><div><p><strong>").append(e(a.jobTitle())).append("</strong></p><p class=\"muted small\">")
                        .append(Format.date(a.app().appliedAt())).append("</p></div><div class=\"row\"><span class=\"score\">")
                        .append(Format.pct(a.app().scoreOrZero())).append("%</span>").append(Format.applicationBadge(a.app().status()))
                        .append("</div></li>");
            }
            sb.append("</ul></div>");
        }
        sb.append("<div class=\"row\" style=\"margin-top:24px\"><a class=\"btn\" href=\"/jobs\">Buscar Vagas</a>")
                .append("<a class=\"btn outline\" href=\"/resume\">Atualizar Currículo</a></div>");
        return page(req, "Dashboard", container(sb.toString()));
    }

    public static String recruiterDashboard(Request req, RecruiterAnalytics a, List<InterviewView> interviews) {
        User user = req.user();
        StringBuilder sb = new StringBuilder("<div class=\"row between\" style=\"margin-bottom:24px\"><div><h1>Olá, ")
                .append(e(user.firstName())).append("</h1><p class=\"muted small\">Visão geral do seu processo seletivo</p></div>")
                .append("<div class=\"row\"><a class=\"btn\" href=\"/post-job\">Publicar Vaga</a>")
                .append("<a class=\"btn outline\" href=\"/applications\">Candidaturas</a></div></div>")
                .append("<div class=\"grid g4\" style=\"margin-bottom:24px\">")
                .append(stat("Vagas", a.totalJobs(), "gold", a.activeJobs() + " ativas"))
                .append(stat("Candidaturas", a.totalApplications(), "green", "total recebidas"))
                .append(stat("Aprovação", a.approvalRate() + "%", "terra", "dos candidatos"))
                .append(stat("Score Médio", a.avgScore() + "%", "blue", "dos candidatos")).append("</div>")
                .append("<div class=\"grid g2\" style=\"margin-bottom:24px;align-items:start\"><div class=\"card\"><h2>Candidaturas por Período</h2>")
                .append(trendChart(a.trend7d())).append("</div><div class=\"card\"><h2>Distribuição de Status</h2>")
                .append(statusChart(a.status())).append("</div></div>");

        sb.append("<div class=\"grid g2\" style=\"align-items:start\"><div class=\"card\"><h2>Top 3 Vagas</h2>");
        if (a.topJobs().isEmpty()) {
            sb.append("<p class=\"muted small\" style=\"margin-top:12px\">Você ainda não publicou vagas.</p>");
        } else {
            sb.append("<ul class=\"list\" style=\"margin-top:12px\">");
            for (JobSummary j : a.topJobs().stream().limit(3).toList()) {
                sb.append("<li><div><p><strong>").append(e(j.title())).append("</strong></p><p class=\"muted small\">")
                        .append(e(j.company())).append(" · ").append(j.applications()).append(" candidatura(s)</p></div>")
                        .append("<div class=\"row\"><span class=\"score\">").append(Format.pct(j.avgScore())).append("%</span>")
                        .append("<a class=\"btn secondary sm\" href=\"/applications?jobId=").append(j.jobId()).append("\">Ver</a></div></li>");
            }
            sb.append("</ul>");
        }
        sb.append("</div><div class=\"card\"><h2>Melhores Candidatos</h2>");
        if (a.topCandidates().isEmpty()) {
            sb.append("<p class=\"muted small\" style=\"margin-top:12px\">Nenhuma candidatura recebida ainda.</p>");
        } else {
            sb.append("<ul class=\"list\" style=\"margin-top:12px\">");
            for (TopCandidate c : a.topCandidates()) {
                sb.append("<li><div><p><strong>").append(e(c.candidateName())).append("</strong></p><p class=\"muted small\">")
                        .append(e(c.jobTitle())).append("</p></div><div class=\"row\"><span class=\"score\">")
                        .append(Format.pct(c.score())).append("%</span>").append(Format.applicationBadge(c.status()))
                        .append("</div></li>");
            }
            sb.append("</ul>");
        }
        sb.append("</div></div>");

        List<InterviewView> upcoming = interviews.stream().filter(i -> "scheduled".equals(i.interview().status()))
                .sorted(java.util.Comparator.comparing(i -> i.interview().scheduledAt())).toList();
        if (!upcoming.isEmpty()) {
            sb.append("<div class=\"card\" style=\"margin-top:24px\"><h2>Próximas Entrevistas</h2><ul class=\"list\" style=\"margin-top:12px\">");
            for (InterviewView iv : upcoming) {
                sb.append("<li><div><p><strong>").append(e(iv.candidateName())).append("</strong> — ").append(e(iv.jobTitle()))
                        .append("</p><p class=\"muted small\">").append(Format.dateTime(iv.interview().scheduledAt()))
                        .append(iv.interview().location() != null && !iv.interview().location().isEmpty()
                                ? " • " + e(iv.interview().location()) : "").append("</p></div><div class=\"row\">")
                        .append(Format.interviewBadge(iv.interview().status()))
                        .append(postButton("/interviews/" + iv.interview().id() + "/cancel", "Cancelar", "outline sm"))
                        .append("</div></li>");
            }
            sb.append("</ul></div>");
        }
        return page(req, "Dashboard", container(sb.toString()));
    }

    private static String trendChart(List<TrendPoint> trend) {
        int max = Math.max(1, trend.stream().mapToInt(TrendPoint::count).max().orElse(1));
        StringBuilder sb = new StringBuilder("<svg viewBox=\"0 0 560 220\" width=\"100%\" role=\"img\" aria-label=\"Candidaturas nos últimos 7 dias\" ")
                .append("style=\"margin-top:12px\"><line x1=\"10\" y1=\"170\" x2=\"550\" y2=\"170\" stroke=\"#26232c\"/>");
        for (int i = 0; i < trend.size(); i++) {
            TrendPoint p = trend.get(i);
            double h = (double) p.count() / max * 140;
            int x = 22 + i * 76;
            sb.append("<rect x=\"").append(x).append("\" y=\"").append(String.format(java.util.Locale.ROOT, "%.1f", 170 - h))
                    .append("\" width=\"46\" height=\"").append(String.format(java.util.Locale.ROOT, "%.1f", h))
                    .append("\" rx=\"3\" fill=\"#c9a227\" fill-opacity=\"").append(p.count() == 0 ? "0.15" : "0.85").append("\"/>")
                    .append("<text x=\"").append(x + 23).append("\" y=\"").append(String.format(java.util.Locale.ROOT, "%.1f", 164 - h))
                    .append("\" text-anchor=\"middle\" font-size=\"12\" fill=\"#f4efe6\">").append(p.count()).append("</text>")
                    .append("<text x=\"").append(x + 23).append("\" y=\"192\" text-anchor=\"middle\" font-size=\"11\" fill=\"#6b655a\">")
                    .append(e(p.date().substring(8) + "/" + p.date().substring(5, 7))).append("</text>");
        }
        return sb.append("</svg>").toString();
    }

    private static String statusChart(StatusBreakdown s) {
        int total = s.pending() + s.reviewed() + s.accepted() + s.rejected();
        if (total == 0) {
            return "<p class=\"muted center\" style=\"padding:48px 0\">Nenhuma candidatura com status definido</p>";
        }
        Object[][] rows = {{"Pendente", s.pending(), "#d9b84a"}, {"Em análise", s.reviewed(), "#d9846c"},
                {"Aprovado", s.accepted(), "#4ade80"}, {"Recusado", s.rejected(), "#f87171"}};
        StringBuilder bar = new StringBuilder("<div class=\"bar-track\" style=\"margin-top:20px;height:18px\" role=\"img\" aria-label=\"Distribuição de status\">");
        StringBuilder legend = new StringBuilder("<ul class=\"legend list\" style=\"display:flex;background:none\">");
        for (Object[] r : rows) {
            int n = (Integer) r[1];
            if (n == 0) {
                continue;
            }
            bar.append("<div style=\"width:").append(String.format(java.util.Locale.ROOT, "%.2f", n * 100.0 / total))
                    .append("%;background:").append(r[2]).append("\"></div>");
            legend.append("<li style=\"background:none;padding:0\"><i style=\"background:").append(r[2]).append("\"></i>")
                    .append(e(r[0])).append(": ").append(n).append(" (").append(Math.round(n * 100.0 / total)).append("%)</li>");
        }
        return bar.append("</div>").append(legend).append("</ul>").toString();
    }

    // ================================================================== candidaturas

    public static String candidateApplications(Request req, List<MyApplication> apps) {
        StringBuilder sb = new StringBuilder("<div style=\"margin-bottom:24px\"><h1>Minhas Candidaturas</h1>")
                .append("<p class=\"muted small\">").append(apps.size()).append(" candidatura(s)</p></div><div class=\"stack\">");
        List<MyApplication> ordered = new java.util.ArrayList<>(apps);
        java.util.Collections.reverse(ordered);
        for (MyApplication m : ordered) {
            sb.append("<article class=\"card row between\"><div><h2 style=\"font-size:1.1rem\">").append(e(m.jobTitle()))
                    .append("</h2><p class=\"muted small\">").append(e(m.jobCompany()))
                    .append(m.jobLocation() != null && !m.jobLocation().isEmpty() ? " · " + e(m.jobLocation()) : "")
                    .append("</p><p class=\"subtle small\">Enviada em ").append(Format.date(m.app().appliedAt()))
                    .append("</p></div><div class=\"row\">").append(scoreCircle(m.app().scoreOrZero()))
                    .append(Format.applicationBadge(m.app().status()));
            if (!"accepted".equals(m.app().status())) {
                sb.append(postButton("/applications/" + m.app().id() + "/withdraw", "Retirar", "outline sm"));
            }
            sb.append("<a class=\"btn secondary sm\" href=\"/jobs/").append(m.app().jobId()).append("\">Ver vaga</a></div></article>");
        }
        if (apps.isEmpty()) {
            sb.append(empty("📋", "Nenhuma candidatura ainda", "Comece a buscar vagas agora!", "Buscar Vagas", "/jobs"));
        }
        return page(req, "Candidaturas", container(sb.append("</div>").toString()));
    }

    public static String recruiterApplications(Request req, List<Job> jobs, Job current, List<JobApplication> apps,
                                               Map<Integer, List<InterviewView>> interviewsByApplication,
                                               Map<Integer, MatchResult> matches, String zoneLabel) {
        StringBuilder sb = new StringBuilder("<div class=\"row between\" style=\"margin-bottom:24px\"><div><h1>Candidaturas")
                .append(current != null ? " - " + e(current.title()) : "").append("</h1><p class=\"muted small\">")
                .append(apps.size()).append(" candidatura(s) encontrada(s)</p></div><div class=\"row\">");
        if (jobs.size() > 1 && current != null) {
            sb.append("<form method=\"get\" action=\"/applications\" class=\"row\"><select name=\"jobId\" aria-label=\"Trocar de vaga\" style=\"width:auto\">");
            for (Job j : jobs) {
                sb.append("<option value=\"").append(j.id()).append("\"").append(j.id() == current.id() ? " selected" : "")
                        .append(">").append(e(j.title())).append(j.active() ? "" : " (encerrada)").append("</option>");
            }
            sb.append("</select><button class=\"btn secondary\" type=\"submit\">Ir</button></form>");
        }
        if (current != null) {
            sb.append(current.active()
                    ? postButton("/jobs/" + current.id() + "/close", "Encerrar vaga", "danger")
                    : postButton("/jobs/" + current.id() + "/reopen", "Reabrir vaga", "outline"));
        }
        sb.append("</div></div>");
        if (apps.isEmpty()) {
            sb.append(empty("💼", "Nenhuma candidatura encontrada",
                    current == null ? "Você ainda não publicou nenhuma vaga." : "Esta vaga ainda não recebeu candidaturas.",
                    "Publicar Nova Vaga", "/post-job"));
        }
        sb.append("<div class=\"stack\">");
        for (JobApplication ja : apps) {
            Application a = ja.app();
            sb.append("<article class=\"card\"><div class=\"row between\"><div><h2 style=\"font-size:1.1rem\">")
                    .append(e(ja.candidateName())).append("</h2><p class=\"subtle small\">Candidatou-se em ")
                    .append(Format.date(a.appliedAt())).append("</p></div><div class=\"row\">").append(scoreCircle(a.scoreOrZero()))
                    .append(Format.applicationBadge(a.status())).append("</div></div>")
                    .append(matches.containsKey(a.id()) ? skillBlock(matches.get(a.id())) : "")
                    .append("<div class=\"row\" style=\"margin-top:14px\">")
                    .append("<a class=\"btn secondary sm\" href=\"/resumes/").append(a.resumeId()).append("\">Currículo</a>")
                    .append(postButton("/chat/start", "Chat", "secondary sm", "job_id", String.valueOf(a.jobId()),
                            "candidate_id", String.valueOf(a.candidateId())));
            if (sva.db.Model.PENDING.equals(a.status())) {
                sb.append(postButton("/applications/" + a.id() + "/status", "Analisar", "outline sm", "status", "reviewed"))
                        .append(postButton("/applications/" + a.id() + "/status", "Recusar", "danger sm", "status", "rejected"));
            } else if ("reviewed".equals(a.status())) {
                sb.append(postButton("/applications/" + a.id() + "/status", "Aprovar", "sm", "status", "accepted"))
                        .append(postButton("/applications/" + a.id() + "/status", "Recusar", "danger sm", "status", "rejected"));
            }
            sb.append("</div>");
            List<InterviewView> ivs = interviewsByApplication.getOrDefault(a.id(), List.of());
            if (!ivs.isEmpty()) {
                sb.append("<ul class=\"list\" style=\"margin-top:14px\">");
                for (InterviewView iv : ivs) {
                    sb.append("<li><div><p class=\"small\">📅 ").append(Format.dateTime(iv.interview().scheduledAt()))
                            .append(iv.interview().location() != null && !iv.interview().location().isEmpty()
                                    ? " • " + e(iv.interview().location()) : "").append("</p></div><div class=\"row\">")
                            .append(Format.interviewBadge(iv.interview().status()));
                    if ("scheduled".equals(iv.interview().status())) {
                        sb.append(postButton("/interviews/" + iv.interview().id() + "/cancel", "Cancelar", "outline sm"));
                    }
                    sb.append("</div></li>");
                }
                sb.append("</ul>");
            }
            if ("reviewed".equals(a.status()) || "accepted".equals(a.status())) {
                sb.append("<details><summary>Agendar entrevista</summary><form method=\"post\" action=\"/interviews\">")
                        .append("<input type=\"hidden\" name=\"application_id\" value=\"").append(a.id()).append("\">")
                        .append("<div class=\"grid g2\">")
                        .append(field("Data e hora (" + e(zoneLabel) + ")", "scheduled_at_" + a.id(),
                                "<input type=\"datetime-local\" id=\"scheduled_at_" + a.id() + "\" name=\"scheduled_at\" required>", null))
                        .append(field("Local ou link", "location_" + a.id(),
                                "<input type=\"text\" id=\"location_" + a.id() + "\" name=\"location\" maxlength=\"500\" placeholder=\"Sala 3 ou link do Meet\">", null))
                        .append("</div>").append(field("Observações", "notes_" + a.id(),
                                "<textarea id=\"notes_" + a.id() + "\" name=\"notes\" rows=\"2\"></textarea>", null))
                        .append("<div style=\"margin-top:12px\"><button class=\"btn sm\" type=\"submit\">Agendar</button></div></form></details>");
            }
            sb.append("</article>");
        }
        return page(req, "Candidaturas", container(sb.append("</div>").toString()));
    }

    // ================================================================== chat

    public static String chat(Request req, List<ConversationView> convs, ConversationView current) {
        User user = req.user();
        StringBuilder sb = new StringBuilder("<div style=\"margin-bottom:20px\"><h1>Mensagens</h1>")
                .append("<p class=\"muted small\">Converse com candidatos e recrutadores</p></div><div class=\"chat\"><aside class=\"card\">");
        if (convs.isEmpty()) {
            sb.append("<p class=\"muted small\">Nenhuma conversa ainda.")
                    .append(user.isRecruiter() ? " Inicie uma pelo botão “Chat” na página de candidaturas." : "")
                    .append("</p>");
        }
        for (ConversationView c : convs) {
            sb.append("<a class=\"conv").append(current != null && current.id() == c.id() ? " active" : "")
                    .append("\" href=\"/chat/").append(c.id()).append("\"><div class=\"row between\"><strong>")
                    .append(e(c.otherName(user.id()))).append("</strong>")
                    .append(c.unread() > 0 ? "<span class=\"badge b-warning\">" + c.unread() + "</span>" : "")
                    .append("</div><div class=\"muted small\">").append(e(c.jobTitle())).append("</div>")
                    .append(c.lastMessage() != null ? "<div class=\"subtle small\">" + e(truncate(c.lastMessage(), 60)) + "</div>" : "")
                    .append("</a>");
        }
        sb.append("</aside><section class=\"card\">");
        if (current == null) {
            sb.append("<div class=\"empty\"><div class=\"big\">💬</div><p class=\"muted\">Selecione uma conversa</p></div>");
        } else {
            sb.append("<div style=\"margin-bottom:12px\"><h2>").append(e(current.otherName(user.id()))).append("</h2>")
                    .append("<p class=\"muted small\">").append(e(current.jobTitle())).append("</p></div>")
                    .append("<iframe class=\"msgframe\" src=\"/chat/").append(current.id()).append("/messages\" title=\"Mensagens\"></iframe>")
                    .append("<form method=\"post\" action=\"/chat/").append(current.id()).append("/send\" class=\"row\" style=\"margin-top:12px;flex-wrap:nowrap\">")
                    .append("<input type=\"text\" name=\"message\" maxlength=\"").append(ChatService.MAX_MESSAGE_LENGTH)
                    .append("\" placeholder=\"Digite sua mensagem\" autocomplete=\"off\" autofocus required>")
                    .append("<button class=\"btn\" type=\"submit\">Enviar</button></form>")
                    .append("<p class=\"hint\">As mensagens se atualizam automaticamente a cada 5 segundos.</p>");
        }
        return page(req, "Mensagens", container(sb.append("</section></div>").toString()));
    }

    /** Conteúdo do iframe do chat: recarrega sozinho (meta refresh) e abre já no fim da conversa. */
    public static String chatMessages(Request req, List<Message> msgs, int meId) {
        StringBuilder sb = new StringBuilder("<div style=\"height:100vh;overflow:auto;display:flex;flex-direction:column-reverse\">")
                .append("<div class=\"msgs\">");
        if (msgs.isEmpty()) {
            sb.append("<p class=\"muted small center\">Nenhuma mensagem ainda. Diga olá!</p>");
        }
        for (Message m : msgs) {
            sb.append("<div class=\"msg").append(m.senderId() == meId ? " me" : "").append("\">").append(e(m.message()))
                    .append("<span class=\"t\">").append(Format.dateTime(m.createdAt())).append("</span></div>");
        }
        sb.append("</div></div>");
        return "<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"><meta http-equiv=\"refresh\" content=\"5\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><link rel=\"stylesheet\" href=\"/static/style.css\">"
                + "<style>body{margin:0}</style></head><body class=\"frame\">" + sb + "</body></html>";
    }
}
