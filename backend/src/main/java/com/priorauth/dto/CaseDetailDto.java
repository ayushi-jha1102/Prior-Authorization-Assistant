package com.priorauth.dto;

import com.priorauth.domain.CaseStatus;
import java.time.OffsetDateTime;
import java.util.List;

public record CaseDetailDto(
        Long id,
        String caseNumber,
        PatientDto patient,
        String procedureCode,
        String procedureName,
        String insurerName,
        boolean priorAuthRequired,
        String clinicalNotes,
        String draftRequest,
        CaseStatus status,
        String decisionNotes,
        String createdByUsername,
        String decidedByUsername,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime submittedAt,
        OffsetDateTime decidedAt,
        List<CriterionResultDto> criteriaResults,
        List<AuditLogDto> auditLogs
) {}
