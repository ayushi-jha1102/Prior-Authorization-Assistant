package com.priorauth.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record CaseUpdateRequest(
        @NotBlank String procedureCode,
        @NotBlank String procedureName,
        @NotBlank String insurerName,
        @NotBlank String clinicalNotes,
        String draftRequest,
        @Valid List<CriterionInputDto> criteriaResults
) {}
