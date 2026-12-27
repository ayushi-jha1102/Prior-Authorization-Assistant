package com.priorauth.controller;

import com.priorauth.domain.CaseStatus;
import com.priorauth.dto.*;
import com.priorauth.service.CaseService;
import com.priorauth.service.PriorAuthRuleService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cases")
public class CaseController {

    private final CaseService caseService;
    private final PriorAuthRuleService ruleService;

    public CaseController(CaseService caseService, PriorAuthRuleService ruleService) {
        this.caseService = caseService;
        this.ruleService = ruleService;
    }

    @GetMapping("/check-requirement")
    public RequirementCheckResponse checkRequirement(
            @RequestParam(defaultValue = "73721") String procedureCode,
            @RequestParam(defaultValue = "Knee MRI without contrast") String procedureName,
            @RequestParam(defaultValue = "Apex Health Plan") String insurerName
    ) {
        return ruleService.evaluateRequirement(procedureCode, procedureName, insurerName);
    }

    @GetMapping
    public List<CaseSummaryDto> listCases(@RequestParam(required = false) CaseStatus status) {
        return caseService.listCases(status);
    }

    @GetMapping("/{id}")
    public CaseDetailDto getCase(@PathVariable Long id) {
        return caseService.getCase(id);
    }

    @GetMapping("/{id}/audit")
    public List<AuditLogDto> getAuditLogs(@PathVariable Long id) {
        return caseService.getAuditLogs(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('COORDINATOR')")
    public CaseDetailDto createCase(@Valid @RequestBody CaseCreateRequest request, Authentication auth) {
        return caseService.createCase(request, auth.getName());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('COORDINATOR')")
    public CaseDetailDto updateCase(
            @PathVariable Long id,
            @Valid @RequestBody CaseUpdateRequest request,
            Authentication auth
    ) {
        return caseService.updateCase(id, request, auth.getName());
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('COORDINATOR')")
    public CaseDetailDto submitCase(@PathVariable Long id, Authentication auth) {
        return caseService.submitCase(id, auth.getName());
    }

    @PostMapping("/analyze-preview")
    @PreAuthorize("hasRole('COORDINATOR')")
    public AiAnalysisResponse analyzePreview(@Valid @RequestBody AiAnalyzePreviewRequest request) {
        return caseService.analyzePreview(request);
    }

    @PostMapping("/{id}/analyze")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('COORDINATOR')")
    public CaseDetailDto analyzeCase(@PathVariable Long id, Authentication auth) {
        return caseService.requestAsyncAnalysis(id, auth.getName());
    }

    @PostMapping("/{id}/decide")
    @PreAuthorize("hasRole('REVIEWER')")
    public CaseDetailDto decideCase(
            @PathVariable Long id,
            @Valid @RequestBody CaseDecisionRequest request,
            Authentication auth
    ) {
        return caseService.decideCase(id, request, auth.getName());
    }
}
