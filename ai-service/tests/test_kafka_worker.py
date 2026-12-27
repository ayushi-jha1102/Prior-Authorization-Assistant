import os

os.environ["AI_USE_HASH_EMBEDDINGS"] = "true"
os.environ.pop("LLM_API_KEY", None)
os.environ.pop("OPENAI_API_KEY", None)

from app.kafka_worker import IdempotentEventCache, build_completed_event  # noqa: E402


def test_build_completed_event_is_idempotent_for_duplicate_request_id():
    cache = IdempotentEventCache()
    payload = {
        "request_id": "req-123",
        "case_id": 42,
        "patient_name": "Jordan Mercer",
        "member_id": "APX-884120",
        "procedure_code": "73721",
        "procedure_name": "Knee MRI without contrast",
        "insurer_name": "Apex Health Plan",
        "clinical_notes": "Completed 6 weeks of physical therapy. Plain radiographs negative for fracture.",
    }

    first = build_completed_event(payload, cache)
    second = build_completed_event(payload, cache)

    assert first is not None
    assert first["status"] == "COMPLETED"
    assert first["case_id"] == 42
    assert second is None
