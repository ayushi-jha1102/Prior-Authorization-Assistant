package com.priorauth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record CaseAnalysisRequestedEvent(
        @JsonProperty("request_id") String requestId,
        @JsonProperty("case_id") Long caseId,
        @JsonProperty("patient_name") String patientName,
        @JsonProperty("member_id") String memberId,
        @JsonProperty("procedure_code") String procedureCode,
        @JsonProperty("procedure_name") String procedureName,
        @JsonProperty("insurer_name") String insurerName,
        @JsonProperty("clinical_notes") String clinicalNotes,
        @JsonProperty("requested_by") String requestedBy
) {}
