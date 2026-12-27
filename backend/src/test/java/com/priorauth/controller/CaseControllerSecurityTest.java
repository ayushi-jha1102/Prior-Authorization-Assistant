package com.priorauth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.priorauth.domain.CaseStatus;
import com.priorauth.dto.CaseDetailDto;
import com.priorauth.dto.PatientDto;
import com.priorauth.security.SecurityConfig;
import com.priorauth.service.CaseService;
import com.priorauth.service.PriorAuthRuleService;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CaseController.class)
@Import(SecurityConfig.class)
class CaseControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CaseService caseService;

    @MockBean
    private PriorAuthRuleService ruleService;

    private CaseDetailDto sampleDetail(CaseStatus status) {
        return new CaseDetailDto(
                1L,
                "PA-2026-0001",
                new PatientDto(1L, "SYN-1001", "Jordan Mercer", LocalDate.of(1984, 5, 14), "Apex Health Plan", "APX-884120"),
                "73721",
                "Knee MRI without contrast",
                "Apex Health Plan",
                true,
                "6 weeks PT failed",
                "Draft request",
                status,
                null,
                "coordinator",
                null,
                OffsetDateTime.now(),
                OffsetDateTime.now(),
                null,
                null,
                List.of(),
                List.of()
        );
    }

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        mockMvc.perform(get("/api/cases"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "coordinator", roles = "COORDINATOR")
    void coordinatorCanCreateCaseButCannotDecide() throws Exception {
        when(caseService.createCase(any(), eq("coordinator"))).thenReturn(sampleDetail(CaseStatus.DRAFT));

        String createBody = """
                {
                  "patientId": 1,
                  "procedureCode": "73721",
                  "procedureName": "Knee MRI without contrast",
                  "insurerName": "Apex Health Plan",
                  "clinicalNotes": "Persistent knee pain for 6 weeks",
                  "draftRequest": "Requesting Knee MRI",
                  "criteriaResults": []
                }
                """;

        mockMvc.perform(post("/api/cases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated());

        String decideBody = """
                {
                  "decision": "APPROVED",
                  "decisionNotes": "Approved"
                }
                """;

        mockMvc.perform(post("/api/cases/1/decide")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decideBody))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "reviewer", roles = "REVIEWER")
    void reviewerCanDecideCaseButCannotCreate() throws Exception {
        when(caseService.decideCase(eq(1L), any(), eq("reviewer"))).thenReturn(sampleDetail(CaseStatus.APPROVED));

        String decideBody = """
                {
                  "decision": "APPROVED",
                  "decisionNotes": "Meets criteria"
                }
                """;

        mockMvc.perform(post("/api/cases/1/decide")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decideBody))
                .andExpect(status().isOk());

        String createBody = """
                {
                  "patientId": 1,
                  "procedureCode": "73721",
                  "procedureName": "Knee MRI without contrast",
                  "insurerName": "Apex Health Plan",
                  "clinicalNotes": "Persistent knee pain for 6 weeks"
                }
                """;

        mockMvc.perform(post("/api/cases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden());
    }
}
