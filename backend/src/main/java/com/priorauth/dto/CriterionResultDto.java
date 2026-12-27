package com.priorauth.dto;

public record CriterionResultDto(
        Long id,
        String criterionCode,
        String criterionLabel,
        boolean met,
        String supportingQuote
) {}
