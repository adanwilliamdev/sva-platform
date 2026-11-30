package com.sva.repository;

import com.sva.domain.Resume;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResumeRepository extends JpaRepository<Resume, Integer> {

    List<Resume> findByUserIdOrderByIdAsc(Integer userId);

    Optional<Resume> findByIdAndUserId(Integer id, Integer userId);
}
