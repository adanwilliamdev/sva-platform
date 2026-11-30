package com.sva.repository;

import com.sva.domain.Conversation;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationRepository extends JpaRepository<Conversation, Integer> {

    Optional<Conversation> findByJobIdAndCandidateIdAndRecruiterId(Integer jobId, Integer candidateId, Integer recruiterId);
}
