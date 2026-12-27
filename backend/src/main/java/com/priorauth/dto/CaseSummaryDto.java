package com.priorauth.dto;

import com.priorauth.domain.CaseStatus;
import java.time.OffsetDateTime;

public record CaseSummaryDto(
        Long id,
        String caseNumber,
        Long patientId,
        String patientName,
        String patientMrn,
        String procedureCode,
        String procedureName,
        String insurerName,
        boolean priorAuthRequired,
        CaseStatus status,
        OffsetDateTime updatedAt,
        OffsetDateTime submittedAt,
        OffsetDateTime decidedAt
) {}
