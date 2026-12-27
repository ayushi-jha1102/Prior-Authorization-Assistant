package com.priorauth.service;

import com.priorauth.dto.CriterionInputDto;
import com.priorauth.dto.RequirementCheckResponse;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class PriorAuthRuleService {

    public static final String KNEE_MRI_CPT = "73721";
    public static final String DEFAULT_INSURER = "Apex Health Plan";

    /**
     * Phase 1 deterministic prior-authorization rule:
     * Knee MRI (CPT 73721 or name containing "knee mri") requires prior approval
     * under Apex Health Plan policy APX-RAD-2026-01.
     */
    public RequirementCheckResponse evaluateRequirement(String procedureCode, String procedureName, String insurerName) {
        String normalizedCode = procedureCode == null ? "" : procedureCode.trim();
        String normalizedName = procedureName == null ? "" : procedureName.trim().toLowerCase();
        String normalizedInsurer = (insurerName == null || insurerName.isBlank()) ? DEFAULT_INSURER : insurerName.trim();

        boolean isKneeMri = KNEE_MRI_CPT.equalsIgnoreCase(normalizedCode) || normalizedName.contains("knee mri");
        if (isKneeMri) {
            return new RequirementCheckResponse(
                    normalizedCode.isEmpty() ? KNEE_MRI_CPT : normalizedCode,
                    (procedureName == null || procedureName.isBlank()) ? "Knee MRI without contrast" : procedureName.trim(),
                    normalizedInsurer,
                    true,
                    "APX-RAD-2026-01",
                    "Knee MRI (CPT 73721) requires prior authorization for " + normalizedInsurer + ".",
                    defaultKneeMriCriteria()
            );
        }

        return new RequirementCheckResponse(
                normalizedCode,
                procedureName == null ? "" : procedureName.trim(),
                normalizedInsurer,
                false,
                "APX-GEN-2026-00",
                "No prior authorization rule matched for this procedure in Phase 1.",
                List.of()
        );
    }

    public List<CriterionInputDto> defaultKneeMriCriteria() {
        return List.of(
                new CriterionInputDto(
                        "CONSERVATIVE_TX",
                        "At least 4-6 weeks of conservative therapy (PT, NSAIDs, or activity modification)",
                        false,
                        ""
                ),
                new CriterionInputDto(
                        "BASELINE_XRAY",
                        "Baseline plain radiographs performed prior to MRI",
                        false,
                        ""
                ),
                new CriterionInputDto(
                        "CLINICAL_FINDING",
                        "Persistent pain, mechanical symptoms, or positive physical exam finding",
                        false,
                        ""
                )
        );
    }
}
