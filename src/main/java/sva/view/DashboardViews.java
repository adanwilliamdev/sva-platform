package sva.view;

import static sva.view.Layout.*;
import static sva.view.AuthViews.*;
import static sva.view.JobViews.*;
import static sva.view.ResumeViews.*;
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

/** Painéis de candidato e recrutador. */
public final class DashboardViews {
    private DashboardViews() {}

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

    static String trendChart(List<TrendPoint> trend) {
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

    static String statusChart(StatusBreakdown s) {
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
}
