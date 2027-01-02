package sva.view;

import static sva.view.Layout.*;
import static sva.view.AuthViews.*;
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

/** Listagem, detalhe e formulário de vagas. */
public final class JobViews {
    private JobViews() {}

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

    static String pager(Page<?> p) {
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

    static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Habilidades que casam (verde) e que faltam (amarelo) numa comparação currículo × vaga. */
    static String skillBlock(MatchResult m) {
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

    static String initial(String s) {
        return s == null || s.isBlank() ? "?" : s.strip().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
    }

    static String truncate(String s, int max) {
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

    static String jobForm(String action, String submit, String cancel, Map<String, String> v, String error) {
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
}
