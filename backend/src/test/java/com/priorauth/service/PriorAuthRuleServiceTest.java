package com.priorauth.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.priorauth.dto.RequirementCheckResponse;
import org.junit.jupiter.api.Test;

class PriorAuthRuleServiceTest {

    private final PriorAuthRuleService ruleService = new PriorAuthRuleService();

    @Test
    void kneeMriCpt73721RequiresPriorAuth() {
        RequirementCheckResponse response = ruleService.evaluateRequirement(
                "73721", "Knee MRI without contrast", "Apex Health Plan");

        assertThat(response.priorAuthRequired()).isTrue();
        assertThat(response.policyReference()).isEqualTo("APX-RAD-2026-01");
        assertThat(response.policyCriteria()).hasSize(3);
    }

    @Test
    void kneeMriByNameRequiresPriorAuth() {
        RequirementCheckResponse response = ruleService.evaluateRequirement(
                "99999", "Right Knee MRI", "Apex Health Plan");

        assertThat(response.priorAuthRequired()).isTrue();
    }

    @Test
    void unrelatedProcedureDoesNotRequirePriorAuthInPhase1() {
        RequirementCheckResponse response = ruleService.evaluateRequirement(
                "71046", "Chest X-Ray", "Apex Health Plan");

        assertThat(response.priorAuthRequired()).isFalse();
        assertThat(response.policyCriteria()).isEmpty();
    }
}
