package com.priorauth.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.priorauth.dto.AiAnalysisResponse;
import com.priorauth.dto.CriterionInputDto;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AiServiceClient {

    private final RestClient restClient;

    public AiServiceClient(@Value("${ai.service.url:http://localhost:8000}") String aiServiceUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(aiServiceUrl)
                .build();
    }

    public AiAnalysisResponse analyze(
            String patientName,
            String memberId,
            String procedureCode,
            String procedureName,
            String insurerName,
            String clinicalNotes
    ) {
        PythonAnalyzeRequest payload = new PythonAnalyzeRequest(
                patientName, memberId, procedureCode, procedureName, insurerName, clinicalNotes
        );

        try {
            PythonAnalyzeResponse response = restClient.post()
                    .uri("/analyze")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(PythonAnalyzeResponse.class);

            if (response == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Empty response from AI service.");
            }

            List<CriterionInputDto> criteria = response.criteria() == null
                    ? List.of()
                    : response.criteria().stream()
                    .map(c -> new CriterionInputDto(
                            c.criterionCode(),
                            c.criterionLabel(),
                            "met".equalsIgnoreCase(c.status()),
                            c.supportingQuote(),
                            c.status(),
                            c.policyPassage()
                    ))
                    .toList();

            return new AiAnalysisResponse(
                    response.policyId(),
                    response.mode(),
                    response.mockNotice(),
                    criteria,
                    response.draftRequest()
            );
        } catch (RestClientException ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI service unavailable at configured URL. Start /ai-service on port 8000.",
                    ex
            );
        }
    }

    private record PythonAnalyzeRequest(
            @JsonProperty("patient_name") String patientName,
            @JsonProperty("member_id") String memberId,
            @JsonProperty("procedure_code") String procedureCode,
            @JsonProperty("procedure_name") String procedureName,
            @JsonProperty("insurer_name") String insurerName,
            @JsonProperty("clinical_notes") String clinicalNotes
    ) {}

    private record PythonCriterion(
            @JsonProperty("criterion_code") String criterionCode,
            @JsonProperty("criterion_label") String criterionLabel,
            String status,
            @JsonProperty("supporting_quote") String supportingQuote,
            @JsonProperty("policy_passage") String policyPassage
    ) {}

    private record PythonAnalyzeResponse(
            @JsonProperty("policy_id") String policyId,
            String mode,
            @JsonProperty("mock_notice") String mockNotice,
            List<PythonCriterion> criteria,
            @JsonProperty("draft_request") String draftRequest
    ) {}
}
