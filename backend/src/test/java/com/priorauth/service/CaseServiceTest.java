package com.priorauth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.priorauth.domain.*;
import com.priorauth.dto.*;
import com.priorauth.repository.AuditLogRepository;
import com.priorauth.repository.PatientRepository;
import com.priorauth.repository.PriorAuthCaseRepository;
import com.priorauth.repository.ProcessedKafkaEventRepository;
import com.priorauth.repository.UserAccountRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class CaseServiceTest {

    @Mock
    private PriorAuthCaseRepository caseRepository;
    @Mock
    private PatientRepository patientRepository;
    @Mock
    private UserAccountRepository userRepository;
    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private ProcessedKafkaEventRepository processedEventRepository;
    @Mock
    private AiServiceClient aiServiceClient;
    @Mock
    private CaseAnalysisKafkaProducer kafkaProducer;

    private CaseService caseService;
    private UserAccount coordinator;
    private UserAccount reviewer;
    private Patient patient;

    @BeforeEach
    void setUp() {
        caseService = new CaseService(
                caseRepository,
                patientRepository,
                userRepository,
                auditLogRepository,
                processedEventRepository,
                new PriorAuthRuleService(),
                aiServiceClient,
                kafkaProducer
        );

        coordinator = new UserAccount();
        ReflectionTestUtils.setField(coordinator, "id", 1L);
        coordinator.setUsername("coordinator");
        coordinator.setRole(UserRole.COORDINATOR);

        reviewer = new UserAccount();
        ReflectionTestUtils.setField(reviewer, "id", 2L);
        reviewer.setUsername("reviewer");
        reviewer.setRole(UserRole.REVIEWER);

        patient = new Patient();
        ReflectionTestUtils.setField(patient, "id", 10L);
        patient.setMrn("SYN-1001");
        patient.setFullName("Jordan Mercer");
        patient.setDob(LocalDate.of(1984, 5, 14));
        patient.setInsurerName("Apex Health Plan");
        patient.setMemberId("APX-884120");
    }

    @Test
    void createCaseSetsPriorAuthRequiredForKneeMriAndLogsAudit() {
        when(userRepository.findByUsername("coordinator")).thenReturn(Optional.of(coordinator));
        when(patientRepository.findById(10L)).thenReturn(Optional.of(patient));
        when(caseRepository.save(any(PriorAuthCase.class))).thenAnswer(inv -> {
            PriorAuthCase c = inv.getArgument(0);
            ReflectionTestUtils.setField(c, "id", 100L);
            return c;
        });
        when(caseRepository.findById(100L)).thenAnswer(inv -> {
            PriorAuthCase c = new PriorAuthCase();
            ReflectionTestUtils.setField(c, "id", 100L);
            c.setCaseNumber("PA-2026-TEST01");
            c.setPatient(patient);
            c.setProcedureCode("73721");
            c.setProcedureName("Knee MRI without contrast");
            c.setInsurerName("Apex Health Plan");
            c.setPriorAuthRequired(true);
            c.setClinicalNotes("6 weeks PT failed");
            c.setStatus(CaseStatus.DRAFT);
            c.setCreatedBy(coordinator);
            return Optional.of(c);
        });
        when(auditLogRepository.findByPriorAuthCaseIdOrderByCreatedAtDesc(100L)).thenReturn(List.of());

        CaseCreateRequest req = new CaseCreateRequest(
                10L, "73721", "Knee MRI without contrast", "Apex Health Plan",
                "6 weeks PT failed", "Draft request", List.of()
        );

        CaseDetailDto created = caseService.createCase(req, "coordinator");

        assertThat(created.priorAuthRequired()).isTrue();
        assertThat(created.status()).isEqualTo(CaseStatus.DRAFT);

        ArgumentCaptor<AuditLogEntry> auditCaptor = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getAction()).isEqualTo("CASE_CREATED");
    }

    @Test
    void submitCaseTransitionsDraftToSubmitted() {
        PriorAuthCase draft = new PriorAuthCase();
        ReflectionTestUtils.setField(draft, "id", 101L);
        draft.setCaseNumber("PA-2026-101");
        draft.setPatient(patient);
        draft.setProcedureCode("73721");
        draft.setProcedureName("Knee MRI without contrast");
        draft.setInsurerName("Apex Health Plan");
        draft.setPriorAuthRequired(true);
        draft.setClinicalNotes("Notes");
        draft.setStatus(CaseStatus.DRAFT);

        when(userRepository.findByUsername("coordinator")).thenReturn(Optional.of(coordinator));
        when(caseRepository.findById(101L)).thenReturn(Optional.of(draft));
        when(caseRepository.save(any(PriorAuthCase.class))).thenAnswer(inv -> inv.getArgument(0));
        when(auditLogRepository.findByPriorAuthCaseIdOrderByCreatedAtDesc(101L)).thenReturn(List.of());

        CaseDetailDto submitted = caseService.submitCase(101L, "coordinator");

        assertThat(submitted.status()).isEqualTo(CaseStatus.SUBMITTED);
        assertThat(submitted.submittedAt()).isNotNull();
    }

    @Test
    void decideCaseRejectsDraftCaseWithConflict() {
        PriorAuthCase draft = new PriorAuthCase();
        ReflectionTestUtils.setField(draft, "id", 102L);
        draft.setStatus(CaseStatus.DRAFT);

        when(userRepository.findByUsername("reviewer")).thenReturn(Optional.of(reviewer));
        when(caseRepository.findById(102L)).thenReturn(Optional.of(draft));

        CaseDecisionRequest req = new CaseDecisionRequest(CaseStatus.APPROVED, "Looks good");

        assertThatThrownBy(() -> caseService.decideCase(102L, req, "reviewer"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Only SUBMITTED cases can be decided");
    }

    @Test
    void applyAsyncAnalysisResultIgnoresDuplicateRequestId() {
        when(processedEventRepository.existsById("req-dup-1")).thenReturn(true);

        CaseAnalysisCompletedEvent event = new CaseAnalysisCompletedEvent(
                "req-dup-1", 101L, "COMPLETED", "APX-RAD-2026-01", "mock", null, List.of(), "Draft", null
        );

        caseService.applyAsyncAnalysisResult(event);

        verify(caseRepository, org.mockito.Mockito.never()).save(any());
        verify(auditLogRepository, org.mockito.Mockito.never()).save(any());
    }
}
