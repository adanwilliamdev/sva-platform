package sva.web;

import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sva.db.Model.User;
import sva.service.ApiException;
import sva.service.ChatService;
import sva.web.Dtos.Msg;

/** Mensagens. */
@RestController
public class ChatController {
    record ConversationDto(int id, String jobTitle, String otherName, String lastMessage, Instant lastMessageTime,
                           long unread) {}
    record MessageDto(int id, boolean mine, String message, Instant createdAt) {}
    record Messages(List<MessageDto> messages, int olderThan) {}
    record Text(String message) {}
    record Start(Integer jobId, Integer candidateId) {}
    record Started(int id) {}

    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    @GetMapping("/api/chat")
    List<ConversationDto> list(Request req) {
        User user = req.requireUser();
        return chat.list(user).stream().map(c -> new ConversationDto(c.id(), c.jobTitle(), c.otherName(user.id()),
                c.lastMessage(), c.lastMessageTime(), c.unread())).toList();
    }

    @GetMapping("/api/chat/{id}/messages")
    Messages messages(Request req, @PathVariable("id") String id,
                      @RequestParam(name = "before", required = false) String before) {
        User user = req.requireUser();
        ChatService.Slice slice = chat.open(Request.id(id), user, Request.parseInt(before));
        return new Messages(slice.messages().stream()
                .map(m -> new MessageDto(m.id(), m.senderId() == user.id(), m.message(), m.createdAt())).toList(),
                slice.olderThan());
    }

    @PostMapping("/api/chat/{id}/send")
    Msg send(Request req, @PathVariable("id") String id, @RequestBody Text body) {
        chat.send(Request.id(id), req.requireUser(), Dtos.text(body.message()));
        return new Msg("Enviada");
    }

    @PostMapping("/api/chat/start")
    Started start(Request req, @RequestBody Start body) {
        User user = req.requireRecruiter();
        if (body.jobId() == null) {
            throw ApiException.unprocessable("Selecione uma vaga");
        }
        return new Started(chat.start(user, body.jobId(), body.candidateId()));
    }
}
