import { useEffect, useState } from 'react';
import { api, buildBasicAuth } from './api';
import type {
  AiAnalysisResponse,
  AuthUser,
  CaseDetail,
  CaseStatus,
  CaseSummary,
  CriterionInput,
  CriterionStatus,
  Patient,
  RequirementCheckResponse
} from './types';

type ViewMode = 'list' | 'form' | 'decision';

const STATUS_OPTIONS: Array<{ label: string; value: CaseStatus | 'ALL' }> = [
  { label: 'All', value: 'ALL' },
  { label: 'Draft', value: 'DRAFT' },
  { label: 'Submitted', value: 'SUBMITTED' },
  { label: 'Info Requested', value: 'INFO_REQUESTED' },
  { label: 'Approved', value: 'APPROVED' },
  { label: 'Rejected', value: 'REJECTED' }
];

export default function App() {
  const [authHeader, setAuthHeader] = useState<string>('');
  const [currentUser, setCurrentUser] = useState<AuthUser | null>(null);
  const [username, setUsername] = useState('coordinator');
  const [password, setPassword] = useState('coordinator123');
  const [loginError, setLoginError] = useState('');

  const [view, setView] = useState<ViewMode>('list');
  const [statusFilter, setStatusFilter] = useState<CaseStatus | 'ALL'>('ALL');
  const [cases, setCases] = useState<CaseSummary[]>([]);
  const [patients, setPatients] = useState<Patient[]>([]);
  const [selectedCase, setSelectedCase] = useState<CaseDetail | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  // Case form state
  const [editingCaseId, setEditingCaseId] = useState<number | null>(null);
  const [patientId, setPatientId] = useState<number>(0);
  const [procedureCode, setProcedureCode] = useState('73721');
  const [procedureName, setProcedureName] = useState('Knee MRI without contrast');
  const [insurerName, setInsurerName] = useState('Apex Health Plan');
  const [clinicalNotes, setClinicalNotes] = useState('');
  const [draftRequest, setDraftRequest] = useState('');
  const [criteria, setCriteria] = useState<CriterionInput[]>([]);
  const [ruleCheck, setRuleCheck] = useState<RequirementCheckResponse | null>(null);
  const [aiMeta, setAiMeta] = useState<Pick<AiAnalysisResponse, 'mode' | 'mockNotice' | 'policyId'> | null>(null);

  // Reviewer decision state
  const [decisionNotes, setDecisionNotes] = useState('');

  useEffect(() => {
    if (!authHeader || !currentUser) return;
    void loadCases();
    void loadPatients();
  }, [authHeader, currentUser, statusFilter]);

  useEffect(() => {
    if (!authHeader || view !== 'form' || !selectedCase || selectedCase.analysisStatus !== 'PENDING') {
      return;
    }

    const timer = window.setInterval(async () => {
      try {
        const updated = await api.getCase(authHeader, selectedCase.id);
        setSelectedCase(updated);
        if (updated.analysisStatus === 'COMPLETED') {
          setCriteria(
            updated.criteriaResults.map((c) => ({
              criterionCode: c.criterionCode,
              criterionLabel: c.criterionLabel,
              met: c.met,
              status: (c.status as CriterionStatus) || (c.met ? 'met' : 'not_met'),
              supportingQuote: c.supportingQuote || '',
              policyPassage: c.policyPassage || null
            }))
          );
          if (updated.draftRequest) {
            setDraftRequest(updated.draftRequest);
          }
          setAiMeta({
            policyId: 'APX-RAD-2026-01',
            mode: updated.analysisMode === 'llm' ? 'llm' : 'mock',
            mockNotice:
              updated.analysisMode === 'mock'
                ? 'MOCK MODE: No LLM_API_KEY set; using deterministic rule-based extraction.'
                : null
          });
          setNotice(`Async Kafka analysis completed (${(updated.analysisMode || 'mock').toUpperCase()} mode).`);
          void loadCases();
        } else if (updated.analysisStatus === 'FAILED') {
          setError(updated.analysisError || 'Async AI analysis failed.');
        }
      } catch {
        // retry on next poll tick
      }
    }, 2000);

    return () => window.clearInterval(timer);
  }, [authHeader, view, selectedCase]);

  async function handleLogin(e: React.FormEvent) {
    e.preventDefault();
    setLoginError('');
    const header = buildBasicAuth(username.trim(), password);
    try {
      const user = await api.me(header);
      setAuthHeader(header);
      setCurrentUser(user);
      setView('list');
    } catch (err) {
      setLoginError(err instanceof Error ? err.message : 'Invalid credentials');
    }
  }

  function handleLogout() {
    setAuthHeader('');
    setCurrentUser(null);
    setCases([]);
    setSelectedCase(null);
    setView('list');
    setError('');
    setNotice('');
  }

  async function loadCases() {
    setLoading(true);
    setError('');
    try {
      const filter = statusFilter === 'ALL' ? undefined : statusFilter;
      const list = await api.listCases(authHeader, filter);
      setCases(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load cases');
    } finally {
      setLoading(false);
    }
  }

  async function loadPatients() {
    try {
      const list = await api.listPatients(authHeader);
      setPatients(list);
      if (list.length > 0 && patientId === 0) {
        setPatientId(list[0].id);
      }
    } catch {
      // handled when opening form if needed
    }
  }

  async function openNewCaseForm() {
    setError('');
    setNotice('');
    setEditingCaseId(null);
    setSelectedCase(null);
    if (patients.length > 0) {
      setPatientId(patients[0].id);
      setInsurerName(patients[0].insurerName);
    }
    setProcedureCode('73721');
    setProcedureName('Knee MRI without contrast');
    setClinicalNotes('');
    setDraftRequest('');
    setAiMeta(null);
    try {
      const check = await api.checkRequirement(
        authHeader,
        '73721',
        'Knee MRI without contrast',
        'Apex Health Plan'
      );
      setRuleCheck(check);
      setCriteria(check.policyCriteria);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to check rule');
    }
    setView('form');
  }

  async function openCase(id: number) {
    setError('');
    setNotice('');
    setLoading(true);
    try {
      const detail = await api.getCase(authHeader, id);
      setSelectedCase(detail);

      const coordinatorCanEdit =
        currentUser?.role === 'COORDINATOR' &&
        (detail.status === 'DRAFT' || detail.status === 'INFO_REQUESTED');

      if (coordinatorCanEdit) {
        setEditingCaseId(detail.id);
        setPatientId(detail.patient.id);
        setProcedureCode(detail.procedureCode);
        setProcedureName(detail.procedureName);
        setInsurerName(detail.insurerName);
        setClinicalNotes(detail.clinicalNotes);
        setDraftRequest(detail.draftRequest || '');
        setCriteria(
          detail.criteriaResults.map((c) => ({
            criterionCode: c.criterionCode,
            criterionLabel: c.criterionLabel,
            met: c.met,
            status: (c.status as CriterionStatus) || (c.met ? 'met' : 'not_met'),
            supportingQuote: c.supportingQuote || '',
            policyPassage: c.policyPassage || null
          }))
        );
        setAiMeta(null);
        const check = await api.checkRequirement(
          authHeader,
          detail.procedureCode,
          detail.procedureName,
          detail.insurerName
        );
        setRuleCheck(check);
        setView('form');
      } else {
        setDecisionNotes(detail.decisionNotes || '');
        setView('decision');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to open case');
    } finally {
      setLoading(false);
    }
  }

  async function handleCheckRule() {
    setError('');
    try {
      const check = await api.checkRequirement(authHeader, procedureCode, procedureName, insurerName);
      setRuleCheck(check);
      if (criteria.length === 0 && check.policyCriteria.length > 0) {
        setCriteria(check.policyCriteria);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to check rule');
    }
  }

  function updateCriterion(index: number, patch: Partial<CriterionInput>) {
    setCriteria((prev) => prev.map((item, idx) => (idx === index ? { ...item, ...patch } : item)));
  }

  async function handleAiAnalyze() {
    setError('');
    setNotice('');
    if (!clinicalNotes.trim()) {
      setError('Enter clinical notes before running AI analysis.');
      return;
    }

    setLoading(true);
    try {
      let targetId = editingCaseId;
      if (targetId === null) {
        const created = await api.createCase(authHeader, {
          patientId,
          procedureCode,
          procedureName,
          insurerName,
          clinicalNotes,
          draftRequest,
          criteriaResults: criteria
        });
        targetId = created.id;
        setEditingCaseId(created.id);
      } else {
        await api.updateCase(authHeader, targetId, {
          procedureCode,
          procedureName,
          insurerName,
          clinicalNotes,
          draftRequest,
          criteriaResults: criteria
        });
      }

      const queued = await api.analyzeCase(authHeader, targetId);
      setSelectedCase(queued);
      setNotice('Queued async AI analysis via Kafka (PENDING)... polling for result.');
      await loadCases();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to queue AI analysis');
    } finally {
      setLoading(false);
    }
  }

  async function handleSaveDraft(submitAfterSave: boolean) {
    setError('');
    setNotice('');
    if (!clinicalNotes.trim()) {
      setError('Clinical notes are required.');
      return;
    }

    setLoading(true);
    try {
      let saved: CaseDetail;
      if (editingCaseId === null) {
        saved = await api.createCase(authHeader, {
          patientId,
          procedureCode,
          procedureName,
          insurerName,
          clinicalNotes,
          draftRequest,
          criteriaResults: criteria
        });
      } else {
        saved = await api.updateCase(authHeader, editingCaseId, {
          procedureCode,
          procedureName,
          insurerName,
          clinicalNotes,
          draftRequest,
          criteriaResults: criteria
        });
      }

      if (submitAfterSave) {
        saved = await api.submitCase(authHeader, saved.id);
        setNotice(`Case ${saved.caseNumber} submitted for reviewer decision.`);
        setSelectedCase(saved);
        setView('decision');
      } else {
        setEditingCaseId(saved.id);
        setSelectedCase(saved);
        setNotice(`Saved draft ${saved.caseNumber}.`);
      }
      await loadCases();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to save case');
    } finally {
      setLoading(false);
    }
  }

  async function handleDecision(decision: CaseStatus) {
    if (!selectedCase) return;
    setError('');
    setNotice('');
    if (!decisionNotes.trim()) {
      setError('Please enter reviewer decision notes before submitting.');
      return;
    }

    setLoading(true);
    try {
      const updated = await api.decideCase(authHeader, selectedCase.id, decision, decisionNotes);
      setSelectedCase(updated);
      setNotice(`Decision recorded: ${updated.status}`);
      await loadCases();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to record decision');
    } finally {
      setLoading(false);
    }
  }

  if (!currentUser) {
    return (
      <div className="login-shell">
        <div className="card login-card">
          <div className="badge-synthetic">Synthetic Demo Data Only</div>
          <h1>Prior Authorization Assistant</h1>
          <p className="muted">Phase 1 — Knee MRI (CPT 73721) &bull; Apex Health Plan</p>

          <form onSubmit={handleLogin} className="stack">
            <label>
              Username
              <input
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                required
              />
            </label>
            <label>
              Password
              <input
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
              />
            </label>
            {loginError && <div className="alert error">{loginError}</div>}
            <button type="submit" className="btn primary">Sign In</button>
          </form>

          <div className="demo-accounts">
            <span className="muted">Quick fill demo logins:</span>
            <div className="row gap-sm">
              <button
                type="button"
                className="btn secondary"
                onClick={() => {
                  setUsername('coordinator');
                  setPassword('coordinator123');
                }}
              >
                Coordinator
              </button>
              <button
                type="button"
                className="btn secondary"
                onClick={() => {
                  setUsername('reviewer');
                  setPassword('reviewer123');
                }}
              >
                Reviewer
              </button>
            </div>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <div>
          <strong>Prior Authorization Assistant</strong>
          <span className="badge-synthetic ml-sm">Synthetic v1</span>
        </div>
        <div className="row gap-md align-center">
          <span className="muted">
            {currentUser.fullName} (<strong>{currentUser.role}</strong>)
          </span>
          <button type="button" className="btn secondary" onClick={handleLogout}>
            Sign Out
          </button>
        </div>
      </header>

      <main className="container">
        {error && <div className="alert error">{error}</div>}
        {notice && <div className="alert success">{notice}</div>}

        {view === 'list' && (
          <section className="card">
            <div className="row space-between align-center mb-md">
              <div>
                <h2>Prior Authorization Cases</h2>
                <p className="muted">Select a case to view, edit, or record a reviewer decision.</p>
              </div>
              {currentUser.role === 'COORDINATOR' && (
                <button type="button" className="btn primary" onClick={openNewCaseForm}>
                  + New Knee MRI Case
                </button>
              )}
            </div>

            <div className="filter-bar mb-md">
              {STATUS_OPTIONS.map((opt) => (
                <button
                  key={opt.value}
                  type="button"
                  className={`chip ${statusFilter === opt.value ? 'active' : ''}`}
                  onClick={() => setStatusFilter(opt.value)}
                >
                  {opt.label}
                </button>
              ))}
            </div>

            {loading ? (
              <p className="muted">Loading cases...</p>
            ) : cases.length === 0 ? (
              <p className="muted">No cases found for this filter.</p>
            ) : (
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Case #</th>
                      <th>Patient</th>
                      <th>Procedure</th>
                      <th>Insurer</th>
                      <th>Prior Auth</th>
                      <th>Status</th>
                      <th>Action</th>
                    </tr>
                  </thead>
                  <tbody>
                    {cases.map((c) => (
                      <tr key={c.id}>
                        <td><strong>{c.caseNumber}</strong></td>
                        <td>
                          {c.patientName}
                          <div className="muted small">{c.patientMrn}</div>
                        </td>
                        <td>
                          {c.procedureName}
                          <div className="muted small">CPT {c.procedureCode}</div>
                        </td>
                        <td>{c.insurerName}</td>
                        <td>
                          <span className={`pill ${c.priorAuthRequired ? 'warn' : 'neutral'}`}>
                            {c.priorAuthRequired ? 'Required' : 'Not Required'}
                          </span>
                        </td>
                        <td>
                          <span className={`pill status-${c.status.toLowerCase()}`}>{c.status}</span>
                        </td>
                        <td>
                          <button
                            type="button"
                            className="btn secondary"
                            onClick={() => openCase(c.id)}
                          >
                            {currentUser.role === 'COORDINATOR' &&
                            (c.status === 'DRAFT' || c.status === 'INFO_REQUESTED')
                              ? 'Edit / Submit'
                              : currentUser.role === 'REVIEWER' && c.status === 'SUBMITTED'
                              ? 'Review & Decide'
                              : 'View'}
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        )}

        {view === 'form' && (
          <section className="stack">
            <div className="row space-between align-center">
              <button type="button" className="btn secondary" onClick={() => setView('list')}>
                &larr; Back to Cases
              </button>
              {selectedCase && (
                <span className={`pill status-${selectedCase.status.toLowerCase()}`}>
                  {selectedCase.caseNumber} &bull; {selectedCase.status}
                </span>
              )}
            </div>

            <div className="card stack">
              <h2>{editingCaseId ? 'Edit Prior Auth Case' : 'New Prior Auth Case'}</h2>

              <div className="grid-2">
                <label>
                  Synthetic Patient
                  <select
                    value={patientId}
                    disabled={editingCaseId !== null}
                    onChange={(e) => {
                      const id = Number(e.target.value);
                      setPatientId(id);
                      const p = patients.find((pt) => pt.id === id);
                      if (p) setInsurerName(p.insurerName);
                    }}
                  >
                    {patients.map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.fullName} ({p.mrn} &bull; {p.memberId})
                      </option>
                    ))}
                  </select>
                </label>

                <label>
                  Insurer
                  <input
                    value={insurerName}
                    onChange={(e) => setInsurerName(e.target.value)}
                  />
                </label>

                <label>
                  Procedure Code (CPT)
                  <input
                    value={procedureCode}
                    onChange={(e) => setProcedureCode(e.target.value)}
                  />
                </label>

                <label>
                  Procedure Name
                  <input
                    value={procedureName}
                    onChange={(e) => setProcedureName(e.target.value)}
                  />
                </label>
              </div>

              <div className="row align-center gap-md">
                <button type="button" className="btn secondary" onClick={handleCheckRule}>
                  Check Prior Auth Rule
                </button>
                <button
                  type="button"
                  className="btn primary"
                  disabled={loading || selectedCase?.analysisStatus === 'PENDING'}
                  onClick={handleAiAnalyze}
                >
                  {selectedCase?.analysisStatus === 'PENDING'
                    ? 'Analyzing via Kafka...'
                    : 'Analyze Notes with AI (Kafka)'}
                </button>
                {ruleCheck && (
                  <div className={`rule-banner ${ruleCheck.priorAuthRequired ? 'required' : 'not-required'}`}>
                    <strong>
                      {ruleCheck.priorAuthRequired ? 'Prior Approval Required' : 'No Prior Approval Required'}
                    </strong>
                    <span>
                      {' '}&mdash; {ruleCheck.reason} ({ruleCheck.policyReference})
                    </span>
                  </div>
                )}
              </div>

              {selectedCase && selectedCase.analysisStatus !== 'NONE' && (
                <div
                  className={`rule-banner ${
                    selectedCase.analysisStatus === 'FAILED'
                      ? 'required'
                      : selectedCase.analysisStatus === 'PENDING'
                      ? 'required'
                      : 'not-required'
                  }`}
                >
                  <strong>Async Analysis Status: {selectedCase.analysisStatus}</strong>
                  {selectedCase.analysisStatus === 'PENDING' && ' — Waiting for Kafka worker result...'}
                  {selectedCase.analysisStatus === 'COMPLETED' &&
                    ` — Completed (${(selectedCase.analysisMode || 'mock').toUpperCase()} mode)`}
                  {selectedCase.analysisStatus === 'FAILED' && ` — ${selectedCase.analysisError || 'Error'}`}
                </div>
              )}

              {aiMeta && aiMeta.mode === 'mock' && (
                <div className="rule-banner required">
                  <strong>MOCK MODE</strong> &mdash; {aiMeta.mockNotice || 'No LLM_API_KEY set.'}
                </div>
              )}

              <label>
                Clinical Notes
                <textarea
                  rows={4}
                  value={clinicalNotes}
                  onChange={(e) => setClinicalNotes(e.target.value)}
                  placeholder="Enter clinical history, conservative therapy duration, exam findings, and X-ray results..."
                />
              </label>

              <div className="stack">
                <h3>Policy Criteria &amp; Supporting Quotes</h3>
                {criteria.map((c, idx) => {
                  const statusVal: CriterionStatus = c.status || (c.met ? 'met' : 'not_met');
                  return (
                    <div key={c.criterionCode} className="criterion-box">
                      <div className="row space-between align-center gap-sm">
                        <span>
                          <strong>{c.criterionCode}</strong>: {c.criterionLabel}
                        </span>
                        <select
                          aria-label={`Status for ${c.criterionCode}`}
                          value={statusVal}
                          onChange={(e) => {
                            const nextStatus = e.target.value as CriterionStatus;
                            updateCriterion(idx, { status: nextStatus, met: nextStatus === 'met' });
                          }}
                        >
                          <option value="met">Met</option>
                          <option value="not_met">Not Met</option>
                          <option value="unclear">Unclear</option>
                        </select>
                      </div>
                      <input
                        value={c.supportingQuote}
                        onChange={(e) => updateCriterion(idx, { supportingQuote: e.target.value })}
                        placeholder="Supporting quote from clinical notes..."
                      />
                      {c.policyPassage && (
                        <div className="policy-passage">
                          <strong>Policy Passage:</strong> {c.policyPassage}
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>

              <label>
                Editable Approval Request Draft
                <textarea
                  rows={4}
                  value={draftRequest}
                  onChange={(e) => setDraftRequest(e.target.value)}
                  placeholder="Draft justification letter for the medical reviewer..."
                />
              </label>

              <div className="row gap-md">
                <button
                  type="button"
                  className="btn secondary"
                  disabled={loading}
                  onClick={() => handleSaveDraft(false)}
                >
                  Save Draft
                </button>
                <button
                  type="button"
                  className="btn primary"
                  disabled={loading}
                  onClick={() => handleSaveDraft(true)}
                >
                  Submit for Reviewer Decision
                </button>
              </div>
            </div>

            {selectedCase && <AuditLogCard logs={selectedCase.auditLogs} />}
          </section>
        )}

        {view === 'decision' && selectedCase && (
          <section className="stack">
            <div className="row space-between align-center">
              <button type="button" className="btn secondary" onClick={() => setView('list')}>
                &larr; Back to Cases
              </button>
              <span className={`pill status-${selectedCase.status.toLowerCase()}`}>
                {selectedCase.caseNumber} &bull; {selectedCase.status}
              </span>
            </div>

            <div className="card stack">
              <h2>Reviewer Decision &mdash; {selectedCase.caseNumber}</h2>
              <div className="grid-2">
                <div>
                  <div className="muted small">Patient</div>
                  <strong>{selectedCase.patient.fullName}</strong> ({selectedCase.patient.mrn})
                </div>
                <div>
                  <div className="muted small">Insurer &amp; Member ID</div>
                  <strong>{selectedCase.insurerName}</strong> &bull; {selectedCase.patient.memberId}
                </div>
                <div>
                  <div className="muted small">Procedure</div>
                  <strong>{selectedCase.procedureName}</strong> (CPT {selectedCase.procedureCode})
                </div>
                <div>
                  <div className="muted small">Prior Auth Requirement</div>
                  <strong>{selectedCase.priorAuthRequired ? 'Required' : 'Not Required'}</strong>
                </div>
              </div>

              <div>
                <h3>Clinical Notes</h3>
                <p className="readonly-box">{selectedCase.clinicalNotes}</p>
              </div>

              <div>
                <h3>Criteria &amp; Supporting Evidence</h3>
                <div className="stack">
                  {selectedCase.criteriaResults.map((c) => {
                    const statusVal = c.status || (c.met ? 'met' : 'not_met');
                    const pillClass =
                      statusVal === 'met'
                        ? 'status-approved'
                        : statusVal === 'unclear'
                        ? 'status-unclear'
                        : 'status-rejected';
                    const label =
                      statusVal === 'met' ? 'Met' : statusVal === 'unclear' ? 'Unclear' : 'Not Met';
                    return (
                      <div key={c.id} className="criterion-box">
                        <div className="row space-between align-center">
                          <strong>{c.criterionLabel}</strong>
                          <span className={`pill ${pillClass}`}>{label}</span>
                        </div>
                        <p className="muted small">
                          Quote: {c.supportingQuote ? `"${c.supportingQuote}"` : 'None provided'}
                        </p>
                        {c.policyPassage && (
                          <div className="policy-passage">
                            <strong>Policy Passage:</strong> {c.policyPassage}
                          </div>
                        )}
                      </div>
                    );
                  })}
                </div>
              </div>

              <div>
                <h3>Coordinator Draft Request</h3>
                <p className="readonly-box">{selectedCase.draftRequest || 'No draft request provided.'}</p>
              </div>

              {currentUser.role === 'REVIEWER' && selectedCase.status === 'SUBMITTED' ? (
                <div className="stack decision-panel">
                  <h3>Human Reviewer Decision</h3>
                  <label>
                    Decision Notes (required)
                    <textarea
                      rows={3}
                      value={decisionNotes}
                      onChange={(e) => setDecisionNotes(e.target.value)}
                      placeholder="Document rationale for approval, rejection, or request for additional information..."
                    />
                  </label>
                  <div className="row gap-md">
                    <button
                      type="button"
                      className="btn approve"
                      disabled={loading}
                      onClick={() => handleDecision('APPROVED')}
                    >
                      Approve
                    </button>
                    <button
                      type="button"
                      className="btn warn"
                      disabled={loading}
                      onClick={() => handleDecision('INFO_REQUESTED')}
                    >
                      Request More Info
                    </button>
                    <button
                      type="button"
                      className="btn reject"
                      disabled={loading}
                      onClick={() => handleDecision('REJECTED')}
                    >
                      Reject
                    </button>
                  </div>
                </div>
              ) : (
                selectedCase.decisionNotes && (
                  <div>
                    <h3>Reviewer Decision Notes ({selectedCase.decidedByUsername || 'Reviewer'})</h3>
                    <p className="readonly-box">{selectedCase.decisionNotes}</p>
                  </div>
                )
              )}
            </div>

            <AuditLogCard logs={selectedCase.auditLogs} />
          </section>
        )}
      </main>
    </div>
  );
}

function AuditLogCard({ logs }: { logs: CaseDetail['auditLogs'] }) {
  return (
    <div className="card stack">
      <h3>Audit Log</h3>
      {logs.length === 0 ? (
        <p className="muted">No audit entries yet.</p>
      ) : (
        <ul className="audit-list">
          {logs.map((log) => (
            <li key={log.id}>
              <div className="row space-between">
                <strong>{log.action}</strong>
                <span className="muted small">{new Date(log.createdAt).toLocaleString()}</span>
              </div>
              <div className="muted small">
                {log.actorUsername} ({log.actorRole})
              </div>
              <div>{log.details}</div>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
