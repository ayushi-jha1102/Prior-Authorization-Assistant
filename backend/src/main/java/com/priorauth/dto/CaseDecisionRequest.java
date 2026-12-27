package com.priorauth.dto;

import com.priorauth.domain.CaseStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CaseDecisionRequest(
        @NotNull CaseStatus decision,
        @NotBlank String decisionNotes
) {}
