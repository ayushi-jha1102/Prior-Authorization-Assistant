package com.priorauth.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record CaseCreateRequest(
        @NotNull Long patientId,
        @NotBlank String procedureCode,
        @NotBlank String procedureName,
        @NotBlank String insurerName,
        @NotBlank String clinicalNotes,
        String draftRequest,
        @Valid List<CriterionInputDto> criteriaResults
) {}
