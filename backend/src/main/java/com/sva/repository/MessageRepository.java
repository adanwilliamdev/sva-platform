package com.sva.repository;

import com.sva.domain.Message;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface MessageRepository extends JpaRepository<Message, Integer> {

    List<Message> findByConversationIdOrderByCreatedAtAscIdAsc(Integer conversationId);

    /** Abrir a conversa marca como lidas as mensagens recebidas (enviadas pelo outro participante). */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update Message m set m.isRead = true "
            + "where m.conversationId = :conversationId and m.senderId <> :userId and m.isRead = false")
    int markReceivedAsRead(@Param("conversationId") Integer conversationId, @Param("userId") Integer userId);
}
