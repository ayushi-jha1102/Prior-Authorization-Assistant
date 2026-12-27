package com.priorauth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record CaseAnalysisCompletedEvent(
        @JsonProperty("request_id") String requestId,
        @JsonProperty("case_id") Long caseId,
        String status,
        @JsonProperty("policy_id") String policyId,
        String mode,
        @JsonProperty("mock_notice") String mockNotice,
        List<CompletedCriterion> criteria,
        @JsonProperty("draft_request") String draftRequest,
        @JsonProperty("error_message") String errorMessage
) {
    public record CompletedCriterion(
            @JsonProperty("criterion_code") String criterionCode,
            @JsonProperty("criterion_label") String criterionLabel,
            String status,
            @JsonProperty("supporting_quote") String supportingQuote,
            @JsonProperty("policy_passage") String policyPassage
    ) {}
}
