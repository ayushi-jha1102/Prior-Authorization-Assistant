import type {
  AiAnalysisResponse,
  AuthUser,
  CaseDetail,
  CaseStatus,
  CaseSummary,
  CriterionInput,
  Patient,
  RequirementCheckResponse
} from './types';

const API_BASE = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

async function request<T>(path: string, authHeader: string, options: RequestInit = {}): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      Authorization: authHeader,
      ...(options.headers || {})
    }
  });

  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const errBody = await res.json();
      if (errBody?.message) {
        message = errBody.message;
      }
    } catch {
      // ignore non-JSON error body
    }
    throw new Error(message);
  }

  return res.json() as Promise<T>;
}

export function buildBasicAuth(username: string, password: string): string {
  return 'Basic ' + btoa(`${username}:${password}`);
}

export const api = {
  me(authHeader: string) {
    return request<AuthUser>('/api/auth/me', authHeader);
  },

  listPatients(authHeader: string) {
    return request<Patient[]>('/api/patients', authHeader);
  },

  checkRequirement(authHeader: string, procedureCode: string, procedureName: string, insurerName: string) {
    const params = new URLSearchParams({ procedureCode, procedureName, insurerName });
    return request<RequirementCheckResponse>(`/api/cases/check-requirement?${params.toString()}`, authHeader);
  },

  listCases(authHeader: string, status?: CaseStatus) {
    const query = status ? `?status=${encodeURIComponent(status)}` : '';
    return request<CaseSummary[]>(`/api/cases${query}`, authHeader);
  },

  getCase(authHeader: string, id: number) {
    return request<CaseDetail>(`/api/cases/${id}`, authHeader);
  },

  createCase(
    authHeader: string,
    payload: {
      patientId: number;
      procedureCode: string;
      procedureName: string;
      insurerName: string;
      clinicalNotes: string;
      draftRequest: string;
      criteriaResults: CriterionInput[];
    }
  ) {
    return request<CaseDetail>('/api/cases', authHeader, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
  },

  updateCase(
    authHeader: string,
    id: number,
    payload: {
      procedureCode: string;
      procedureName: string;
      insurerName: string;
      clinicalNotes: string;
      draftRequest: string;
      criteriaResults: CriterionInput[];
    }
  ) {
    return request<CaseDetail>(`/api/cases/${id}`, authHeader, {
      method: 'PUT',
      body: JSON.stringify(payload)
    });
  },

  submitCase(authHeader: string, id: number) {
    return request<CaseDetail>(`/api/cases/${id}/submit`, authHeader, {
      method: 'POST'
    });
  },

  decideCase(authHeader: string, id: number, decision: CaseStatus, decisionNotes: string) {
    return request<CaseDetail>(`/api/cases/${id}/decide`, authHeader, {
      method: 'POST',
      body: JSON.stringify({ decision, decisionNotes })
    });
  },

  analyzePreview(
    authHeader: string,
    payload: {
      patientId: number;
      procedureCode: string;
      procedureName: string;
      insurerName: string;
      clinicalNotes: string;
    }
  ) {
    return request<AiAnalysisResponse>('/api/cases/analyze-preview', authHeader, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
  },

  analyzeCase(authHeader: string, id: number) {
    return request<AiAnalysisResponse>(`/api/cases/${id}/analyze`, authHeader, {
      method: 'POST'
    });
  }
};
