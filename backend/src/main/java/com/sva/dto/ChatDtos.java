package com.sva.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.sva.domain.Message;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class ChatDtos {

    public static final int MAX_MESSAGE_LENGTH = 5000;

    private ChatDtos() {
    }

    public record StartConversationIn(
            @Min(value = 1, message = "Input should be greater than 0")
            @Max(value = Integer.MAX_VALUE, message = "Input should be less than or equal to 2147483647") Long candidateId) {
    }

    public record StartConversationOut(Integer conversationId, String message) {
    }

    public record ConversationOut(Integer id, Integer jobId, String jobTitle, Integer candidateId,
                                  String candidateName, Integer recruiterId, String recruiterName,
                                  String lastMessage, Instant lastMessageTime, long unreadCount, Instant createdAt) {
    }

    public record MessageIn(
            @NotBlank(message = "String should have at least 1 character")
            @Size(max = MAX_MESSAGE_LENGTH, message = "String should have at most 5000 characters") String message) {

        public MessageIn {
            message = message == null ? null : message.strip();
        }
    }

    public record MessageOut(Integer id, Integer conversationId, Integer senderId, String message, @JsonProperty("is_read") boolean isRead,
                             Instant createdAt) {
        public static MessageOut from(Message m) {
            return new MessageOut(m.getId(), m.getConversationId(), m.getSenderId(), m.getMessage(), m.isRead(),
                    m.getCreatedAt());
        }
    }
}
