package com.priorauth.repository;

import com.priorauth.domain.AuditLogEntry;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLogEntry, Long> {
    List<AuditLogEntry> findByPriorAuthCaseIdOrderByCreatedAtDesc(Long caseId);
}
