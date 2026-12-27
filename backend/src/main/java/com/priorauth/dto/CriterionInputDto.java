package com.priorauth.dto;

import jakarta.validation.constraints.NotBlank;

public record CriterionInputDto(
        @NotBlank String criterionCode,
        @NotBlank String criterionLabel,
        boolean met,
        String supportingQuote,
        String status,
        String policyPassage
) {
    public CriterionInputDto(String criterionCode, String criterionLabel, boolean met, String supportingQuote) {
        this(criterionCode, criterionLabel, met, supportingQuote, met ? "met" : "not_met", null);
    }
}
