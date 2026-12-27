package com.priorauth.dto;

import java.util.List;

public record RequirementCheckResponse(
        String procedureCode,
        String procedureName,
        String insurerName,
        boolean priorAuthRequired,
        String policyReference,
        String reason,
        List<CriterionInputDto> policyCriteria
) {}
