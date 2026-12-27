package com.priorauth.dto;

import com.priorauth.domain.AnalysisStatus;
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
        String analysisRequestId,
        AnalysisStatus analysisStatus,
        String analysisMode,
        String analysisError,
        List<CriterionResultDto> criteriaResults,
        List<AuditLogDto> auditLogs
) {
    public CaseDetailDto(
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
    ) {
        this(
                id, caseNumber, patient, procedureCode, procedureName, insurerName, priorAuthRequired,
                clinicalNotes, draftRequest, status, decisionNotes, createdByUsername, decidedByUsername,
                createdAt, updatedAt, submittedAt, decidedAt,
                null, AnalysisStatus.NONE, null, null,
                criteriaResults, auditLogs
        );
    }
}
