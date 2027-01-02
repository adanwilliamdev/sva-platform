package sva.view;

import static sva.view.Layout.*;
import static sva.view.AuthViews.*;
import static sva.view.JobViews.*;
import static sva.view.ResumeViews.*;
import static sva.view.DashboardViews.*;
import static sva.view.ApplicationViews.*;
import static sva.view.Format.e;
import java.util.List;
import java.util.Map;
import java.util.Set;
import sva.db.Model.*;
import sva.matcher.AiMatcher.MatchResult;
import sva.service.ChatService;
import sva.service.Lists;
import sva.web.Request;

/** Mensagens. */
public final class ChatViews {
    private ChatViews() {}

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
        return chatMessages(req, msgs, meId, 0, false);
    }

    public static String chatMessages(Request req, List<Message> msgs, int meId, int olderThan, boolean history) {
        StringBuilder sb = new StringBuilder("<div class=\"frame-scroll\"><div class=\"msgs\">");
        if (msgs.isEmpty()) {
            sb.append("<p class=\"muted small center\">Nenhuma mensagem ainda. Diga olá!</p>");
        }
        if (olderThan > 0) {
            sb.append("<p class=\"center small\"><a href=\"?before=").append(olderThan).append("\">Ver mensagens anteriores</a></p>");
        }
        for (Message m : msgs) {
            sb.append("<div class=\"msg").append(m.senderId() == meId ? " me" : "").append("\">").append(e(m.message()))
                    .append("<span class=\"t\">").append(Format.dateTime(m.createdAt())).append("</span></div>");
        }
        if (history) {
            sb.append("<p class=\"center small\"><a href=\"?\">Voltar às mais recentes</a></p>");
        }
        sb.append("</div></div>");
        return "<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"><noscript><meta http-equiv=\"refresh\" content=\"5\"></noscript><script src=\"/static/chat.js\" defer></script>"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><link rel=\"stylesheet\" href=\"/static/style.css\">"
                + "</head><body class=\"frame\">" + sb + "</body></html>";
    }
}
