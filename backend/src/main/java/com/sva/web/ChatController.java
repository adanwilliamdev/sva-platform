package com.sva.web;

import com.sva.domain.User;
import com.sva.dto.ChatDtos.ConversationOut;
import com.sva.dto.ChatDtos.MessageIn;
import com.sva.dto.ChatDtos.MessageOut;
import com.sva.dto.ChatDtos.StartConversationIn;
import com.sva.dto.ChatDtos.StartConversationOut;
import com.sva.security.CurrentUser;
import com.sva.service.ChatService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    /** Inicia (ou reaproveita) a conversa; {@code candidate_id} é opcional (sem ele usa o primeiro candidato da vaga). */
    @PostMapping("/conversations/{jobId}/start")
    public StartConversationOut start(@PathVariable int jobId, @CurrentUser User user,
                                      @Valid @RequestBody(required = false) StartConversationIn body) {
        Integer candidateId = body == null || body.candidateId() == null ? null : body.candidateId().intValue();
        return chat.start(user, Ids.check(jobId, "job_id"), candidateId);
    }

    @GetMapping("/conversations")
    public List<ConversationOut> conversations(@CurrentUser User user) {
        return chat.list(user);
    }

    @GetMapping("/conversations/{id}/messages")
    public List<MessageOut> messages(@PathVariable int id, @CurrentUser User user) {
        return chat.openConversation(Ids.check(id, "conversation_id"), user).stream().map(MessageOut::from).toList();
    }

    @PostMapping("/conversations/{id}/messages")
    public MessageOut post(@PathVariable int id, @Valid @RequestBody MessageIn body, @CurrentUser User user) {
        var conversation = chat.getParticipantConversation(Ids.check(id, "conversation_id"), user.getId());
        return MessageOut.from(chat.sendMessage(conversation, user, body.message()));
    }
}
