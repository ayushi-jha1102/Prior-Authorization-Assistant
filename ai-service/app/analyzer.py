"""RAG + LLM (or clearly labelled Mock Mode) case analyzer for Knee MRI prior auth."""

from __future__ import annotations

import json
import os
import re
import httpx

from app.db import retrieve_policy_passages
from app.policy import POLICY_ID
from app.quote_verifier import enforce_quote_verification

CRITERIA_DEFINITIONS = [
    {
        "criterion_code": "CONSERVATIVE_TX",
        "criterion_label": "At least 4-6 weeks of conservative therapy (PT, NSAIDs, or activity modification)",
    },
    {
        "criterion_code": "BASELINE_XRAY",
        "criterion_label": "Baseline plain radiographs performed prior to MRI",
    },
    {
        "criterion_code": "CLINICAL_FINDING",
        "criterion_label": "Persistent pain, mechanical symptoms, or positive physical exam finding",
    },
]


def _split_sentences(text: str) -> list[str]:
    parts = re.split(r"(?<=[.!?])\s+|\n+", text.strip())
    return [p.strip() for p in parts if p.strip()]


def _find_matching_sentence(sentences: list[str], keywords: tuple[str, ...]) -> str:
    for sentence in sentences:
        lower = sentence.lower()
        if any(k in lower for k in keywords):
            return sentence
    return ""


def _mock_analyze(
    patient_name: str,
    member_id: str,
    procedure_code: str,
    procedure_name: str,
    insurer_name: str,
    clinical_notes: str,
    passages: list[dict[str, str]],
) -> tuple[list[dict], str]:
    sentences = _split_sentences(clinical_notes)
    passage_by_code = {
        "CONSERVATIVE_TX": next((p["content"] for p in passages if "CONSERVATIVE_TX" in p["content"]), passages[0]["content"] if passages else ""),
        "BASELINE_XRAY": next((p["content"] for p in passages if "BASELINE_XRAY" in p["content"]), passages[0]["content"] if passages else ""),
        "CLINICAL_FINDING": next((p["content"] for p in passages if "CLINICAL_FINDING" in p["content"]), passages[0]["content"] if passages else ""),
    }

    # 1. Conservative therapy
    tx_quote = _find_matching_sentence(
        sentences,
        ("physical therapy", "pt", "nsaid", "conservative", "ibuprofen", "naproxen", "activity modification", "home exercise", "rest and ice", "locked knee", "ligament rupture", "tendon rupture"),
    )
    tx_lower = tx_quote.lower()
    if not tx_quote:
        tx_status = "unclear"
    elif any(neg in tx_lower for neg in ("no physical therapy", "no formal physical therapy", "without conservative", "declined pt", "no prior treatment", "has not tried", "not yet started")):
        tx_status = "not_met"
    elif any(acute in tx_lower for acute in ("acute locked knee", "suspected acl tear", "suspected ligament rupture", "tendon rupture")):
        tx_status = "met"
    elif re.search(r"\b([4-9]|[1-9]\d)\s*(weeks?|wks?|months?)\b", tx_lower) and any(
        w in tx_lower for w in ("physical therapy", "pt", "nsaid", "conservative", "ibuprofen", "naproxen", "home exercise", "activity modification")
    ):
        tx_status = "met"
    elif re.search(r"\b([1-3])\s*(days?|weeks?|wks?)\b", tx_lower) or "started home rest" in tx_lower or "recently started" in tx_lower:
        tx_status = "not_met"
    else:
        tx_status = "unclear"

    # 2. Baseline X-ray
    xray_quote = _find_matching_sentence(
        sentences,
        ("x-ray", "xray", "radiograph", "plain film"),
    )
    xray_lower = xray_quote.lower()
    if not xray_quote:
        xray_status = "unclear"
    elif any(neg in xray_lower for neg in ("no x-ray", "no xray", "no radiograph", "without radiograph", "x-ray ordered", "xray ordered", "radiograph ordered", "pending x-ray", "x-ray pending", "scheduled")):
        xray_status = "not_met"
    elif any(pos in xray_lower for pos in ("negative", "normal", "no fracture", "no acute", "joint space narrowing", "osteoarthritis", "unremarkable", "performed", "completed", "reviewed", "showed", "shows")):
        xray_status = "met"
    else:
        xray_status = "unclear"

    # 3. Clinical finding
    clin_quote = _find_matching_sentence(
        sentences,
        ("pain", "mcmurray", "lachman", "anterior drawer", "catching", "locking", "instability", "giving way", "effusion", "swelling", "tenderness"),
    )
    clin_lower = clin_quote.lower()
    if not clin_quote:
        clin_status = "unclear"
    elif any(neg in clin_lower for neg in ("no pain", "denies pain", "asymptomatic", "normal exam")):
        clin_status = "not_met"
    else:
        clin_status = "met"

    criteria = [
        {
            "criterion_code": "CONSERVATIVE_TX",
            "criterion_label": CRITERIA_DEFINITIONS[0]["criterion_label"],
            "status": tx_status,
            "supporting_quote": tx_quote,
            "policy_passage": passage_by_code["CONSERVATIVE_TX"],
        },
        {
            "criterion_code": "BASELINE_XRAY",
            "criterion_label": CRITERIA_DEFINITIONS[1]["criterion_label"],
            "status": xray_status,
            "supporting_quote": xray_quote,
            "policy_passage": passage_by_code["BASELINE_XRAY"],
        },
        {
            "criterion_code": "CLINICAL_FINDING",
            "criterion_label": CRITERIA_DEFINITIONS[2]["criterion_label"],
            "status": clin_status,
            "supporting_quote": clin_quote,
            "policy_passage": passage_by_code["CLINICAL_FINDING"],
        },
    ]

    met_count = sum(1 for c in criteria if c["status"] == "met")
    draft = (
        f"Prior authorization request for {procedure_name} (CPT {procedure_code}) "
        f"for {patient_name} (Member {member_id}, {insurer_name}). "
        f"Policy {POLICY_ID} review: {met_count}/3 criteria met based on clinical documentation. "
        f"Please review attached supporting quotes and clinical notes."
    )
    return criteria, draft


def _llm_analyze(
    api_key: str,
    patient_name: str,
    member_id: str,
    procedure_code: str,
    procedure_name: str,
    insurer_name: str,
    clinical_notes: str,
    passages: list[dict[str, str]],
) -> tuple[list[dict], str]:
    base_url = os.getenv("LLM_BASE_URL", "https://api.openai.com/v1").rstrip("/")
    model = os.getenv("LLM_MODEL", "gpt-4o-mini")

    policy_context = "\n\n".join(f"[{p['chunk_key']}] {p['content']}" for p in passages)
    prompt = f"""
You are a clinical prior-authorization assistant. Analyze the clinical notes against the policy passages.
Return STRICT JSON with keys:
- "criteria": list of 3 objects with keys:
  - "criterion_code": one of "CONSERVATIVE_TX", "BASELINE_XRAY", "CLINICAL_FINDING"
  - "criterion_label": string
  - "status": one of "met", "not_met", "unclear"
  - "supporting_quote": exact verbatim substring from the clinical notes (or "" if none)
  - "policy_passage": the relevant policy passage text
- "draft_request": concise editable prior authorization request letter.

Patient: {patient_name} (Member {member_id}, Insurer {insurer_name})
Procedure: {procedure_name} (CPT {procedure_code})

Policy Passages:
{policy_context}

Clinical Notes:
{clinical_notes}
""".strip()

    with httpx.Client(timeout=30.0) as client:
        resp = client.post(
            f"{base_url}/chat/completions",
            headers={
                "Authorization": f"Bearer {api_key}",
                "Content-Type": "application/json",
            },
            json={
                "model": model,
                "temperature": 0,
                "response_format": {"type": "json_object"},
                "messages": [
                    {"role": "system", "content": "Output valid JSON only."},
                    {"role": "user", "content": prompt},
                ],
            },
        )
        resp.raise_for_status()
        content = resp.json()["choices"][0]["message"]["content"]
        parsed = json.loads(content)
        return parsed.get("criteria", []), parsed.get("draft_request", "")


def analyze_case(
    *,
    patient_name: str,
    member_id: str,
    procedure_code: str,
    procedure_name: str,
    insurer_name: str,
    clinical_notes: str,
    force_mock: bool = False,
) -> dict:
    passages = retrieve_policy_passages(
        f"{procedure_name} {procedure_code} {clinical_notes}",
        top_k=3,
    )

    api_key = "" if force_mock else (os.getenv("LLM_API_KEY") or os.getenv("OPENAI_API_KEY") or "").strip()

    if api_key:
        mode = "llm"
        mock_notice = None
        raw_criteria, draft_request = _llm_analyze(
            api_key=api_key,
            patient_name=patient_name,
            member_id=member_id,
            procedure_code=procedure_code,
            procedure_name=procedure_name,
            insurer_name=insurer_name,
            clinical_notes=clinical_notes,
            passages=passages,
        )
    else:
        mode = "mock"
        mock_notice = "MOCK MODE: No LLM_API_KEY set; using deterministic rule-based extraction."
        raw_criteria, draft_request = _mock_analyze(
            patient_name=patient_name,
            member_id=member_id,
            procedure_code=procedure_code,
            procedure_name=procedure_name,
            insurer_name=insurer_name,
            clinical_notes=clinical_notes,
            passages=passages,
        )

    verified_criteria = enforce_quote_verification(raw_criteria, clinical_notes)

    return {
        "policy_id": POLICY_ID,
        "mode": mode,
        "mock_notice": mock_notice,
        "retrieved_passages": passages,
        "criteria": verified_criteria,
        "draft_request": draft_request,
    }
