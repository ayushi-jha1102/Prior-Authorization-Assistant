package com.priorauth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AiAnalyzePreviewRequest(
        @NotNull Long patientId,
        @NotBlank String procedureCode,
        @NotBlank String procedureName,
        @NotBlank String insurerName,
        @NotBlank String clinicalNotes
) {}
