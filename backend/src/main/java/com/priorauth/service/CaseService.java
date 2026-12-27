package com.priorauth.service;

import com.priorauth.domain.*;
import com.priorauth.dto.*;
import com.priorauth.repository.AuditLogRepository;
import com.priorauth.repository.PatientRepository;
import com.priorauth.repository.PriorAuthCaseRepository;
import com.priorauth.repository.ProcessedKafkaEventRepository;
import com.priorauth.repository.UserAccountRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CaseService {

    private final PriorAuthCaseRepository caseRepository;
    private final PatientRepository patientRepository;
    private final UserAccountRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final ProcessedKafkaEventRepository processedEventRepository;
    private final PriorAuthRuleService ruleService;
    private final AiServiceClient aiServiceClient;
    private final CaseAnalysisKafkaProducer kafkaProducer;

    public CaseService(
            PriorAuthCaseRepository caseRepository,
            PatientRepository patientRepository,
            UserAccountRepository userRepository,
            AuditLogRepository auditLogRepository,
            ProcessedKafkaEventRepository processedEventRepository,
            PriorAuthRuleService ruleService,
            AiServiceClient aiServiceClient,
            CaseAnalysisKafkaProducer kafkaProducer
    ) {
        this.caseRepository = caseRepository;
        this.patientRepository = patientRepository;
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.processedEventRepository = processedEventRepository;
        this.ruleService = ruleService;
        this.aiServiceClient = aiServiceClient;
        this.kafkaProducer = kafkaProducer;
    }

    @Transactional(readOnly = true)
    public List<CaseSummaryDto> listCases(CaseStatus statusFilter) {
        List<PriorAuthCase> cases = statusFilter == null
                ? caseRepository.findAllByOrderByUpdatedAtDesc()
                : caseRepository.findByStatusOrderByUpdatedAtDesc(statusFilter);
        return cases.stream().map(this::toSummaryDto).toList();
    }

    @Transactional(readOnly = true)
    public CaseDetailDto getCase(Long id) {
        PriorAuthCase entity = findCaseOrThrow(id);
        List<AuditLogEntry> logs = auditLogRepository.findByPriorAuthCaseIdOrderByCreatedAtDesc(id);
        return toDetailDto(entity, logs);
    }

    @Transactional(readOnly = true)
    public List<AuditLogDto> getAuditLogs(Long caseId) {
        findCaseOrThrow(caseId);
        return auditLogRepository.findByPriorAuthCaseIdOrderByCreatedAtDesc(caseId)
                .stream()
                .map(this::toAuditDto)
                .toList();
    }

    @Transactional
    public CaseDetailDto createCase(CaseCreateRequest request, String username) {
        UserAccount actor = findUserOrThrow(username);
        Patient patient = patientRepository.findById(request.patientId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient not found: " + request.patientId()));

        RequirementCheckResponse check = ruleService.evaluateRequirement(
                request.procedureCode(), request.procedureName(), request.insurerName());

        PriorAuthCase entity = new PriorAuthCase();
        entity.setCaseNumber(generateCaseNumber());
        entity.setPatient(patient);
        entity.setProcedureCode(request.procedureCode().trim());
        entity.setProcedureName(request.procedureName().trim());
        entity.setInsurerName(request.insurerName().trim());
        entity.setPriorAuthRequired(check.priorAuthRequired());
        entity.setClinicalNotes(request.clinicalNotes().trim());
        entity.setDraftRequest(request.draftRequest() != null ? request.draftRequest().trim() : "");
        entity.setStatus(CaseStatus.DRAFT);
        entity.setCreatedBy(actor);
        entity.setUpdatedAt(OffsetDateTime.now());

        List<CriterionInputDto> criteriaInputs = (request.criteriaResults() == null || request.criteriaResults().isEmpty())
                ? check.policyCriteria()
                : request.criteriaResults();
        entity.replaceCriteriaResults(toCriterionEntities(criteriaInputs));

        PriorAuthCase saved = caseRepository.save(entity);
        recordAudit(saved, actor, "CASE_CREATED",
                "Created case " + saved.getCaseNumber() + " for CPT " + saved.getProcedureCode()
                        + " (prior auth required: " + saved.isPriorAuthRequired() + ")");

        return getCase(saved.getId());
    }

    @Transactional
    public CaseDetailDto updateCase(Long id, CaseUpdateRequest request, String username) {
        UserAccount actor = findUserOrThrow(username);
        PriorAuthCase entity = findCaseOrThrow(id);

        if (entity.getStatus() != CaseStatus.DRAFT && entity.getStatus() != CaseStatus.INFO_REQUESTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only DRAFT or INFO_REQUESTED cases can be edited.");
        }

        RequirementCheckResponse check = ruleService.evaluateRequirement(
                request.procedureCode(), request.procedureName(), request.insurerName());

        entity.setProcedureCode(request.procedureCode().trim());
        entity.setProcedureName(request.procedureName().trim());
        entity.setInsurerName(request.insurerName().trim());
        entity.setPriorAuthRequired(check.priorAuthRequired());
        entity.setClinicalNotes(request.clinicalNotes().trim());
        entity.setDraftRequest(request.draftRequest() != null ? request.draftRequest().trim() : "");
        entity.setUpdatedAt(OffsetDateTime.now());

        if (request.criteriaResults() != null) {
            entity.replaceCriteriaResults(toCriterionEntities(request.criteriaResults()));
        }

        PriorAuthCase saved = caseRepository.save(entity);
        recordAudit(saved, actor, "CASE_UPDATED", "Updated case details and criteria evidence.");

        return getCase(saved.getId());
    }

    @Transactional
    public CaseDetailDto submitCase(Long id, String username) {
        UserAccount actor = findUserOrThrow(username);
        PriorAuthCase entity = findCaseOrThrow(id);

        if (entity.getStatus() != CaseStatus.DRAFT && entity.getStatus() != CaseStatus.INFO_REQUESTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only DRAFT or INFO_REQUESTED cases can be submitted.");
        }

        OffsetDateTime now = OffsetDateTime.now();
        entity.setStatus(CaseStatus.SUBMITTED);
        entity.setSubmittedAt(now);
        entity.setUpdatedAt(now);

        PriorAuthCase saved = caseRepository.save(entity);
        recordAudit(saved, actor, "CASE_SUBMITTED", "Submitted case " + saved.getCaseNumber() + " for reviewer decision.");

        return getCase(saved.getId());
    }

    @Transactional
    public CaseDetailDto decideCase(Long id, CaseDecisionRequest request, String username) {
        UserAccount actor = findUserOrThrow(username);
        PriorAuthCase entity = findCaseOrThrow(id);

        if (entity.getStatus() != CaseStatus.SUBMITTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only SUBMITTED cases can be decided by a reviewer.");
        }

        if (request.decision() != CaseStatus.APPROVED
                && request.decision() != CaseStatus.REJECTED
                && request.decision() != CaseStatus.INFO_REQUESTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Decision must be APPROVED, REJECTED, or INFO_REQUESTED.");
        }

        OffsetDateTime now = OffsetDateTime.now();
        entity.setStatus(request.decision());
        entity.setDecisionNotes(request.decisionNotes().trim());
        entity.setDecidedBy(actor);
        entity.setDecidedAt(now);
        entity.setUpdatedAt(now);

        PriorAuthCase saved = caseRepository.save(entity);
        recordAudit(saved, actor, "CASE_DECIDED",
                "Decision: " + request.decision().name() + ". " + request.decisionNotes().trim());

        return getCase(saved.getId());
    }

    @Transactional(readOnly = true)
    public AiAnalysisResponse analyzePreview(AiAnalyzePreviewRequest request) {
        Patient patient = patientRepository.findById(request.patientId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient not found: " + request.patientId()));
        return aiServiceClient.analyze(
                patient.getFullName(),
                patient.getMemberId(),
                request.procedureCode(),
                request.procedureName(),
                request.insurerName(),
                request.clinicalNotes()
        );
    }

    @Transactional
    public CaseDetailDto requestAsyncAnalysis(Long id, String username) {
        UserAccount actor = findUserOrThrow(username);
        PriorAuthCase entity = findCaseOrThrow(id);

        if (entity.getStatus() != CaseStatus.DRAFT && entity.getStatus() != CaseStatus.INFO_REQUESTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only DRAFT or INFO_REQUESTED cases can be analyzed.");
        }

        String requestId = UUID.randomUUID().toString();
        entity.setAnalysisRequestId(requestId);
        entity.setAnalysisStatus(AnalysisStatus.PENDING);
        entity.setAnalysisError(null);
        entity.setUpdatedAt(OffsetDateTime.now());
        caseRepository.save(entity);

        kafkaProducer.publishAnalysisRequested(new CaseAnalysisRequestedEvent(
                requestId,
                entity.getId(),
                entity.getPatient().getFullName(),
                entity.getPatient().getMemberId(),
                entity.getProcedureCode(),
                entity.getProcedureName(),
                entity.getInsurerName(),
                entity.getClinicalNotes(),
                actor.getUsername()
        ));

        recordAudit(entity, actor, "AI_ANALYSIS_REQUESTED",
                "Queued async AI analysis via Kafka (requestId=" + requestId + ")");

        return getCase(entity.getId());
    }

    @Transactional
    public void applyAsyncAnalysisResult(CaseAnalysisCompletedEvent event) {
        if (event.requestId() == null || event.caseId() == null) {
            return;
        }
        if (processedEventRepository.existsById(event.requestId())) {
            return;
        }
        processedEventRepository.save(new ProcessedKafkaEvent(event.requestId(), "case.analysis.completed"));

        PriorAuthCase entity = caseRepository.findById(event.caseId()).orElse(null);
        if (entity == null) {
            return;
        }

        if ("FAILED".equalsIgnoreCase(event.status())) {
            entity.setAnalysisStatus(AnalysisStatus.FAILED);
            entity.setAnalysisError(event.errorMessage() != null ? event.errorMessage() : "AI analysis failed.");
            entity.setUpdatedAt(OffsetDateTime.now());
            caseRepository.save(entity);
            recordSystemAudit(entity, "AI_ANALYSIS_FAILED", entity.getAnalysisError());
            return;
        }

        List<CriterionInputDto> criteriaInputs = event.criteria() == null
                ? List.of()
                : event.criteria().stream()
                .map(c -> new CriterionInputDto(
                        c.criterionCode(),
                        c.criterionLabel(),
                        "met".equalsIgnoreCase(c.status()),
                        c.supportingQuote(),
                        c.status(),
                        c.policyPassage()
                ))
                .toList();

        entity.replaceCriteriaResults(toCriterionEntities(criteriaInputs));
        if (event.draftRequest() != null && !event.draftRequest().isBlank()) {
            entity.setDraftRequest(event.draftRequest().trim());
        }
        entity.setAnalysisStatus(AnalysisStatus.COMPLETED);
        entity.setAnalysisMode(event.mode());
        entity.setAnalysisError(null);
        entity.setUpdatedAt(OffsetDateTime.now());
        caseRepository.save(entity);

        recordSystemAudit(entity, "AI_ANALYZED",
                "Completed async AI policy analysis (" + event.mode() + " mode) for " + event.policyId());
    }

    private PriorAuthCase findCaseOrThrow(Long id) {
        return caseRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Case not found: " + id));
    }

    private UserAccount findUserOrThrow(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found: " + username));
    }

    private void recordAudit(PriorAuthCase priorAuthCase, UserAccount actor, String action, String details) {
        AuditLogEntry entry = new AuditLogEntry();
        entry.setPriorAuthCase(priorAuthCase);
        entry.setActorUsername(actor.getUsername());
        entry.setActorRole(actor.getRole().name());
        entry.setAction(action);
        entry.setDetails(details);
        auditLogRepository.save(entry);
    }

    private void recordSystemAudit(PriorAuthCase priorAuthCase, String action, String details) {
        AuditLogEntry entry = new AuditLogEntry();
        entry.setPriorAuthCase(priorAuthCase);
        entry.setActorUsername("ai-service");
        entry.setActorRole("SYSTEM");
        entry.setAction(action);
        entry.setDetails(details);
        auditLogRepository.save(entry);
    }

    private List<CriterionResult> toCriterionEntities(List<CriterionInputDto> inputs) {
        return inputs.stream().map(input -> {
            CriterionResult result = new CriterionResult();
            result.setCriterionCode(input.criterionCode().trim());
            result.setCriterionLabel(input.criterionLabel().trim());
            String normalizedStatus = (input.status() == null || input.status().isBlank())
                    ? (input.met() ? "met" : "not_met")
                    : input.status().trim().toLowerCase();
            result.setStatus(normalizedStatus);
            result.setMet("met".equals(normalizedStatus));
            result.setSupportingQuote(input.supportingQuote() != null ? input.supportingQuote().trim() : "");
            result.setPolicyPassage(input.policyPassage() != null ? input.policyPassage().trim() : null);
            return result;
        }).toList();
    }

    private String generateCaseNumber() {
        return "PA-2026-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    private CaseSummaryDto toSummaryDto(PriorAuthCase entity) {
        return new CaseSummaryDto(
                entity.getId(),
                entity.getCaseNumber(),
                entity.getPatient().getId(),
                entity.getPatient().getFullName(),
                entity.getPatient().getMrn(),
                entity.getProcedureCode(),
                entity.getProcedureName(),
                entity.getInsurerName(),
                entity.isPriorAuthRequired(),
                entity.getStatus(),
                entity.getUpdatedAt(),
                entity.getSubmittedAt(),
                entity.getDecidedAt()
        );
    }

    private CaseDetailDto toDetailDto(PriorAuthCase entity, List<AuditLogEntry> logs) {
        Patient p = entity.getPatient();
        PatientDto patientDto = new PatientDto(
                p.getId(), p.getMrn(), p.getFullName(), p.getDob(), p.getInsurerName(), p.getMemberId()
        );
        List<CriterionResultDto> criteriaDtos = entity.getCriteriaResults().stream()
                .map(c -> new CriterionResultDto(
                        c.getId(),
                        c.getCriterionCode(),
                        c.getCriterionLabel(),
                        c.isMet(),
                        c.getStatus(),
                        c.getSupportingQuote(),
                        c.getPolicyPassage()))
                .toList();
        List<AuditLogDto> auditDtos = logs.stream().map(this::toAuditDto).toList();

        return new CaseDetailDto(
                entity.getId(),
                entity.getCaseNumber(),
                patientDto,
                entity.getProcedureCode(),
                entity.getProcedureName(),
                entity.getInsurerName(),
                entity.isPriorAuthRequired(),
                entity.getClinicalNotes(),
                entity.getDraftRequest(),
                entity.getStatus(),
                entity.getDecisionNotes(),
                entity.getCreatedBy() != null ? entity.getCreatedBy().getUsername() : null,
                entity.getDecidedBy() != null ? entity.getDecidedBy().getUsername() : null,
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getSubmittedAt(),
                entity.getDecidedAt(),
                entity.getAnalysisRequestId(),
                entity.getAnalysisStatus(),
                entity.getAnalysisMode(),
                entity.getAnalysisError(),
                criteriaDtos,
                auditDtos
        );
    }

    private AuditLogDto toAuditDto(AuditLogEntry log) {
        return new AuditLogDto(
                log.getId(),
                log.getActorUsername(),
                log.getActorRole(),
                log.getAction(),
                log.getDetails(),
                log.getCreatedAt()
        );
    }
}
