"""FastAPI service for Phase 2 RAG policy retrieval, criteria matching, and draft generation."""

from __future__ import annotations

from contextlib import asynccontextmanager
import os
from fastapi import FastAPI
from pydantic import BaseModel, Field

from app.analyzer import analyze_case
from app.db import ensure_policy_chunks_seeded
from app.kafka_worker import start_kafka_worker


@asynccontextmanager
async def lifespan(_app: FastAPI):
    try:
        ensure_policy_chunks_seeded()
    except Exception:
        # Allow service startup even if PostgreSQL is not yet ready; retrieval has fallback.
        pass

    stop_event = None
    if os.getenv("KAFKA_ENABLED", "false").lower() == "true":
        stop_event, _ = start_kafka_worker()

    try:
        yield
    finally:
        if stop_event is not None:
            stop_event.set()


app = FastAPI(
    title="Prior Authorization AI Service (Phase 2)",
    version="0.2.0",
    lifespan=lifespan,
)


class AnalyzeRequest(BaseModel):
    patient_name: str = Field(..., min_length=1)
    member_id: str = Field(default="SYN-MEMBER")
    procedure_code: str = Field(default="73721")
    procedure_name: str = Field(default="Knee MRI without contrast")
    insurer_name: str = Field(default="Apex Health Plan")
    clinical_notes: str = Field(..., min_length=1)


@app.get("/health")
def health():
    return {"status": "ok", "service": "prior-auth-ai-service"}


@app.post("/policy/seed")
def seed_policy():
    count = ensure_policy_chunks_seeded()
    return {"seeded_chunks": count}


@app.post("/analyze")
def analyze(request: AnalyzeRequest):
    return analyze_case(
        patient_name=request.patient_name,
        member_id=request.member_id,
        procedure_code=request.procedure_code,
        procedure_name=request.procedure_name,
        insurer_name=request.insurer_name,
        clinical_notes=request.clinical_notes,
    )
