# Prior Authorization Assistant

## 1. Overview

A clinical prior authorization workflow system for **Knee MRI without contrast (`CPT 73721`)** under a fictional insurer (**Apex Health Plan**) using synthetic patient data only. It automates policy retrieval, clinical criteria extraction, and draft justification generation over an asynchronous Kafka pipeline while keeping a human reviewer in charge of every final approval decision.

---

## 2. Architecture Diagram

```mermaid
flowchart LR
    UI["Frontend<br/>React + TypeScript + Vite<br/>(:5173)"] -->|REST + HTTP Basic Auth<br/>Polls GET /api/cases/:id| API["Backend API<br/>Spring Boot 3.3 / Java 21<br/>(:8080)"]
    API -->|Role Check: COORDINATOR / REVIEWER| SEC["Spring Security<br/>+ Audit Log"]
    API -->|JPA + Flyway| DB[("PostgreSQL 16 + pgvector<br/>(:5432)")]
    API -->|Publish: case.analysis.requested| K["Apache Kafka (KRaft)<br/>(:9092)"]
    K -->|Consume| AI["AI Service<br/>FastAPI / Python 3.11<br/>(:8000)"]
    AI -->|Cosine Retrieval| DB
    AI -->|LLM API or Mock Mode<br/>+ Verbatim Quote Verifier| AI
    AI -->|Publish: case.analysis.completed| K
    K -->|Consume + Idempotency| API
```

---

## 3. Services, Ports & Tech Stack

| Component | Role | Port / Runtime |
| --- | --- | --- |
| `frontend` | Case workbench for coordinators and reviewers | `:5173` (Nginx `:80` in Docker) / React 18, TypeScript, Vite |
| `backend` | REST API, RBAC, Flyway migrations, Kafka producer/consumer, audit log | `:8080` / Spring Boot 3.3.6, Java 21 |
| `ai-service` | RAG policy retrieval, criteria matching, quote verification, Kafka worker | `:8000` / FastAPI, Python 3.11, `pgvector` |
| `postgres` | Cases, audit logs, policy embeddings, `processed_kafka_events` | `:5432` / PostgreSQL 16 + `pgvector` |
| `kafka` | Async `case.analysis.requested` and `case.analysis.completed` topics | `:9092` / Apache Kafka 3.8.1 (KRaft) |

---

## 4. Prerequisites & Quick Start

**Prerequisites:** Docker and Docker Compose (optional for running checks outside containers: Java 21 + Maven, Python 3.11, Node 20; Kubernetes manifests for `kind` are also available in `k8s/`).

1. **Configure environment (optional — defaults work out of the box in Mock Mode):**
   ```bash
   cp .env.example .env
   ```
   - Leave `LLM_API_KEY` blank to run deterministically in **Mock Mode** without external API calls.
   - Set `LLM_API_KEY` (and optionally `LLM_BASE_URL`, `LLM_MODEL`) in `.env` to enable live OpenAI-compatible inference.

2. **Start the full stack:**
   ```bash
   docker compose up --build -d
   ```

3. **Verify locally:**
   - Check service health:
     ```bash
     docker compose ps
     curl http://localhost:8000/health
     ```
   - Open `http://localhost:5173` and sign in with the seeded synthetic dev accounts:
     - **Coordinator:** `coordinator` / `coordinator123` (create/edit cases, trigger async AI analysis, submit for review)
     - **Reviewer:** `reviewer` / `reviewer123` (approve, reject, or request more info)
   - Open a seeded case (e.g. `PA-2026-0002`), click **Analyze Notes with AI (Kafka)**, and confirm `analysisStatus` transitions from `PENDING` to `COMPLETED` with extracted criteria and supporting quotes.

---

## 5. Engineering & Verification Snapshot

- **Verified status (4/4 checks passing):**
  - `backend` JUnit suite (`mvn -B test`) — passing in CI.
  - `ai-service` pytest suite (`AI_USE_HASH_EMBEDDINGS=true PYTHONPATH=. python -m pytest`) — passing in CI.
  - `frontend` TypeScript & Vite build (`npm run build`) — passing locally and in CI.
  - 50-case synthetic evaluation (`ai-service/eval/evaluate.py` against `cases_50.json` in Mock Mode) — `143 / 150` criterion accuracy and `44 / 50` exact all-3-criteria case matches.
- **Role-enforced human-in-the-loop:** Spring Security (`COORDINATOR` vs. `REVIEWER`) separates case drafting from final medical decisions; AI outputs are advisory drafts only.
- **Anti-hallucination quote verification:** `ai-service/app/quote_verifier.py` verifies every `met` criterion's `supporting_quote` against the clinical notes (case/whitespace-normalized) and downgrades unverified claims to `unclear`.
- **Idempotent async messaging:** `backend` deduplicates completed events in PostgreSQL (`processed_kafka_events`, Flyway `V4`), while `ai-service` deduplicates incoming `request_id`s in a bounded `OrderedDict` cache (`5000` entries).
- **Zero-key local & CI execution:** Deterministic Mock Mode and hash-embedding fallback (`AI_USE_HASH_EMBEDDINGS=true`) allow full pipeline execution and testing without external LLM credentials.
