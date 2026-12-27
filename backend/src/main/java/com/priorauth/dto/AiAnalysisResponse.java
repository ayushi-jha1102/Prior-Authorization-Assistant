package com.priorauth.dto;

import java.util.List;

public record AiAnalysisResponse(
        String policyId,
        String mode,
        String mockNotice,
        List<CriterionInputDto> criteria,
        String draftRequest
) {}
