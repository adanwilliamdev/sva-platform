package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import sva.db.Model.ConversationView;
import sva.db.Model.User;
import sva.service.ApiException;
import sva.service.ChatService;
import sva.view.ChatViews;

/** Mensagens. */
@Controller
public class ChatController {
    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    @GetMapping("/chat")
    ResponseEntity<String> list(Request req) {
        User user = req.requireUser();
        return Web.html(ChatViews.chat(req, chat.list(user), null));
    }

    @GetMapping("/chat/{id}")
    ResponseEntity<String> open(Request req, @PathVariable("id") String id) {
        User user = req.requireUser();
        int conversation = Request.id(id);
        chat.participantConversation(conversation, user.id());
        List<ConversationView> list = chat.list(user);
        ConversationView current = list.stream().filter(c -> c.id() == conversation).findFirst().orElse(null);
        return Web.html(ChatViews.chat(req, list, current));
    }

    @GetMapping("/chat/{id}/messages")
    ResponseEntity<String> messages(Request req, @PathVariable("id") String id,
                                    @RequestParam(name = "before", required = false) String before) {
        User user = req.requireUser();
        Integer cursor = Request.parseInt(before);
        ChatService.Slice slice = chat.open(Request.id(id), user, cursor);
        return Web.html(ChatViews.chatMessages(req, slice.messages(), user.id(), slice.olderThan(), cursor != null));
    }

    @PostMapping("/chat/{id}/send")
    ResponseEntity<String> send(Request req, @PathVariable("id") String id,
                                @RequestParam(name = "message", defaultValue = "") String message) {
        int conversation = Request.id(id);
        chat.send(conversation, req.requireUser(), message);
        return Web.redirect("/chat/" + conversation);
    }

    @PostMapping("/chat/start")
    ResponseEntity<String> start(Request req, HttpServletRequest http,
                                 @RequestParam(name = "job_id", required = false) String jobId,
                                 @RequestParam(name = "candidate_id", required = false) String candidateId) {
        User user = req.requireRecruiter();
        Integer job = Request.parseInt(jobId);
        if (job == null) {
            throw ApiException.unprocessable("Selecione uma vaga");
        }
        int id = chat.start(user, job, Request.parseInt(candidateId));
        return Web.ok(http, "/chat/" + id, "💬 Chat iniciado!");
    }
}
