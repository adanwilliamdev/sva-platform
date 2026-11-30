package com.sva.repository;

import com.sva.domain.Job;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRepository extends JpaRepository<Job, Integer> {

    List<Job> findByRecruiterIdOrderByIdAsc(Integer recruiterId);
}
