package sva.view;

import static sva.view.AuthViews.*;
import static sva.view.JobViews.*;
import static sva.view.ResumeViews.*;
import static sva.view.DashboardViews.*;
import static sva.view.ApplicationViews.*;
import static sva.view.ChatViews.*;
import static sva.view.Format.e;
import java.util.List;
import java.util.Map;
import java.util.Set;
import sva.db.Model.*;
import sva.matcher.AiMatcher.MatchResult;
import sva.service.ChatService;
import sva.service.Lists;
import sva.web.Request;

/** Estrutura da página e componentes compartilhados pelas views. */
public final class Layout {
    private Layout() {}

    /** Máximo de habilidades em cards (mantém a altura uniforme); as telas de detalhe mostram todas. */
    static final int MAX_SKILL_CHIPS = 4;

    public static String page(Request req, String title, String body) {
        return page(req, title, body, "");
    }

    static String page(Request req, String title, String body, String headExtra) {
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
        sb.append("</div></header>").append(flash(req));
        if (user != null && user.isRecruiter() && !user.approved()) {
            sb.append("<div class=\"flash error\" role=\"status\">Sua conta de recrutador aguarda aprovação. "
                    + "Você poderá publicar vagas depois dela.</div>");
        }
        sb.append(body)
                .append("<footer class=\"site-footer\"><div class=\"site-footer-inner\"><span>SVA · Sua Vaga Aqui</span>")
                .append("<span class=\"subtle\">Vagas e candidaturas em um só lugar</span>")
                .append("<a href=\"https://github.com/adanwilliamdev/sva-platform\" rel=\"noopener\">Código no GitHub</a></div></footer></body></html>");
        return injectCsrf(sb.toString(), req);
    }

    /** Link do menu; marca a página atual com {@code aria-current} (o CSS destaca por esse atributo). */
    static String navLink(Request req, String href, String label, String extra) {
        String path = req == null || req.path == null ? "" : req.path;
        boolean current = path.equals(href) || path.startsWith(href + "/");
        return "<a href=\"" + href + "\"" + (current ? " aria-current=\"page\"" : "") + ">" + icon(href.startsWith("/jobs") ? "briefcase" : href.startsWith("/dashboard") ? "chart" : href.startsWith("/chat") ? "chat" : "target")
                + "<span>" + label + "</span>" + extra + "</a>";
    }

    static final java.util.regex.Pattern POST_FORM =
            java.util.regex.Pattern.compile("(<form[^>]*method=\"post\"[^>]*>)");

    /** Coloca o token CSRF em todo formulário POST da página. */
    static String injectCsrf(String html, Request req) {
        if (req == null || req.csrf == null) {
            return html;
        }
        return POST_FORM.matcher(html).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(
                m.group(1) + "<input type=\"hidden\" name=\"_csrf\" value=\"" + e(req.csrf) + "\">"));
    }

    static String flash(Request req) {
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

    static String container(String inner) {
        return container("", inner);
    }

    /** {@code variant}: "" (padrão, 1120px), "medium" (800px, formulários e leitura) ou "narrow" (480px, login). */
    static String container(String variant, String inner) {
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


    static final Map<String, String> ICONS = Map.ofEntries(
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
    static String icon(String name) {
        return "<svg class=\"i\" viewBox=\"0 0 24 24\" aria-hidden=\"true\" focusable=\"false\">" + ICONS.getOrDefault(name, "") + "</svg>";
    }

    static String metaItem(String icon, String text) {
        return "<span class=\"meta-item\">" + icon(icon) + "<span>" + e(text) + "</span></span>";
    }

    static boolean has(String s) {
        return s != null && !s.isEmpty();
    }

    /** Cabeçalho de página: título (h1), subtítulo opcional (HTML já escapado) e ações à direita. */
    static String pageHead(String title, String subtitleHtml, String actionsHtml) {
        return "<div class=\"page-head\"><div><h1>" + e(title) + "</h1>"
                + (subtitleHtml == null ? "" : "<p>" + subtitleHtml + "</p>") + "</div>"
                + (actionsHtml == null || actionsHtml.isEmpty() ? "" : "<div class=\"cluster\">" + actionsHtml + "</div>") + "</div>";
    }

    static String backLink(String href, String label) {
        return "<a class=\"back-link\" href=\"" + e(href) + "\">" + icon("arrow-left") + e(label) + "</a>";
    }

    static String field(String label, String id, String control, String hint) {
        return "<div class=\"field\"><label for=\"" + id + "\">" + label + "</label>" + control
                + (hint == null ? "" : "<div class=\"hint\">" + e(hint) + "</div>") + "</div>";
    }

    static String input(String type, String id, String value, String placeholder, boolean required) {
        return "<input type=\"" + type + "\" id=\"" + id + "\" name=\"" + id + "\" value=\"" + e(value)
                + "\" placeholder=\"" + e(placeholder) + "\"" + (required ? " required" : "") + ">";
    }

    static String textarea(String id, String value, int rows, boolean required) {
        return "<textarea id=\"" + id + "\" name=\"" + id + "\" rows=\"" + rows + "\"" + (required ? " required" : "")
                + ">" + e(value) + "</textarea>";
    }

    static String formError(String error) {
        return error == null ? "" : "<p class=\"form-error\" role=\"alert\">" + e(error) + "</p>";
    }

    static String stat(String label, Object value, String tone, String sub) {
        return "<div class=\"card stat " + tone + "\"><div class=\"stat-label\">" + e(label) + "</div><div class=\"stat-value\">"
                + e(value) + "</div>" + (sub == null ? "" : "<div class=\"stat-sub\">" + e(sub) + "</div>") + "</div>";
    }

    static String scoreCircle(double score) {
        return scoreCircle(score, 56);
    }

    static String scoreCircle(double score, int size) {
        double c = 2 * Math.PI * 22;
        double dash = Math.max(0, Math.min(100, score)) / 100 * c;
        return "<svg class=\"" + (Format.pct(score) >= 75 ? "high " : Format.pct(score) >= 50 ? "mid " : "low ") + "ring\" width=\"" + size + "\" height=\"" + size + "\" viewBox=\"0 0 56 56\" role=\"img\" aria-label=\"Compatibilidade "
                + Format.pct(score) + "%\"><circle class=\"ring-track\" cx=\"28\" cy=\"28\" r=\"22\"/>"
                + "<circle class=\"ring-bar\" cx=\"28\" cy=\"28\" r=\"22\" stroke-dasharray=\""
                + String.format(java.util.Locale.ROOT, "%.1f %.1f", dash, c)
                + "\" transform=\"rotate(-90 28 28)\"/><text class=\"ring-text\" x=\"28\" y=\"32\" text-anchor=\"middle\">"
                + Format.pct(score) + "%</text></svg>";
    }

    static String chips(String listValue, int max) {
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

    static String postButton(String action, String label, String cls, String... hidden) {
        StringBuilder sb = new StringBuilder("<form class=\"inline\" method=\"post\" action=\"" + e(action) + "\">");
        for (int i = 0; i + 1 < hidden.length; i += 2) {
            sb.append("<input type=\"hidden\" name=\"").append(e(hidden[i])).append("\" value=\"")
                    .append(e(hidden[i + 1])).append("\">");
        }
        return sb.append("<button class=\"btn ").append(cls).append("\" type=\"submit\">").append(label)
                .append("</button></form>").toString();
    }

    /** Estado vazio: ocupa a largura toda quando está dentro de um grid. {@code icon} é o nome de um ícone. */
    static String empty(String icon, String title, String description, String actionText, String actionHref) {
        return "<div class=\"card empty\"><span class=\"icon-box lg\">" + icon(icon) + "</span><h2>" + e(title)
                + "</h2><p class=\"muted\">" + e(description) + "</p>"
                + (actionText == null ? "" : "<a class=\"btn\" href=\"" + e(actionHref) + "\">" + e(actionText) + "</a>") + "</div>";
    }

    /** Linha de lista: texto à esquerda (título + subtítulo), indicadores/ações à direita. Valores já escapados. */
    static String item(String titleHtml, String subHtml, String endHtml) {
        return "<li class=\"item\"><div class=\"item-main\"><span class=\"item-title\">" + titleHtml + "</span>"
                + (subHtml == null || subHtml.isEmpty() ? "" : "<span class=\"item-sub\">" + subHtml + "</span>") + "</div>"
                + (endHtml == null || endHtml.isEmpty() ? "" : "<div class=\"item-end\">" + endHtml + "</div>") + "</li>";
    }

    /** Navegação entre páginas; {@code base} termina em {@code page=}. Vazio quando há uma página só. */
    public static String pageNav(String base, Page<?> p) {
        if (p.pages() <= 1) {
            return "";
        }
        return "<nav class=\"pager\" aria-label=\"Paginação\">"
                + (p.hasPrev() ? "<a class=\"btn outline sm\" href=\"" + e(base + (p.page() - 1)) + "\">Anterior</a>" : "")
                + "<span class=\"subtle small\">Página " + p.page() + " de " + p.pages() + "</span>"
                + (p.hasNext() ? "<a class=\"btn outline sm\" href=\"" + e(base + (p.page() + 1)) + "\">Próxima</a>" : "")
                + "</nav>";
    }
}
