package com.priorauth.repository;

import com.priorauth.domain.CaseStatus;
import com.priorauth.domain.PriorAuthCase;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PriorAuthCaseRepository extends JpaRepository<PriorAuthCase, Long> {

    @EntityGraph(attributePaths = {"patient", "createdBy", "decidedBy"})
    List<PriorAuthCase> findAllByOrderByUpdatedAtDesc();

    @EntityGraph(attributePaths = {"patient", "createdBy", "decidedBy"})
    List<PriorAuthCase> findByStatusOrderByUpdatedAtDesc(CaseStatus status);
}
