package com.priorauth.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "criteria_results")
public class CriterionResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id", nullable = false)
    private PriorAuthCase priorAuthCase;

    @Column(name = "criterion_code", nullable = false, length = 50)
    private String criterionCode;

    @Column(name = "criterion_label", nullable = false, length = 255)
    private String criterionLabel;

    @Column(nullable = false)
    private boolean met;

    @Column(nullable = false, length = 20)
    private String status = "not_met";

    @Column(name = "supporting_quote", columnDefinition = "TEXT")
    private String supportingQuote;

    @Column(name = "policy_passage", columnDefinition = "TEXT")
    private String policyPassage;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    public Long getId() {
        return id;
    }

    public PriorAuthCase getPriorAuthCase() {
        return priorAuthCase;
    }

    public void setPriorAuthCase(PriorAuthCase priorAuthCase) {
        this.priorAuthCase = priorAuthCase;
    }

    public String getCriterionCode() {
        return criterionCode;
    }

    public void setCriterionCode(String criterionCode) {
        this.criterionCode = criterionCode;
    }

    public String getCriterionLabel() {
        return criterionLabel;
    }

    public void setCriterionLabel(String criterionLabel) {
        this.criterionLabel = criterionLabel;
    }

    public boolean isMet() {
        return met;
    }

    public void setMet(boolean met) {
        this.met = met;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getSupportingQuote() {
        return supportingQuote;
    }

    public void setSupportingQuote(String supportingQuote) {
        this.supportingQuote = supportingQuote;
    }

    public String getPolicyPassage() {
        return policyPassage;
    }

    public void setPolicyPassage(String policyPassage) {
        this.policyPassage = policyPassage;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
