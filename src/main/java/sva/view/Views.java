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

/**
 * Todas as páginas HTML (renderizadas no servidor, sem JavaScript).
 *
 * <p>O visual vem de {@code static/style.css}. Aqui só se usam as classes do sistema de design
 * (sem {@code style=""} inline, exceto larguras/valores vindos de dados): páginas começam por
 * {@link #pageHead}, listas de cards usam {@code grid grid-cards uniform} e todo card segue a
 * anatomia {@code card-head → card-body → card-foot}.
 */
public final class Views {
    /** Máximo de habilidades em cards (mantém a altura uniforme); as telas de detalhe mostram todas. */
    private static final int MAX_SKILL_CHIPS = 4;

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
                .append("<meta name=\"theme-color\" content=\"#ffffff\">")
                .append("<title>").append(e(title)).append(" · SVA</title>")
                .append("<link rel=\"icon\" href=\"/favicon.ico\"><link rel=\"stylesheet\" href=\"/static/style.css\">")
                .append("<script src=\"/static/app.js\" defer></script>")
                .append(headExtra).append("</head><body>")
                .append("<a class=\"skip-link\" href=\"#main\">Pular para o conteúdo</a>");
        sb.append("<header class=\"nav\"><div class=\"nav-inner\"><a class=\"brand\" href=\"/\"><span class=\"dot\">S</span><span>SVA</span></a>")
                .append("<nav class=\"nav-links\" aria-label=\"Principal\">").append(navLink(req, "/jobs", "Vagas", ""));
        if (user != null) {
            long unread = req.unread();
            sb.append(navLink(req, "/dashboard", "Dashboard", ""))
                    .append(navLink(req, "/chat", "Mensagens", unread > 0 ? "<span class=\"badge b-warning\">" + unread + "</span>" : ""));
        }
        if (user == null) {
            sb.append(navLink(req, "/#como-funciona", "Como funciona", "")).append(navLink(req, "/#recrutadores", "Para recrutadores", ""));
        }
        sb.append("</nav>");
        if (user != null) {
            sb.append("<div class=\"nav-user\"><span class=\"chip-user\"><b aria-hidden=\"true\">").append(e(user.firstName().isEmpty() ? "?" : user.firstName().substring(0, 1)))
                    .append("</b><span>").append(e(user.firstName())).append("<small>").append(user.isRecruiter() ? "Recrutador" : "Candidato").append("</small></span></span><a class=\"profile-link small\" href=\"/profile\">Perfil</a>")
                    .append("<form class=\"inline\" method=\"post\" action=\"/logout\">")
                    .append("<button class=\"btn ghost sm\" type=\"submit\" aria-label=\"Sair\">Sair</button></form></div>");
        } else {
            sb.append("<div class=\"nav-user\"><a class=\"btn ghost sm\" href=\"/login\">Entrar</a>")
                    .append("<a class=\"btn sm\" href=\"/register\">Cadastrar</a></div>");
        }
        sb.append("</div></header>").append(flash(req)).append(body)
                .append("<footer class=\"site-footer\"><div class=\"site-footer-inner\"><span>SVA · Sua Vaga Aqui</span>")
                .append("<span class=\"subtle\">Vagas e candidaturas em um só lugar</span>")
                .append("<a href=\"https://github.com/adanwilliamdev/sva-platform\" rel=\"noopener\">Código no GitHub</a></div></footer></body></html>");
        return injectCsrf(sb.toString(), req);
    }

    /** Link do menu; marca a página atual com {@code aria-current} (o CSS destaca por esse atributo). */
    private static String navLink(Request req, String href, String label, String extra) {
        String path = req == null || req.path == null ? "" : req.path;
        boolean current = path.equals(href) || path.startsWith(href + "/");
        return "<a href=\"" + href + "\"" + (current ? " aria-current=\"page\"" : "") + ">" + icon(href.startsWith("/jobs") ? "briefcase" : href.startsWith("/dashboard") ? "chart" : href.startsWith("/chat") ? "chat" : "target")
                + "<span>" + label + "</span>" + extra + "</a>";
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
        return container("", inner);
    }

    /** {@code variant}: "" (padrão, 1120px), "medium" (800px, formulários e leitura) ou "narrow" (480px, login). */
    private static String container(String variant, String inner) {
        return "<main id=\"main\" class=\"container" + (variant.isEmpty() ? "" : " " + variant) + "\">" + inner + "</main>";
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
        return page(req, title, container("narrow", "<div class=\"card empty\"><div class=\"empty-code\">" + status + "</div>"
                + "<h1>" + e(title) + "</h1><p class=\"muted\">" + e(message) + "</p>"
                + "<a class=\"btn\" href=\"/\">Voltar ao início</a></div>"));
    }

    // ================================================================== componentes

    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("pin", "<path d=\"M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z\"/><circle cx=\"12\" cy=\"10\" r=\"3\"/>"),
            Map.entry("cash", "<rect x=\"2\" y=\"6\" width=\"20\" height=\"12\" rx=\"2\"/><circle cx=\"12\" cy=\"12\" r=\"2\"/><path d=\"M6 12h.01M18 12h.01\"/>"),
            Map.entry("calendar", "<rect x=\"3\" y=\"4\" width=\"18\" height=\"18\" rx=\"2\"/><path d=\"M16 2v4M8 2v4M3 10h18\"/>"),
            Map.entry("clip", "<path d=\"m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l8.57-8.57A4 4 0 1 1 18 8.84l-8.59 8.57a2 2 0 0 1-2.83-2.83l8.49-8.48\"/>"),
            Map.entry("check", "<path d=\"M20 6 9 17l-5-5\"/>"),
            Map.entry("x", "<path d=\"M18 6 6 18M6 6l12 12\"/>"),
            Map.entry("arrow-right", "<path d=\"M5 12h14M12 5l7 7-7 7\"/>"),
            Map.entry("arrow-left", "<path d=\"M19 12H5M12 19l-7-7 7-7\"/>"),
            Map.entry("briefcase", "<rect x=\"2\" y=\"7\" width=\"20\" height=\"14\" rx=\"2\"/><path d=\"M16 21V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v16\"/>"),
            Map.entry("file", "<path d=\"M14.5 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L14.5 2z\"/><path d=\"M14 2v6h6M16 13H8M16 17H8M10 9H8\"/>"),
            Map.entry("clipboard", "<rect x=\"8\" y=\"2\" width=\"8\" height=\"4\" rx=\"1\"/><path d=\"M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2M12 11h4M12 16h4M8 11h.01M8 16h.01\"/>"),
            Map.entry("chat", "<path d=\"M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z\"/>"),
            Map.entry("target", "<circle cx=\"12\" cy=\"12\" r=\"10\"/><circle cx=\"12\" cy=\"12\" r=\"6\"/><circle cx=\"12\" cy=\"12\" r=\"2\"/>"),
            Map.entry("chart", "<path d=\"M12 20V10M18 20V4M6 20v-4\"/>"),
            Map.entry("zap", "<path d=\"M13 2 3 14h9l-1 8 10-12h-9l1-8z\"/>"));

    /** Ícone SVG inline (traço herda {@code currentColor}); decorativo, escondido de leitores de tela. */
    private static String icon(String name) {
        return "<svg class=\"i\" viewBox=\"0 0 24 24\" aria-hidden=\"true\" focusable=\"false\">" + ICONS.getOrDefault(name, "") + "</svg>";
    }

    private static String metaItem(String icon, String text) {
        return "<span class=\"meta-item\">" + icon(icon) + "<span>" + e(text) + "</span></span>";
    }

    private static boolean has(String s) {
        return s != null && !s.isEmpty();
    }

    /** Cabeçalho de página: título (h1), subtítulo opcional (HTML já escapado) e ações à direita. */
    private static String pageHead(String title, String subtitleHtml, String actionsHtml) {
        return "<div class=\"page-head\"><div><h1>" + e(title) + "</h1>"
                + (subtitleHtml == null ? "" : "<p>" + subtitleHtml + "</p>") + "</div>"
                + (actionsHtml == null || actionsHtml.isEmpty() ? "" : "<div class=\"cluster\">" + actionsHtml + "</div>") + "</div>";
    }

    private static String backLink(String href, String label) {
        return "<a class=\"back-link\" href=\"" + e(href) + "\">" + icon("arrow-left") + e(label) + "</a>";
    }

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
        return "<div class=\"card stat " + tone + "\"><div class=\"stat-label\">" + e(label) + "</div><div class=\"stat-value\">"
                + e(value) + "</div>" + (sub == null ? "" : "<div class=\"stat-sub\">" + e(sub) + "</div>") + "</div>";
    }

    private static String scoreCircle(double score) {
        return scoreCircle(score, 56);
    }

    private static String scoreCircle(double score, int size) {
        double c = 2 * Math.PI * 22;
        double dash = Math.max(0, Math.min(100, score)) / 100 * c;
        return "<svg class=\"" + (Format.pct(score) >= 75 ? "high " : Format.pct(score) >= 50 ? "mid " : "low ") + "ring\" width=\"" + size + "\" height=\"" + size + "\" viewBox=\"0 0 56 56\" role=\"img\" aria-label=\"Compatibilidade "
                + Format.pct(score) + "%\"><circle class=\"ring-track\" cx=\"28\" cy=\"28\" r=\"22\"/>"
                + "<circle class=\"ring-bar\" cx=\"28\" cy=\"28\" r=\"22\" stroke-dasharray=\""
                + String.format(java.util.Locale.ROOT, "%.1f %.1f", dash, c)
                + "\" transform=\"rotate(-90 28 28)\"/><text class=\"ring-text\" x=\"28\" y=\"32\" text-anchor=\"middle\">"
                + Format.pct(score) + "%</text></svg>";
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
            sb.append("<li class=\"chip-more\">+").append(items.size() - max).append("</li>");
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

    /** Estado vazio: ocupa a largura toda quando está dentro de um grid. {@code icon} é o nome de um ícone. */
    private static String empty(String icon, String title, String description, String actionText, String actionHref) {
        return "<div class=\"card empty\"><span class=\"icon-box lg\">" + icon(icon) + "</span><h2>" + e(title)
                + "</h2><p class=\"muted\">" + e(description) + "</p>"
                + (actionText == null ? "" : "<a class=\"btn\" href=\"" + e(actionHref) + "\">" + e(actionText) + "</a>") + "</div>";
    }

    /** Linha de lista: texto à esquerda (título + subtítulo), indicadores/ações à direita. Valores já escapados. */
    private static String item(String titleHtml, String subHtml, String endHtml) {
        return "<li class=\"item\"><div class=\"item-main\"><span class=\"item-title\">" + titleHtml + "</span>"
                + (subHtml == null || subHtml.isEmpty() ? "" : "<span class=\"item-sub\">" + subHtml + "</span>") + "</div>"
                + (endHtml == null || endHtml.isEmpty() ? "" : "<div class=\"item-end\">" + endHtml + "</div>") + "</li>";
    }

    // ================================================================== home / auth

    public static String home(Request req, PlatformStats ps) {
        boolean logged = req.user() != null;
        String[][] stats = {{String.valueOf(ps.activeJobs()), "vagas ativas", "gold"},
                {String.valueOf(ps.candidates()), "candidatos", "green"},
                {String.valueOf(ps.recruiters()), "recrutadores", "terra"},
                {String.valueOf(ps.applications()), "candidaturas", "blue"}};
        String[][] features = {{"target", "Compatibilidade explicável", "Score por TF-IDF, similaridade de cosseno e habilidades, com o que casa e o que falta"},
                {"chart", "Ranking de candidatos", "Candidaturas ordenadas por compatibilidade, com filtro por status"},
                {"zap", "Processo completo", "Candidatura, análise, entrevista e chat no mesmo lugar"}};
        String[][] steps = {{"1", "Cadastre seu currículo", "Preencha os campos ou envie um PDF/DOCX; o texto é extraído automaticamente."},
                {"2", "Veja sua compatibilidade", "Antes de se candidatar, confira o score e as habilidades que faltam."},
                {"3", "Candidate-se e acompanhe", "Receba atualizações de status, entrevistas e mensagens do recrutador."}};
        StringBuilder sb = new StringBuilder("<section class=\"hero\"><div>")
                .append("<h1>Sua Vaga Aqui, <mark>com precisão</mark></h1>")
                .append("<p class=\"hero-lead\">Conectamos candidatos e recrutadores com um motor de matching que mostra o porquê de cada score.</p>");
        if (!logged) {
            sb.append("<div class=\"cluster center\"><a class=\"btn lg\" href=\"/register\">Começar Agora ").append(icon("arrow-right")).append("</a>")
                    .append("<a class=\"btn outline lg\" href=\"/jobs\">Ver vagas</a></div>");
        } else {
            sb.append("<div class=\"cluster center\"><a class=\"btn lg\" href=\"/dashboard\">Ir para o Dashboard</a></div>");
        }
        sb.append("</div><div class=\"sample\"><strong>Exemplo de análise</strong>"
                + "<p>Desenvolvedora com <mark>Java</mark>, <mark>SQL</mark> e <mark>Git</mark> em projetos web.</p>"
                + "<p>A vaga também pede <s>Docker</s>.</p><meter min=\"0\" max=\"100\" value=\"75\">75%</meter><p>3 de 4 habilidades encontradas (75%).</p></div>");
        sb.append("</section><section class=\"grid grid-stats uniform\" aria-label=\"Números da plataforma\">");
        for (String[] st : stats) {
            sb.append(stat(st[1], st[0], st[2], null));
        }
        sb.append("</section><div class=\"section-head\"><h2>Por que escolher o SVA?</h2>")
                .append("<p class=\"muted small\">Transparência no cálculo, do currículo à entrevista</p></div>")
                .append("<section class=\"grid grid-features uniform\">");
        for (String[] f : features) {
            sb.append("<div class=\"card feature\"><span class=\"icon-box\">").append(icon(f[0])).append("</span><h2>")
                    .append(e(f[1])).append("</h2><p class=\"muted small\">").append(e(f[2])).append("</p></div>");
        }
        sb.append("</section><div class=\"section-head\" id=\"como-funciona\"><h2>Como funciona</h2></div><ol class=\"grid grid-features uniform steps\">");
        for (String[] st : steps) {
            sb.append("<li class=\"card feature\"><span class=\"step-num\" aria-hidden=\"true\">").append(st[0]).append("</span><h3>")
                    .append(e(st[1])).append("</h3><p class=\"muted small\">").append(e(st[2])).append("</p></li>");
        }
        sb.append("</ol><section class=\"card\" id=\"recrutadores\"><h2>Para recrutadores</h2>")
                .append("<p class=\"muted\">Publique vagas e receba candidaturas ordenadas por compatibilidade.</p>")
                .append("<div><a class=\"btn\" href=\"/register\">Criar conta de recrutador</a></div></section>");
        return page(req, "Início", container(sb.toString()));
    }

    public static String login(Request req, String username, String error) {
        return page(req, "Entrar", container("narrow", "<div class=\"card\"><div class=\"auth-head\"><h1>Bem-vindo de volta</h1>"
                + "<p class=\"muted small\">Faça login para continuar</p></div>" + formError(error)
                + "<form class=\"form\" method=\"post\" action=\"/login\">"
                + field("Usuário", "username", input("text", "username", username, "Digite seu usuário", true)
                        .replace("<input ", "<input autocomplete=\"username\" autofocus "), null)
                + field("Senha", "password", input("password", "password", "", "Digite sua senha", true)
                        .replace("<input ", "<input autocomplete=\"current-password\" "), null)
                + "<button class=\"btn lg block\" type=\"submit\">Entrar</button></form>"
                + "<p class=\"auth-foot small\"><a href=\"/forgot-password\">Esqueci minha senha</a></p>"
                + "<p class=\"auth-foot muted small\">Não tem uma conta? <a href=\"/register\">Cadastre-se</a></p></div>"));
    }

    public static String forgotPassword(Request req) {
        return page(req, "Recuperar senha", container("narrow", "<div class=\"card\"><h1>Recuperar senha</h1>"
                + "<form class=\"form\" method=\"post\" action=\"/forgot-password\">"
                + field("E-mail da conta", "email", input("email", "email", "", "voce@exemplo.com", true), null)
                + "<button class=\"btn lg block\" type=\"submit\">Enviar link</button></form></div>"));
    }

    public static String resetPassword(Request req, String token) {
        return page(req, "Nova senha", container("narrow", "<div class=\"card\"><h1>Criar nova senha</h1>"
                + "<form class=\"form\" method=\"post\" action=\"/reset-password\">"
                + "<input type=\"hidden\" name=\"token\" value=\"" + e(token) + "\">"
                + field("Nova senha", "password", input("password", "password", "", "Mínimo de 6 caracteres", true), null)
                + "<button class=\"btn lg block\" type=\"submit\">Salvar senha</button></form></div>"));
    }

    public static String profile(Request req, User user) {
        return page(req, "Perfil", container("narrow", "<div class=\"card\"><h1>Meu perfil</h1><p><strong>" + e(user.fullName())
                + "</strong><br>" + e(user.email()) + "<br>Usuário: " + e(user.username()) + "</p></div>"
                + "<div class=\"card\"><h2>Excluir conta</h2><p class=\"small muted\">Apaga de forma definitiva seus dados, currículos, vagas, candidaturas e conversas"
                + (user.isRecruiter() ? ", inclusive as candidaturas recebidas nas suas vagas" : "") + ".</p>"
                + "<form class=\"form\" method=\"post\" action=\"/profile/delete\">"
                + field("Confirme sua senha", "password", input("password", "password", "", "Sua senha", true), null)
                + "<button class=\"btn danger block\" type=\"submit\">Excluir minha conta</button></form></div>"));
    }

    public static String register(Request req, Map<String, String> v, String error) {
        String type = v.getOrDefault("user_type", "candidate");
        String select = "<select id=\"user_type\" name=\"user_type\"><option value=\"candidate\""
                + ("candidate".equals(type) ? " selected" : "") + ">Candidato</option><option value=\"recruiter\""
                + ("recruiter".equals(type) ? " selected" : "") + ">Recrutador</option></select>";
        return page(req, "Cadastro", container("narrow", "<div class=\"card\"><div class=\"auth-head\"><h1>Crie sua conta</h1>"
                + "<p class=\"muted small\">Comece a usar o SVA agora</p></div>" + formError(error)
                + "<form class=\"form\" method=\"post\" action=\"/register\">"
                + field("Nome completo", "full_name", input("text", "full_name", v.get("full_name"), "Seu nome", true), null)
                + field("E-mail", "email", input("email", "email", v.get("email"), "voce@exemplo.com", true), null)
                + field("Usuário", "username", input("text", "username", v.get("username"), "Escolha um usuário", true), null)
                + field("Senha", "password", input("password", "password", "", "Mínimo de 6 caracteres", true), null)
                + field("Eu sou", "user_type", select, null)
                + "<button class=\"btn lg block\" type=\"submit\">Criar conta</button></form>"
                + "<p class=\"auth-foot muted small\">Já tem conta? <a href=\"/login\">Entrar</a></p></div>"));
    }

    // ================================================================== vagas

    public static String jobs(Request req, Page<Job> page, List<Resume> resumes, Set<Integer> appliedJobIds) {
        User user = req.user();
        boolean candidate = user != null && user.isCandidate();
        boolean filtered = !(page.q().isEmpty() && page.location().isEmpty());
        StringBuilder sb = new StringBuilder(pageHead("Vagas Disponíveis", "Encontre a oportunidade perfeita para você", null))
                .append("<form method=\"get\" action=\"/jobs\" class=\"card toolbar\" role=\"search\">")
                .append("<input type=\"text\" name=\"q\" value=\"").append(e(page.q())).append("\" placeholder=\"Cargo, empresa ou habilidade\" aria-label=\"Buscar\">")
                .append("<input type=\"text\" name=\"location\" value=\"").append(e(page.location())).append("\" placeholder=\"Local\" aria-label=\"Local\">")
                .append("<button class=\"btn\" type=\"submit\">Buscar</button>")
                .append(filtered ? "<a class=\"btn ghost\" href=\"/jobs\">Limpar</a>" : "")
                .append("</form><section class=\"stack\"><p class=\"result-count\">").append(page.total())
                .append(page.total() == 1 ? " vaga encontrada" : " vagas encontradas").append("</p><div class=\"grid grid-cards uniform\">");
        for (Job job : page.items()) {
            sb.append("<article class=\"card interactive\"><div class=\"card-head\"><span class=\"monogram\" aria-hidden=\"true\">")
                    .append(e(initial(job.company()))).append("</span><div class=\"card-heading\">")
                    .append("<h2 class=\"card-title clamp-2\"><a class=\"stretched\" href=\"/jobs/").append(job.id()).append("\" title=\"").append(e(job.title())).append("\">")
                    .append(e(job.title())).append("</a></h2><p class=\"card-sub clamp-1\">").append(e(job.company())).append("</p></div>")
                    .append(job.active() ? "<span class=\"badge b-success\">Ativa</span>" : "<span class=\"badge b-danger\">Encerrada</span>")
                    .append("</div><div class=\"card-body\"><div class=\"meta\">");
            if (has(job.location())) {
                sb.append(metaItem("pin", job.location()));
            }
            if (has(job.salaryRange())) {
                sb.append(metaItem("cash", job.salaryRange()));
            }
            sb.append(metaItem("calendar", Format.date(job.createdAt()))).append("</div>")
                    .append("<p class=\"muted small clamp-3\">").append(e(truncate(job.description(), 280))).append("</p>")
                    .append(chips(job.skillsRequired(), MAX_SKILL_CHIPS)).append("</div>");
            String details = "<a class=\"btn outline sm\" href=\"/jobs/" + job.id() + "\">Ver detalhes</a>";
            if (candidate) {
                if (appliedJobIds.contains(job.id())) {
                    sb.append("<div class=\"card-foot\">").append(details).append("<span class=\"btn secondary sm spacer\" aria-disabled=\"true\">")
                            .append(icon("check")).append("Candidatura enviada</span></div>");
                } else if (resumes.isEmpty()) {
                    sb.append("<div class=\"card-foot\">").append(details).append("<a class=\"btn sm spacer\" href=\"/resume\">Cadastrar Currículo</a></div>");
                } else {
                    sb.append("<form method=\"post\" action=\"/jobs/").append(job.id()).append("/apply\" class=\"card-foot\">")
                            .append("<select name=\"resume_id\" aria-label=\"Currículo\">");
                    for (Resume r : resumes) {
                        sb.append("<option value=\"").append(r.id()).append("\">").append(e(r.title())).append("</option>");
                    }
                    sb.append("</select>").append(details).append("<button class=\"btn sm spacer\" type=\"submit\">Candidatar-se</button></form>");
                }
            } else if (user != null && user.isRecruiter() && job.recruiterId() == user.id()) {
                sb.append("<div class=\"card-foot\">").append(details).append("<a class=\"btn secondary sm spacer\" href=\"/applications?jobId=")
                        .append(job.id()).append("\">Ver candidaturas</a></div>");
            } else {
                sb.append("<div class=\"card-foot\">").append(details).append("</div>");
            }
            sb.append("</article>");
        }
        if (page.items().isEmpty()) {
            sb.append(empty("briefcase", "Nenhuma vaga encontrada", !filtered
                    ? "Volte em breve para novas oportunidades!" : "Tente outros termos de busca.", null, null));
        }
        return page(req, "Vagas", container(sb.append("</div>").append(pager(page)).append("</section>").toString()));
    }

    private static String pager(Page<?> p) {
        if (p.pages() <= 1) {
            return "";
        }
        String base = "/jobs?q=" + urlEncode(p.q()) + "&location=" + urlEncode(p.location()) + "&page=";
        return "<nav class=\"pager\" aria-label=\"Paginação\">"
                + (p.hasPrev() ? "<a class=\"btn outline sm\" href=\"" + e(base + (p.page() - 1)) + "\">" + icon("arrow-left") + "Anterior</a>"
                        : "<span class=\"btn ghost sm\" aria-disabled=\"true\">" + icon("arrow-left") + "Anterior</span>")
                + "<span class=\"muted small\">Página " + p.page() + " de " + p.pages() + "</span>"
                + (p.hasNext() ? "<a class=\"btn outline sm\" href=\"" + e(base + (p.page() + 1)) + "\">Próxima" + icon("arrow-right") + "</a>"
                        : "<span class=\"btn ghost sm\" aria-disabled=\"true\">Próxima" + icon("arrow-right") + "</span>")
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
        sb.append("<div class=\"skills-note\"><p><span class=\"strong\">Habilidades:</span> ").append(m.breakdown().matchedSkills())
                .append(" de ").append(m.breakdown().totalSkills()).append(" exigidas</p><ul class=\"chips\">");
        for (String s : matched) {
            sb.append("<li><span class=\"badge b-success\">").append(icon("check")).append("&nbsp;").append(e(s)).append("</span></li>");
        }
        for (String s : missing) {
            sb.append("<li><span class=\"badge b-warning\">").append(icon("x")).append("&nbsp;").append(e(s)).append("</span></li>");
        }
        return sb.append("</ul></div>").toString();
    }

    /** Detalhe da vaga; para candidatos, mostra a prévia de compatibilidade do currículo escolhido. */
    public static String jobDetail(Request req, Job job, List<Resume> resumes, String appliedStatus,
                                   Integer selectedResumeId, MatchResult preview) {
        User user = req.user();
        StringBuilder sb = new StringBuilder(backLink("/jobs", "Todas as vagas"))
                .append("<div class=\"detail\"><article class=\"card\"><div class=\"card-head\"><div class=\"card-heading\"><h1>")
                .append(e(job.title())).append("</h1><p class=\"muted\">").append(e(job.company())).append("</p></div>")
                .append(job.active() ? "<span class=\"badge b-success\">Ativa</span>" : "<span class=\"badge b-danger\">Encerrada</span>")
                .append("</div><div class=\"meta\">");
        if (has(job.location())) {
            sb.append(metaItem("pin", job.location()));
        }
        if (has(job.salaryRange())) {
            sb.append(metaItem("cash", job.salaryRange()));
        }
        sb.append(metaItem("calendar", "Publicada em " + Format.date(job.createdAt()))).append("</div>")
                .append("<section class=\"section-block\"><h2>Descrição</h2><p class=\"prose\">").append(e(job.description())).append("</p></section>")
                .append(bulletSection("Requisitos", Lists.parse(job.requirements())));
        if (!Lists.parse(job.skillsRequired()).isEmpty()) {
            sb.append("<section class=\"section-block\"><h2>Habilidades</h2>").append(chips(job.skillsRequired(), 100)).append("</section>");
        }
        sb.append("</article><aside class=\"card sticky\" aria-label=\"Candidatura\">");
        if (user == null) {
            sb.append("<h2>Candidate-se</h2><p class=\"muted small\">Para se candidatar, <a href=\"/login\">entre</a> ou <a href=\"/register\">crie sua conta</a>.</p>")
                    .append("<div class=\"cluster\"><a class=\"btn\" href=\"/login\">Entrar</a><a class=\"btn outline\" href=\"/register\">Criar conta</a></div>");
        } else if (user.isRecruiter()) {
            sb.append(job.recruiterId() == user.id()
                    ? "<h2>Candidaturas</h2><a class=\"btn\" href=\"/applications?jobId=" + job.id() + "\">Ver candidaturas desta vaga</a>"
                    + "<a class=\"btn outline\" href=\"/jobs/" + job.id() + "/edit\">Editar vaga</a>"
                    : "<p class=\"muted\">Você está logado como recrutador.</p>");
        } else if (appliedStatus != null) {
            sb.append("<h2>Sua candidatura</h2><div class=\"cluster between\"><p class=\"strong\">Você já se candidatou a esta vaga.</p>")
                    .append(Format.applicationBadge(appliedStatus)).append("</div>")
                    .append("<a href=\"/applications\">Ver minhas candidaturas ").append(icon("arrow-right")).append("</a>");
        } else if (!job.active()) {
            sb.append("<p class=\"muted\">Esta vaga não está mais recebendo candidaturas.</p>");
        } else if (resumes.isEmpty()) {
            sb.append("<h2>Candidate-se</h2><p class=\"muted small\">Cadastre um currículo para ver sua compatibilidade e se candidatar.</p>")
                    .append("<a class=\"btn\" href=\"/resume\">Cadastrar Currículo</a>");
        } else {
            sb.append("<h2>Sua compatibilidade</h2><form method=\"get\" action=\"/jobs/").append(job.id()).append("\" class=\"form\">")
                    .append("<div class=\"field\"><label for=\"resume_id\">Currículo</label><select id=\"resume_id\" name=\"resume_id\">");
            for (Resume r : resumes) {
                sb.append("<option value=\"").append(r.id()).append("\"").append(selectedResumeId != null && selectedResumeId == r.id() ? " selected" : "")
                        .append(">").append(e(r.title())).append("</option>");
            }
            sb.append("</select></div><button class=\"btn secondary\" type=\"submit\">Calcular</button></form>");
            if (preview != null && selectedResumeId != null) {
                sb.append("<div class=\"compat\">").append(scoreCircle(preview.score(), 72))
                        .append("<div><p>").append(e(preview.feedback())).append("</p>").append(skillBlock(preview)).append("</div></div>")
                        .append("<form method=\"post\" action=\"/jobs/").append(job.id()).append("/apply\" class=\"form\">")
                        .append("<input type=\"hidden\" name=\"resume_id\" value=\"").append(selectedResumeId).append("\">")
                        .append("<button class=\"btn block\" type=\"submit\">Candidatar-se com este currículo</button></form>");
            }
        }
        sb.append("</aside></div>");
        return page(req, job.title(), container(sb.toString()));
    }

    private static String initial(String s) {
        return s == null || s.isBlank() ? "?" : s.strip().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max).stripTrailing() + "…";
    }

    public static Map<String, String> jobValues(Job j) {
        Map<String, String> m = new java.util.HashMap<>();
        m.put("title", j.title());
        m.put("company", j.company());
        m.put("location", j.location() == null ? "" : j.location());
        m.put("salary_range", j.salaryRange() == null ? "" : j.salaryRange());
        m.put("description", j.description());
        m.put("requirements", String.join("\n", Lists.parse(j.requirements())));
        m.put("skills_required", String.join(", ", Lists.parse(j.skillsRequired())));
        return m;
    }

    public static String postJob(Request req, Map<String, String> v, String error) {
        return page(req, "Publicar vaga", container("medium",
                pageHead("Publicar Nova Vaga", "Descreva a oportunidade para atrair os melhores candidatos", null)
                + jobForm("/post-job", "Publicar vaga", "/dashboard", v, error)));
    }

    public static String editJob(Request req, Job job, Map<String, String> v, String error) {
        return page(req, "Editar vaga", container("medium", backLink("/jobs/" + job.id(), "Voltar à vaga")
                + pageHead("Editar vaga", "Atualize as informações; os scores já calculados não mudam", null)
                + jobForm("/jobs/" + job.id() + "/edit", "Salvar alterações", "/jobs/" + job.id(), v, error)));
    }

    private static String jobForm(String action, String submit, String cancel, Map<String, String> v, String error) {
        return "<div class=\"card\">" + formError(error) + "<form class=\"form\" method=\"post\" action=\"" + e(action) + "\">"
                + field("Título", "title", input("text", "title", v.get("title"), "Ex.: Desenvolvedor Java Pleno", true), null)
                + field("Empresa", "company", input("text", "company", v.get("company"), "Nome da empresa", true), null)
                + "<div class=\"grid grid-fields\">"
                + field("Local", "location", input("text", "location", v.get("location"), "Remoto, São Paulo…", false), null)
                + field("Faixa salarial", "salary_range", input("text", "salary_range", v.get("salary_range"), "R$ 8.000 - R$ 12.000", false), null)
                + "</div>" + field("Descrição", "description", textarea("description", v.get("description"), 6, true), null)
                + field("Requisitos (um por linha)", "requirements", textarea("requirements", v.get("requirements"), 4, false), null)
                + field("Habilidades (separadas por vírgula)", "skills_required",
                        input("text", "skills_required", v.get("skills_required"), "Java, Spring Boot, SQL, Docker", false),
                        "Usadas no cálculo de compatibilidade com os currículos.")
                + "<div class=\"form-actions\"><button class=\"btn\" type=\"submit\">" + e(submit) + "</button>"
                + "<a class=\"btn outline\" href=\"" + e(cancel) + "\">Cancelar</a></div></form></div>";
    }

    // ================================================================== currículos

    public static String resumes(Request req, List<Resume> list, Map<String, String> v, String error) {
        StringBuilder sb = new StringBuilder(pageHead("Meus Currículos", "Mantenha seus dados atualizados para melhores resultados", null))
                .append("<div class=\"split\"><section class=\"card sticky\"><h2>Novo currículo</h2>").append(formError(error))
                .append("<form class=\"form\" method=\"post\" action=\"/resume\" enctype=\"multipart/form-data\">")
                .append(field("Título", "title", input("text", "title", v.get("title"), "Ex.: Desenvolvedor Backend", true), null))
                .append(field("Habilidades (separadas por vírgula)", "skills", input("text", "skills", v.get("skills"), "Python, React, SQL, Git", false), null))
                .append(field("Experiência (uma por linha)", "experience", textarea("experience", v.get("experience"), 4, false), null))
                .append(field("Formação (uma por linha)", "education", textarea("education", v.get("education"), 3, false), null))
                .append(field("Arquivo (PDF ou DOCX)", "file", "<input type=\"file\" id=\"file\" name=\"file\" accept=\".pdf,.docx\">",
                        "O texto do arquivo é extraído e usado no cálculo de compatibilidade."))
                .append("<div class=\"form-actions\"><button class=\"btn\" type=\"submit\">Salvar currículo</button></div></form></section>")
                .append("<section class=\"stack\"><div class=\"cluster between\"><h2>Seus currículos</h2><span class=\"muted small\">")
                .append(list.size()).append("</span></div><div class=\"grid grid-cards sm uniform\">");
        for (Resume r : list) {
            sb.append("<article class=\"card\"><div class=\"card-head\"><div class=\"card-heading\"><h3 class=\"card-title clamp-2\">")
                    .append(e(r.title())).append("</h3><div class=\"meta\">").append(metaItem("calendar", "Criado em " + Format.date(r.createdAt())));
            if (r.fileName() != null) {
                sb.append(metaItem("clip", r.fileName()));
            }
            sb.append("</div></div></div><div class=\"card-body\">").append(chips(r.skills(), MAX_SKILL_CHIPS)).append("</div>")
                    .append("<div class=\"card-foot\"><a class=\"btn secondary sm\" href=\"/resumes/").append(r.id()).append("\">Ver</a>")
                    .append("<span class=\"spacer\">").append(postButton("/resume/" + r.id() + "/delete", "Excluir", "danger sm")).append("</span></div></article>");
        }
        if (list.isEmpty()) {
            sb.append(empty("file", "Nenhum currículo ainda", "Cadastre seu primeiro currículo ao lado.", null, null));
        }
        return page(req, "Currículos", container(sb.append("</div></section></div>").toString()));
    }

    public static String resumeDetail(Request req, Resume r, String ownerName) {
        String back = req.user() != null && req.user().isRecruiter() ? "/applications" : "/resume";
        StringBuilder sb = new StringBuilder(backLink(back, "Voltar"))
                .append("<article class=\"card\"><div class=\"card-head\"><div class=\"card-heading\"><h1>").append(e(r.title())).append("</h1>")
                .append("<div class=\"meta\">");
        if (has(ownerName)) {
            sb.append(metaItem("file", ownerName));
        }
        sb.append(metaItem("calendar", "Criado em " + Format.date(r.createdAt())));
        if (r.fileName() != null) {
            sb.append(metaItem("clip", r.fileName()));
            sb.append("<a class=\"btn outline sm\" href=\"/resumes/").append(r.id()).append("/file\">Baixar arquivo</a>");
        }
        sb.append("</div></div></div>");
        List<String> skills = Lists.parse(r.skills());
        if (!skills.isEmpty()) {
            sb.append("<section class=\"section-block\"><h2>Habilidades</h2>").append(chips(r.skills(), 100)).append("</section>");
        }
        sb.append(bulletSection("Experiência", Lists.parse(r.experience()))).append(bulletSection("Formação", Lists.parse(r.education())));
        if (r.rawText() != null && !r.rawText().isBlank()) {
            sb.append("<section class=\"section-block\"><h2>Texto do currículo</h2><pre class=\"text\">")
                    .append(e(truncate(r.rawText(), 6000))).append("</pre></section>");
        }
        return page(req, r.title(), container("medium", sb.append("</article>").toString()));
    }

    private static String bulletSection(String title, List<String> items) {
        if (items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<section class=\"section-block\"><h2>" + e(title) + "</h2><ul class=\"bullets\">");
        for (String i : items) {
            sb.append("<li>").append(e(i)).append("</li>");
        }
        return sb.append("</ul></section>").toString();
    }

    // ================================================================== dashboards

    public static String candidateDashboard(Request req, List<Resume> resumes, List<MyApplication> apps,
                                            List<InterviewView> interviews) {
        User user = req.user();
        double avg = apps.isEmpty() ? 0 : apps.stream().mapToDouble(a -> a.app().scoreOrZero()).average().orElse(0);
        double best = apps.stream().mapToDouble(a -> a.app().scoreOrZero()).max().orElse(0);
        List<InterviewView> upcoming = interviews.stream().filter(i -> "scheduled".equals(i.interview().status()))
                .sorted(java.util.Comparator.comparing(i -> i.interview().scheduledAt())).toList();
        StringBuilder sb = new StringBuilder(pageHead("Olá, " + user.firstName(),
                "Acompanhe suas candidaturas · " + Format.date(java.time.Instant.now()),
                "<a class=\"btn\" href=\"/jobs\">Buscar Vagas</a><a class=\"btn outline\" href=\"/resume\">Atualizar Currículo</a>"))
                .append("<section class=\"grid grid-stats uniform\" aria-label=\"Resumo\">")
                .append(stat("Currículos", resumes.size(), "gold", null)).append(stat("Candidaturas", apps.size(), "green", null))
                .append(stat("Score Médio", Format.pct(avg) + "%", "terra", null))
                .append(stat("Melhor Score", Format.pct(best) + "%", "blue", null)).append("</section><div class=\"grid grid-panels\">");
        if (!upcoming.isEmpty()) {
            sb.append("<section class=\"card\"><div class=\"card-head\"><div class=\"card-heading\"><h2 class=\"card-title\">Próximas Entrevistas</h2></div></div>")
                    .append("<ul class=\"list card-body\">");
            for (InterviewView iv : upcoming) {
                Interview i = iv.interview();
                sb.append(item(e(iv.jobTitle() != null ? iv.jobTitle() : "Vaga #" + i.jobId()),
                        e(Format.dateTime(i.scheduledAt())) + (has(i.location()) ? " • " + e(i.location()) : ""),
                        Format.interviewBadge(i.status())));
            }
            sb.append("</ul></section>");
        }
        if (apps.isEmpty()) {
            sb.append(empty("clipboard", "Nenhuma candidatura ainda", "Comece a buscar vagas agora!", "Buscar Vagas", "/jobs"));
        } else {
            sb.append("<section class=\"card\"><div class=\"card-head\"><div class=\"card-heading\"><h2 class=\"card-title\">Últimas Candidaturas</h2>")
                    .append("<p class=\"card-sub\">Suas candidaturas mais recentes</p></div>")
                    .append("<a class=\"small nowrap\" href=\"/applications\">Ver todas ").append(icon("arrow-right")).append("</a></div>")
                    .append("<ul class=\"list card-body\">");
            List<MyApplication> latest = new java.util.ArrayList<>(apps);
            java.util.Collections.reverse(latest);
            for (MyApplication a : latest.stream().limit(5).toList()) {
                sb.append(item(e(a.jobTitle()), e(Format.date(a.app().appliedAt())),
                        Format.score(a.app().scoreOrZero()) + Format.applicationBadge(a.app().status())));
            }
            sb.append("</ul></section>");
        }
        return page(req, "Dashboard", container(sb.append("</div>").toString()));
    }

    public static String recruiterDashboard(Request req, RecruiterAnalytics a, List<InterviewView> interviews) {
        User user = req.user();
        StringBuilder sb = new StringBuilder(pageHead("Olá, " + user.firstName(), "Visão geral do seu processo seletivo",
                "<a class=\"btn\" href=\"/post-job\">Publicar Vaga</a><a class=\"btn outline\" href=\"/applications\">Candidaturas</a>"))
                .append("<section class=\"grid grid-stats uniform\" aria-label=\"Resumo\">")
                .append(stat("Vagas", a.totalJobs(), "gold", a.activeJobs() + " ativas"))
                .append(stat("Candidaturas", a.totalApplications(), "green", "total recebidas"))
                .append(stat("Aprovação", Format.pct(a.approvalRate()) + "%", "terra", "dos candidatos"))
                .append(stat("Score Médio", Format.pct(a.avgScore()) + "%", "blue", "dos candidatos")).append("</section>")
                .append("<div class=\"grid grid-panels\"><section class=\"card\"><h2 class=\"card-title\">Candidaturas por Período</h2>")
                .append("<div class=\"card-body center-y\">").append(trendChart(a.trend7d())).append("</div></section>")
                .append("<section class=\"card\"><h2 class=\"card-title\">Distribuição de Status</h2><div class=\"card-body center-y\">")
                .append(statusChart(a.status())).append("</div></section></div>");

        sb.append("<div class=\"grid grid-panels\"><section class=\"card\"><h2 class=\"card-title\">Top 3 Vagas</h2>");
        if (a.topJobs().isEmpty()) {
            sb.append("<p class=\"muted small\">Você ainda não publicou vagas.</p>");
        } else {
            sb.append("<ul class=\"list card-body\">");
            for (JobSummary j : a.topJobs().stream().limit(3).toList()) {
                sb.append(item(e(j.title()), e(j.company()) + " · " + j.applications() + " candidatura(s)",
                        Format.score(j.avgScore())
                                + "<a class=\"btn secondary sm\" href=\"/applications?jobId=" + j.jobId() + "\">Ver</a>"));
            }
            sb.append("</ul>");
        }
        sb.append("</section><section class=\"card\"><h2 class=\"card-title\">Melhores Candidatos</h2>");
        if (a.topCandidates().isEmpty()) {
            sb.append("<p class=\"muted small\">Nenhuma candidatura recebida ainda.</p>");
        } else {
            sb.append("<ul class=\"list card-body\">");
            for (TopCandidate c : a.topCandidates()) {
                sb.append(item(e(c.candidateName()), e(c.jobTitle()),
                        Format.score(c.score()) + Format.applicationBadge(c.status())));
            }
            sb.append("</ul>");
        }
        sb.append("</section></div>");

        List<InterviewView> upcoming = interviews.stream().filter(i -> "scheduled".equals(i.interview().status()))
                .sorted(java.util.Comparator.comparing(i -> i.interview().scheduledAt())).toList();
        if (!upcoming.isEmpty()) {
            sb.append("<section class=\"card\"><h2 class=\"card-title\">Próximas Entrevistas</h2><ul class=\"list\">");
            for (InterviewView iv : upcoming) {
                sb.append(item("<span class=\"strong\">" + e(iv.candidateName()) + "</span> — " + e(iv.jobTitle()),
                        e(Format.dateTime(iv.interview().scheduledAt())) + (has(iv.interview().location()) ? " • " + e(iv.interview().location()) : ""),
                        Format.interviewBadge(iv.interview().status())
                                + postButton("/interviews/" + iv.interview().id() + "/complete", "Realizada", "secondary sm")
                                + postButton("/interviews/" + iv.interview().id() + "/cancel", "Cancelar", "outline sm")));
            }
            sb.append("</ul></section>");
        }
        return page(req, "Dashboard", container(sb.toString()));
    }

    private static String trendChart(List<TrendPoint> trend) {
        int max = Math.max(1, trend.stream().mapToInt(TrendPoint::count).max().orElse(1));
        // viewBox ≈ largura real do card (~400px) para o texto do SVG não ser reduzido
        StringBuilder sb = new StringBuilder("<svg class=\"chart\" viewBox=\"0 0 420 200\" role=\"img\" aria-label=\"Candidaturas nos últimos 7 dias\">")
                .append("<line class=\"axis\" x1=\"6\" y1=\"164\" x2=\"414\" y2=\"164\"/>");
        for (int i = 0; i < trend.size(); i++) {
            TrendPoint p = trend.get(i);
            double h = (double) p.count() / max * 124;
            int x = 12 + i * 58;
            sb.append("<rect class=\"bar").append(p.count() == 0 ? " zero" : "").append("\" x=\"").append(x).append("\" y=\"")
                    .append(String.format(java.util.Locale.ROOT, "%.1f", 164 - h))
                    .append("\" width=\"38\" height=\"").append(String.format(java.util.Locale.ROOT, "%.1f", h)).append("\" rx=\"3\"/>")
                    .append("<text class=\"val\" x=\"").append(x + 19).append("\" y=\"").append(String.format(java.util.Locale.ROOT, "%.1f", 157 - h))
                    .append("\" text-anchor=\"middle\">").append(p.count()).append("</text>")
                    .append("<text class=\"lbl\" x=\"").append(x + 19).append("\" y=\"186\" text-anchor=\"middle\">")
                    .append(e(p.date().substring(8) + "/" + p.date().substring(5, 7))).append("</text>");
        }
        return sb.append("</svg>").toString();
    }

    private static String statusChart(StatusBreakdown s) {
        int total = s.pending() + s.reviewed() + s.accepted() + s.rejected();
        if (total == 0) {
            return "<p class=\"muted center\">Nenhuma candidatura com status definido</p>";
        }
        Object[][] rows = {{"Pendente", s.pending(), "pending", "#e0a100"}, {"Em análise", s.reviewed(), "reviewed", "#2b3fd6"},
                {"Aprovado", s.accepted(), "accepted", "#13795b"}, {"Recusado", s.rejected(), "rejected", "#c4342a"}};
        StringBuilder bar = new StringBuilder("<div class=\"bar-track\" role=\"img\" aria-label=\"Distribuição de status\">");
        StringBuilder legend = new StringBuilder("<ul class=\"legend\">");
        for (Object[] r : rows) {
            int n = (Integer) r[1];
            if (n == 0) {
                continue;
            }
            bar.append("<div class=\"seg-").append(r[2]).append("\" style=\"width:")
                    .append(String.format(java.util.Locale.ROOT, "%.2f", n * 100.0 / total)).append("%\"></div>");
            legend.append("<li><i class=\"seg-").append(r[2]).append("\"></i>").append(e(r[0])).append(": ").append(n)
                    .append(" (").append(Math.round(n * 100.0 / total)).append("%)</li>");
        }
        return bar.append("</div>").append(legend).append("</ul>").toString();
    }

    // ================================================================== candidaturas

    public static String candidateApplications(Request req, List<MyApplication> apps, java.util.Set<Integer> interviewing) {
        StringBuilder sb = new StringBuilder(pageHead("Minhas Candidaturas", apps.size() + " candidatura(s)", null))
                .append("<div class=\"grid grid-cards uniform\">");
        List<MyApplication> ordered = new java.util.ArrayList<>(apps);
        java.util.Collections.reverse(ordered);
        for (MyApplication m : ordered) {
            sb.append("<article class=\"card\"><div class=\"card-head\"><div class=\"card-heading\"><h2 class=\"card-title clamp-2\">")
                    .append(e(m.jobTitle())).append("</h2><p class=\"card-sub clamp-1\">").append(e(m.jobCompany()))
                    .append(has(m.jobLocation()) ? " · " + e(m.jobLocation()) : "").append("</p></div>")
                    .append(scoreCircle(m.app().scoreOrZero())).append("</div><div class=\"card-body\"><div>")
                    .append(interviewing.contains(m.app().id()) && ("pending".equals(m.app().status()) || "reviewed".equals(m.app().status()))
                            ? "<span class=\"badge b-interview\">Entrevista</span>" : Format.applicationBadge(m.app().status())).append("</div><div class=\"meta\">")
                    .append(metaItem("calendar", "Enviada em " + Format.date(m.app().appliedAt()))).append("</div></div><div class=\"card-foot\">");
            if (!"accepted".equals(m.app().status())) {
                sb.append(postButton("/applications/" + m.app().id() + "/withdraw", "Retirar", "outline sm"));
            }
            sb.append("<a class=\"btn secondary sm spacer\" href=\"/jobs/").append(m.app().jobId()).append("\">Ver vaga</a></div></article>");
        }
        if (apps.isEmpty()) {
            sb.append(empty("clipboard", "Nenhuma candidatura ainda", "Comece a buscar vagas agora!", "Buscar Vagas", "/jobs"));
        }
        return page(req, "Candidaturas", container(sb.append("</div>").toString()));
    }

    public static String recruiterApplications(Request req, List<Job> jobs, Job current, List<JobApplication> apps,
                                               List<JobApplication> all, String statusFilter,
                                               Map<Integer, List<InterviewView>> interviewsByApplication,
                                               Map<Integer, MatchResult> matches, String zoneLabel) {
        StringBuilder actions = new StringBuilder();
        if (jobs.size() > 1 && current != null) {
            actions.append("<form method=\"get\" action=\"/applications\" class=\"cluster tight nowrap\"><select name=\"jobId\" aria-label=\"Trocar de vaga\">");
            for (Job j : jobs) {
                actions.append("<option value=\"").append(j.id()).append("\"").append(j.id() == current.id() ? " selected" : "")
                        .append(">").append(e(j.title())).append(j.active() ? "" : " (encerrada)").append("</option>");
            }
            actions.append("</select><button class=\"btn secondary\" type=\"submit\">Ir</button></form>");
        }
        if (current != null) {
            actions.append(current.active()
                    ? postButton("/jobs/" + current.id() + "/close", "Encerrar vaga", "danger")
                    : postButton("/jobs/" + current.id() + "/reopen", "Reabrir vaga", "outline"));
        }
        StringBuilder sb = new StringBuilder(pageHead("Candidaturas" + (current != null ? " - " + current.title() : ""),
                apps.size() + " candidatura(s) encontrada(s) · ordenadas por compatibilidade", actions.toString()));
        if (current != null && !all.isEmpty()) {
            sb.append(statusTabs(current.id(), all, statusFilter, interviewsByApplication.entrySet().stream().filter(x -> x.getValue().stream().anyMatch(iv -> "scheduled".equals(iv.interview().status()))).map(java.util.Map.Entry::getKey).collect(java.util.stream.Collectors.toSet())));
        }
        if (apps.isEmpty()) {
            sb.append(empty("briefcase", "Nenhuma candidatura encontrada",
                    current == null ? "Você ainda não publicou nenhuma vaga." : "Esta vaga ainda não recebeu candidaturas.",
                    "Publicar Nova Vaga", "/post-job"));
        }
        sb.append("<div class=\"stack\">");
        for (JobApplication ja : apps) {
            Application a = ja.app();
            sb.append("<article class=\"card\"><div class=\"card-head\"><div class=\"card-heading\"><h2 class=\"card-title\">")
                    .append(e(ja.candidateName())).append("</h2><p class=\"card-sub\">Candidatou-se em ")
                    .append(Format.date(a.appliedAt())).append("</p></div><div class=\"cluster nowrap\">").append(scoreCircle(a.scoreOrZero()))
                    .append(interviewsByApplication.getOrDefault(a.id(), List.of()).stream().anyMatch(iv -> "scheduled".equals(iv.interview().status()))
                            && !"rejected".equals(a.status()) && !"accepted".equals(a.status())
                            ? "<span class=\"badge b-interview\">Entrevista</span>" : Format.applicationBadge(a.status())).append("</div></div>");
            List<InterviewView> ivs = interviewsByApplication.getOrDefault(a.id(), List.of());
            boolean canSchedule = "reviewed".equals(a.status()) || "accepted".equals(a.status());
            if (matches.containsKey(a.id()) || !ivs.isEmpty() || canSchedule) {
                sb.append("<div class=\"card-body\">").append(matches.containsKey(a.id()) ? skillBlock(matches.get(a.id())) : "");
                if (!ivs.isEmpty()) {
                    sb.append("<ul class=\"list\">");
                    for (InterviewView iv : ivs) {
                        String end = Format.interviewBadge(iv.interview().status());
                        if ("scheduled".equals(iv.interview().status())) {
                            end += postButton("/interviews/" + iv.interview().id() + "/complete", "Realizada", "secondary sm")
                                    + postButton("/interviews/" + iv.interview().id() + "/cancel", "Cancelar", "outline sm");
                        }
                        sb.append(item("<span class=\"meta-item\">" + icon("calendar") + "<span>" + e(Format.dateTime(iv.interview().scheduledAt())) + "</span></span>",
                                has(iv.interview().location()) ? e(iv.interview().location()) : null, end));
                    }
                    sb.append("</ul>");
                }
                if (canSchedule && ivs.stream().noneMatch(iv -> "scheduled".equals(iv.interview().status()))) {
                    sb.append("<details class=\"disclosure\"><summary>Agendar entrevista</summary><form class=\"form\" method=\"post\" action=\"/interviews\">")
                            .append("<input type=\"hidden\" name=\"application_id\" value=\"").append(a.id()).append("\">")
                            .append("<div class=\"grid grid-fields\">")
                            .append(field("Data e hora (" + e(zoneLabel) + ")", "scheduled_at_" + a.id(),
                                    "<input type=\"datetime-local\" id=\"scheduled_at_" + a.id() + "\" name=\"scheduled_at\" required>", null))
                            .append(field("Local ou link", "location_" + a.id(),
                                    "<input type=\"text\" id=\"location_" + a.id() + "\" name=\"location\" maxlength=\"500\" placeholder=\"Sala 3 ou link do Meet\">", null))
                            .append("</div>").append(field("Observações", "notes_" + a.id(),
                                    "<textarea id=\"notes_" + a.id() + "\" name=\"notes\" rows=\"2\"></textarea>", null))
                            .append("<div class=\"form-actions\"><button class=\"btn sm\" type=\"submit\">Agendar</button></div></form></details>");
                }
                sb.append("</div>");
            }
            sb.append("<div class=\"card-foot\"><a class=\"btn secondary sm\" href=\"/resumes/").append(a.resumeId()).append("\">Currículo</a>")
                    .append(postButton("/chat/start", "Chat", "secondary sm", "job_id", String.valueOf(a.jobId()),
                            "candidate_id", String.valueOf(a.candidateId())));
            if (sva.db.Model.PENDING.equals(a.status())) {
                sb.append("<div class=\"cluster tight spacer\">")
                        .append(postButton("/applications/" + a.id() + "/status", "Analisar", "outline sm", "status", "reviewed"))
                        .append(postButton("/applications/" + a.id() + "/status", "Recusar", "danger sm", "status", "rejected")).append("</div>");
            } else if ("reviewed".equals(a.status())) {
                sb.append("<div class=\"cluster tight spacer\">")
                        .append(postButton("/applications/" + a.id() + "/status", "Aprovar", "sm", "status", "accepted"))
                        .append(postButton("/applications/" + a.id() + "/status", "Recusar", "danger sm", "status", "rejected")).append("</div>");
            }
            sb.append("</div></article>");
        }
        return page(req, "Candidaturas", container(sb.append("</div>").toString()));
    }

    private static String statusTabs(int jobId, List<JobApplication> all, String active, java.util.Set<Integer> interviewing) {
        String[][] tabs = {{"", "Todas"}, {"pending", "Pendentes"}, {"reviewed", "Em análise"}, {"interview", "Entrevista"}, {"accepted", "Aprovadas"}, {"rejected", "Recusadas"}};
        StringBuilder sb = new StringBuilder("<nav class=\"tabs\" aria-label=\"Filtrar por status\">");
        for (String[] t : tabs) {
            long n = t[0].isEmpty() ? all.size() : all.stream().filter(a -> t[0].equals("interview") ? interviewing.contains(a.app().id()) : a.app().status().equals(t[0])).count();
            sb.append("<a class=\"tab\" href=\"/applications?jobId=").append(jobId).append(t[0].isEmpty() ? "" : "&amp;status=" + t[0]).append("\"")
                    .append(t[0].equals(active) ? " aria-current=\"true\"" : "").append(">").append(t[1])
                    .append(" <span class=\"tab-count\">").append(n).append("</span></a>");
        }
        return sb.append("</nav>").toString();
    }

    // ================================================================== chat

    public static String chat(Request req, List<ConversationView> convs, ConversationView current) {
        User user = req.user();
        StringBuilder sb = new StringBuilder(pageHead("Mensagens", "Converse com candidatos e recrutadores", null))
                .append("<div class=\"chat\"><aside class=\"card chat-list\" aria-label=\"Conversas\">");
        if (convs.isEmpty()) {
            sb.append("<p><a class=\"btn sm\" href=\"").append(user.isRecruiter() ? "/applications\">Ver candidaturas" : "/jobs\">Ver vagas").append("</a></p>");
            sb.append("<p class=\"muted small\">Nenhuma conversa ainda.")
                    .append(user.isRecruiter() ? " Inicie uma pelo botão “Chat” na página de candidaturas." : "")
                    .append("</p>");
        }
        for (ConversationView c : convs) {
            sb.append("<a class=\"conv").append(current != null && current.id() == c.id() ? " active" : "")
                    .append("\" href=\"/chat/").append(c.id()).append("\"><span class=\"cluster between nowrap tight\"><strong class=\"clamp-1\">")
                    .append(e(c.otherName(user.id()))).append("</strong>")
                    .append(c.unread() > 0 ? "<span class=\"badge b-warning\">" + c.unread() + "</span>" : "")
                    .append("</span><span class=\"badge b-info conv-job\">").append(e(c.jobTitle())).append("</span>")
                    .append(c.lastMessageTime() != null ? "<span class=\"subtle xs\">" + Format.relative(c.lastMessageTime()) + "</span>" : "")
                    .append(c.lastMessage() != null ? "<span class=\"subtle small clamp-1\">" + e(truncate(c.lastMessage(), 60)) + "</span>" : "")
                    .append("</a>");
        }
        sb.append("</aside>");
        if (current == null) {
            sb.append("<section class=\"card empty\"><span class=\"icon-box lg\">").append(icon("chat"))
                    .append("</span><p class=\"muted\">Selecione uma conversa</p></section>");
        } else {
            sb.append("<section class=\"card chat-body\"><div class=\"card-heading\"><h2>").append(e(current.otherName(user.id()))).append("</h2>")
                    .append("<p class=\"card-sub\">").append(e(current.jobTitle())).append("</p></div>")
                    .append("<iframe class=\"msgframe\" src=\"/chat/").append(current.id()).append("/messages\" title=\"Mensagens\"></iframe>")
                    .append("<form method=\"post\" action=\"/chat/").append(current.id()).append("/send\" class=\"cluster nowrap\">")
                    .append("<input type=\"text\" name=\"message\" maxlength=\"").append(ChatService.MAX_MESSAGE_LENGTH)
                    .append("\" placeholder=\"Digite sua mensagem\" aria-label=\"Mensagem\" autocomplete=\"off\" autofocus required>")
                    .append("<button class=\"btn\" type=\"submit\">Enviar</button></form>")
                    .append("<p class=\"hint\">As mensagens se atualizam automaticamente a cada 5 segundos.</p></section>");
        }
        return page(req, "Mensagens", container(sb.append("</div>").toString()));
    }

    /** Conteúdo do iframe do chat: recarrega sozinho (meta refresh) e abre já no fim da conversa. */
    public static String chatMessages(Request req, List<Message> msgs, int meId) {
        StringBuilder sb = new StringBuilder("<div class=\"frame-scroll\"><div class=\"msgs\">");
        if (msgs.isEmpty()) {
            sb.append("<p class=\"muted small center\">Nenhuma mensagem ainda. Diga olá!</p>");
        }
        for (Message m : msgs) {
            sb.append("<div class=\"msg").append(m.senderId() == meId ? " me" : "").append("\">").append(e(m.message()))
                    .append("<span class=\"t\">").append(Format.dateTime(m.createdAt())).append("</span></div>");
        }
        sb.append("</div></div>");
        return "<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"><noscript><meta http-equiv=\"refresh\" content=\"5\"></noscript><script src=\"/static/chat.js\" defer></script>"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><link rel=\"stylesheet\" href=\"/static/style.css\">"
                + "</head><body class=\"frame\">" + sb + "</body></html>";
    }
}
