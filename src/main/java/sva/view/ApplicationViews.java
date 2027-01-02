package sva.view;

import static sva.view.Layout.*;
import static sva.view.AuthViews.*;
import static sva.view.JobViews.*;
import static sva.view.ResumeViews.*;
import static sva.view.DashboardViews.*;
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

/** Candidaturas. */
public final class ApplicationViews {
    private ApplicationViews() {}

    public static String candidateApplications(Request req, List<MyApplication> apps, java.util.Set<Integer> interviewing) {
        return candidateApplications(req, apps, interviewing, apps.size(), "");
    }

    /** {@code apps} já vem na ordem de exibição (mais recentes primeiro). */
    public static String candidateApplications(Request req, List<MyApplication> apps, java.util.Set<Integer> interviewing,
                                               int total, String pagination) {
        StringBuilder sb = new StringBuilder(pageHead("Minhas Candidaturas", total + " candidatura(s)", null))
                .append("<div class=\"grid grid-cards uniform\">");
        for (MyApplication m : apps) {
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
        return page(req, "Candidaturas", container(sb.append("</div>").append(pagination).toString()));
    }

    public static String recruiterApplications(Request req, List<Job> jobs, Job current, List<JobApplication> apps,
                                               List<JobApplication> all, String statusFilter,
                                               Map<Integer, List<InterviewView>> interviewsByApplication,
                                               Map<Integer, MatchResult> matches, String zoneLabel) {
        return recruiterApplications(req, jobs, current, apps, all, statusFilter, interviewsByApplication, matches,
                zoneLabel, apps.size(), "");
    }

    public static String recruiterApplications(Request req, List<Job> jobs, Job current, List<JobApplication> apps,
                                               List<JobApplication> all, String statusFilter,
                                               Map<Integer, List<InterviewView>> interviewsByApplication,
                                               Map<Integer, MatchResult> matches, String zoneLabel,
                                               int total, String pagination) {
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
                total + " candidatura(s) encontrada(s) · ordenadas por compatibilidade", actions.toString()));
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
        return page(req, "Candidaturas", container(sb.append("</div>").append(pagination).toString()));
    }

    static String statusTabs(int jobId, List<JobApplication> all, String active, java.util.Set<Integer> interviewing) {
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
}
