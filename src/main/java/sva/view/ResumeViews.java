package sva.view;

import static sva.view.Layout.*;
import static sva.view.AuthViews.*;
import static sva.view.JobViews.*;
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

/** Currículos. */
public final class ResumeViews {
    private ResumeViews() {}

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

    static String bulletSection(String title, List<String> items) {
        if (items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<section class=\"section-block\"><h2>" + e(title) + "</h2><ul class=\"bullets\">");
        for (String i : items) {
            sb.append("<li>").append(e(i)).append("</li>");
        }
        return sb.append("</ul></section>").toString();
    }
}
