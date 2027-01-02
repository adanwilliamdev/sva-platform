package sva.view;

import static sva.view.Format.e;
import static sva.view.Layout.*;

import java.util.List;
import sva.db.Model.User;
import sva.web.Request;

/** Aprovação de recrutadores. */
public final class AdminViews {
    private AdminViews() {}

    public static String recruiters(Request req, List<User> pending) {
        StringBuilder sb = new StringBuilder(pageHead("Recrutadores pendentes", pending.size() + " cadastro(s)", null))
                .append("<div class=\"stack\">");
        for (User u : pending) {
            sb.append("<article class=\"card\"><h2>").append(e(u.fullName())).append("</h2><p>").append(e(u.email()))
                    .append(" · ").append(e(u.username())).append("</p><div class=\"card-foot\">")
                    .append(postButton("/admin/recruiters/" + u.id() + "/approve", "Aprovar", "sm"))
                    .append(postButton("/admin/recruiters/" + u.id() + "/reject", "Recusar", "danger sm"))
                    .append("</div></article>");
        }
        return page(req, "Recrutadores", container(sb.append("</div>").toString()));
    }
}
