package com.sva.repository;

import com.sva.domain.Application;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApplicationRepository extends JpaRepository<Application, Integer> {

    boolean existsByJobIdAndCandidateId(Integer jobId, Integer candidateId);

    boolean existsByResumeId(Integer resumeId);

    /** O recrutador tem acesso ao currículo se ele foi usado numa candidatura a uma vaga dele. */
    @Query("select count(a) > 0 from Application a join Job j on j.id = a.jobId "
            + "where a.resumeId = :resumeId and j.recruiterId = :recruiterId")
    boolean resumeUsedInRecruiterJob(@Param("resumeId") Integer resumeId, @Param("recruiterId") Integer recruiterId);

    /** Candidato mais antigo da vaga (ou o candidato pedido), pela ordem de candidatura. */
    @Query("select a.candidateId from Application a where a.jobId = :jobId order by a.id")
    List<Integer> candidateIdsOfJob(@Param("jobId") Integer jobId, Pageable page);

    @Query("select a.candidateId from Application a where a.jobId = :jobId and a.candidateId = :candidateId order by a.id")
    List<Integer> candidateIdsOfJobFiltered(@Param("jobId") Integer jobId, @Param("candidateId") Integer candidateId,
                                            Pageable page);

    /** Candidaturas do candidato com título/empresa/local da vaga. */
    @Query("select a, j.title, j.company, j.location from Application a join Job j on j.id = a.jobId "
            + "where a.candidateId = :candidateId order by a.id")
    List<Object[]> findMineWithJob(@Param("candidateId") Integer candidateId);

    /** Candidaturas de uma vaga com o nome do candidato (se ainda existir). */
    @Query("select a, u.fullName from Application a left join User u on u.id = a.candidateId "
            + "where a.jobId = :jobId order by a.id")
    List<Object[]> findByJobWithCandidateName(@Param("jobId") Integer jobId);
}
