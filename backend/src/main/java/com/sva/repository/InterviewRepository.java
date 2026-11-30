package com.sva.repository;

import com.sva.domain.Interview;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InterviewRepository extends JpaRepository<Interview, Integer> {

    /** Entrevistas do recrutador, com título da vaga e nome do candidato. */
    @Query("select i, j.title, u.fullName from Interview i join Job j on j.id = i.jobId "
            + "join User u on u.id = i.candidateId where i.recruiterId = :userId order by i.id")
    List<Object[]> findAsRecruiter(@Param("userId") Integer userId);

    /** Entrevistas do candidato, com título da vaga e nome do candidato. */
    @Query("select i, j.title, u.fullName from Interview i join Job j on j.id = i.jobId "
            + "join User u on u.id = i.candidateId where i.candidateId = :userId order by i.id")
    List<Object[]> findAsCandidate(@Param("userId") Integer userId);
}
