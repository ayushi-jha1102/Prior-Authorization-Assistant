# Prior Authorization Assistant (Synthetic Data Only)

An end-to-end clinical prior authorization assistant covering **Knee MRI without contrast (`CPT 73721`)** for a fictional insurer (**Apex Health Plan**) using **synthetic patient data only**. A human reviewer always makes the final approval decision.

---

## Architecture

```mermaid
flowchart LR
    UI["React + TypeScript + Vite<br/>(/frontend)"] -->|REST + Basic Auth<br/>Polls GET /api/cases/:id| API["Spring Boot API<br/>(/backend)"]
    API -->|JPA + Flyway| DB[("PostgreSQL + pgvector")]
    API -->|Publish<br/>case.analysis.requested| K["Apache Kafka<br/>(KRaft)"]
    K -->|Consume| AI["FastAPI AI Service<br/>(/ai-service)"]
    AI -->|Cosine Retrieval| DB
    AI -->|Optional LLM API<br/>or Mock Mode| AI
    AI -->|Publish<br/>case.analysis.completed| K
    K -->|Consume + Idempotency| API
```

### Async Kafka Analysis Flow
1. Coordinator clicks **Analyze Notes with AI (Kafka)** in `/frontend`.
2. `/backend` saves the draft, sets `analysisStatus = PENDING`, generates a UUID `request_id`, and publishes `case.analysis.requested` to Kafka.
3. `/ai-service` consumes `case.analysis.requested` (skipping duplicate `request_id`s), retrieves relevant policy chunks from `pgvector`, extracts criteria + verbatim quotes (verified in code; unverified `met` quotes are downgraded to `unclear`), and publishes `case.analysis.completed` (`COMPLETED` or `FAILED`).
4. `/backend` consumes `case.analysis.completed`, checks `processed_kafka_events` for idempotency, persists criteria + draft + `AI_ANALYZED` audit log, and updates `analysisStatus` to `COMPLETED` or `FAILED`.
5. `/frontend` polls `GET /api/cases/{id}` every 2 seconds while `PENDING` and updates the checklist and editable draft once complete.

---

## Demo Logins (Synthetic Dev Only)
- **Coordinator:** `coordinator` / `coordinator123` (create/edit cases, run AI analysis, submit for review)
- **Reviewer:** `reviewer` / `reviewer123` (approve, reject, or request more info; human-in-the-loop)

---

## Setup & Run (Docker Compose)

1. Copy `.env.example` to `.env` (optional; defaults work for local dev in `MOCK MODE` without an `LLM_API_KEY`):
   ```bash
   cp .env.example .env
   ```
2. Start the full stack (PostgreSQL + pgvector, Kafka, AI service, Spring Boot backend, React frontend):
   ```bash
   docker compose up --build -d
   ```
3. Open `http://localhost:5173` in your browser.

---

## Kubernetes (`kind`) Local Deployment

Manifests are in `/k8s`:
- `kind-config.yaml` — maps host `5173` -> `30080` (frontend) and `8080` -> `30808` (backend)
- `namespace.yaml`, `configmap.yaml`, `secret.example.yaml`
- `postgres.yaml`, `kafka.yaml`, `ai-service.yaml`, `backend.yaml`, `frontend.yaml`

---

## Evaluation Results (50 Hand-Labelled Synthetic Knee MRI Cases)

Evaluated via `ai-service/eval/evaluate.py` against `ai-service/eval/cases_50.json` in **MOCK MODE** (no live `LLM_API_KEY` set; deterministic rule-based extraction + verbatim quote verification):
- **Criterion accuracy:** `143 / 150`
- **Exact all-3-criteria case matches:** `44 / 50`

### What Could Not Be Verified Locally
- **Live LLM accuracy:** Not measured locally because no external `LLM_API_KEY` was configured; mock mode was used.
- **Full multi-container runtime & kind cluster:** Docker Compose, live Kafka broker round-trip, and `kind` Kubernetes deployment manifests were authored for local execution and not run end-to-end inside this environment.

---

## Screenshots (Placeholders)
- `[Screenshot Placeholder 1: Demo Login & Case List Screen]`
- `[Screenshot Placeholder 2: Coordinator Case Form with Async Kafka Polling & Criteria Checklist]`
- `[Screenshot Placeholder 3: Reviewer Decision Screen & Audit Log]`

---

## Known Limits
- **Scope:** Covers one procedure (`CPT 73721` Knee MRI) and one fictional insurer (`Apex Health Plan`) with synthetic patients only.
- **Demo Auth:** Uses Spring Security HTTP Basic with `{noop}` demo passwords for Phase 1–3 local development; production requires OAuth2/OIDC or BCrypt + TLS.
- **Idempotency Scope in AI Worker:** `/ai-service` uses an in-memory bounded `OrderedDict` cache for duplicate `request_id`s (resets on container restart), while `/backend` persists processed event IDs in PostgreSQL `processed_kafka_events`.
- **Mock Mode Extraction:** Deterministic regex/sentence matching in mock mode cannot capture complex clinical phrasing as reliably as a tuned LLM.
- **Out of Scope:** PDF upload, real EHR/HL7/FHIR integration, and automated denials are intentionally excluded.
