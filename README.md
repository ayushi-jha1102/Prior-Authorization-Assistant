# Prior Authorization Assistant (Phase 1)

Synthetic-data-only v1 workspace for checking prior authorization requirements (Knee MRI / CPT 73721, Apex Health Plan), drafting editable approval requests, and recording human reviewer decisions with an audit log.

## Structure
- `docker-compose.yml` — PostgreSQL 16 with `pgvector`
- `/backend` — Java 21, Spring Boot, Spring Security, JPA, Flyway, Maven
- `/frontend` — React, TypeScript, Vite

## Demo Logins (Synthetic Dev Only)
- **Coordinator:** `coordinator` / `coordinator123`
- **Reviewer:** `reviewer` / `reviewer123`

## Quick Start (Git Bash)
```bash
# 1. Start PostgreSQL (pgvector)
docker compose up -d

# 2. Run backend JUnit tests
cd backend && ./mvnw test || mvn test

# 3. Run backend API
cd backend && mvn spring-boot:run

# 4. Run frontend dev server (in a new terminal)
cd frontend && npm install && npm run dev
```
