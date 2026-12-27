export type UserRole = 'COORDINATOR' | 'REVIEWER';

export type CaseStatus =
  | 'DRAFT'
  | 'SUBMITTED'
  | 'APPROVED'
  | 'REJECTED'
  | 'INFO_REQUESTED';

export type AnalysisStatus = 'NONE' | 'PENDING' | 'COMPLETED' | 'FAILED';

export interface AuthUser {
  id: number;
  username: string;
  fullName: string;
  role: UserRole;
}

export interface Patient {
  id: number;
  mrn: string;
  fullName: string;
  dob: string;
  insurerName: string;
  memberId: string;
}

export type CriterionStatus = 'met' | 'not_met' | 'unclear';

export interface CriterionInput {
  criterionCode: string;
  criterionLabel: string;
  met: boolean;
  status?: CriterionStatus;
  supportingQuote: string;
  policyPassage?: string | null;
}

export interface AiAnalysisResponse {
  policyId: string;
  mode: 'mock' | 'llm';
  mockNotice: string | null;
  criteria: CriterionInput[];
  draftRequest: string;
}

export interface CriterionResult extends CriterionInput {
  id: number;
}

export interface AuditLog {
  id: number;
  actorUsername: string;
  actorRole: string;
  action: string;
  details: string;
  createdAt: string;
}

export interface RequirementCheckResponse {
  procedureCode: string;
  procedureName: string;
  insurerName: string;
  priorAuthRequired: boolean;
  policyReference: string;
  reason: string;
  policyCriteria: CriterionInput[];
}

export interface CaseSummary {
  id: number;
  caseNumber: string;
  patientId: number;
  patientName: string;
  patientMrn: string;
  procedureCode: string;
  procedureName: string;
  insurerName: string;
  priorAuthRequired: boolean;
  status: CaseStatus;
  updatedAt: string;
  submittedAt: string | null;
  decidedAt: string | null;
}

export interface CaseDetail {
  id: number;
  caseNumber: string;
  patient: Patient;
  procedureCode: string;
  procedureName: string;
  insurerName: string;
  priorAuthRequired: boolean;
  clinicalNotes: string;
  draftRequest: string;
  status: CaseStatus;
  decisionNotes: string | null;
  createdByUsername: string | null;
  decidedByUsername: string | null;
  createdAt: string;
  updatedAt: string;
  submittedAt: string | null;
  decidedAt: string | null;
  analysisRequestId: string | null;
  analysisStatus: AnalysisStatus;
  analysisMode: string | null;
  analysisError: string | null;
  criteriaResults: CriterionResult[];
  auditLogs: AuditLog[];
}
