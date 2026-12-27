package com.priorauth.dto;

import jakarta.validation.constraints.NotBlank;

public record CriterionInputDto(
        @NotBlank String criterionCode,
        @NotBlank String criterionLabel,
        boolean met,
        String supportingQuote
) {}
