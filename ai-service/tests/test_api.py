import os
from fastapi.testclient import TestClient

os.environ["AI_USE_HASH_EMBEDDINGS"] = "true"
os.environ.pop("LLM_API_KEY", None)
os.environ.pop("OPENAI_API_KEY", None)

from app.main import app  # noqa: E402

client = TestClient(app)


def test_health_endpoint():
    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json()["status"] == "ok"


def test_analyze_endpoint_mock_mode_extracts_verified_quotes():
    payload = {
        "patient_name": "Jordan Mercer",
        "member_id": "APX-884120",
        "procedure_code": "73721",
        "procedure_name": "Knee MRI without contrast",
        "insurer_name": "Apex Health Plan",
        "clinical_notes": (
            "Persistent right knee medial joint line pain and catching for 8 weeks. "
            "Completed 6 weeks of physical therapy and oral NSAIDs with minimal relief. "
            "Plain radiographs negative for fracture."
        ),
    }

    resp = client.post("/analyze", json=payload)
    assert resp.status_code == 200
    data = resp.json()

    assert data["mode"] == "mock"
    assert "MOCK MODE" in data["mock_notice"]
    assert len(data["criteria"]) == 3

    by_code = {c["criterion_code"]: c for c in data["criteria"]}
    assert by_code["CONSERVATIVE_TX"]["status"] == "met"
    assert by_code["CONSERVATIVE_TX"]["quote_verified"] is True
    assert by_code["BASELINE_XRAY"]["status"] == "met"
    assert by_code["CLINICAL_FINDING"]["status"] == "met"
    assert "CPT 73721" in data["draft_request"]


def test_analyze_endpoint_marks_ordered_xray_and_no_pt_as_not_met():
    payload = {
        "patient_name": "Elena Vance",
        "member_id": "APX-552914",
        "procedure_code": "73721",
        "procedure_name": "Knee MRI without contrast",
        "insurer_name": "Apex Health Plan",
        "clinical_notes": (
            "Left knee swelling after tennis 2 weeks ago. "
            "No formal physical therapy documented yet. "
            "Baseline X-ray ordered today."
        ),
    }

    resp = client.post("/analyze", json=payload)
    assert resp.status_code == 200
    by_code = {c["criterion_code"]: c for c in resp.json()["criteria"]}
    assert by_code["CONSERVATIVE_TX"]["status"] == "not_met"
    assert by_code["BASELINE_XRAY"]["status"] == "not_met"
    assert by_code["CLINICAL_FINDING"]["status"] == "met"
