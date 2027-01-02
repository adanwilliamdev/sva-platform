package sva.view;

import static sva.view.Layout.*;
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

/** Página inicial, autenticação e perfil. */
public final class AuthViews {
    private AuthViews() {}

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

    public static String verifyEmail(Request req, String token) {
        // confirmação por POST: antivírus de e-mail que abrem links não consomem o token
        return page(req, "Confirmar e-mail", container("narrow", "<div class=\"card\"><h1>Confirmar e-mail</h1>"
                + "<form class=\"form\" method=\"post\" action=\"/verify-email\">"
                + "<input type=\"hidden\" name=\"token\" value=\"" + e(token) + "\">"
                + "<button class=\"btn lg block\" type=\"submit\">Confirmar meu e-mail</button></form></div>"));
    }

    public static String profile(Request req, User user, boolean admin) {
        return page(req, "Perfil", container("narrow", "<div class=\"card\"><h1>Meu perfil</h1><p><strong>" + e(user.fullName())
                + "</strong><br>" + e(user.email()) + "<br>Usuário: " + e(user.username()) + "</p></div>"
                + (admin ? "<div class=\"card\"><a class=\"btn secondary block\" href=\"/admin/recruiters\">Aprovar recrutadores</a></div>" : "")
                + "<div class=\"card\"><h2>Excluir conta</h2><p class=\"small muted\">"
                + (user.isRecruiter()
                        ? "Remove seus dados pessoais e encerra suas vagas. O histórico de candidaturas, entrevistas e mensagens dos candidatos é mantido."
                        : "Apaga de forma definitiva seus dados, currículos, candidaturas e conversas.") + "</p>"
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
}
