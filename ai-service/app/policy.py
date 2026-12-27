"""Synthetic Knee MRI (CPT 73721) prior authorization policy for Apex Health Plan (Phase 2)."""

POLICY_ID = "APX-RAD-2026-01"
INSURER_NAME = "Apex Health Plan"
PROCEDURE_CODE = "73721"
PROCEDURE_NAME = "Knee MRI without contrast"

POLICY_TEXT = """
Apex Health Plan Medical Policy APX-RAD-2026-01: Knee MRI Without Contrast (CPT 73721).
Prior authorization is required for outpatient Knee MRI without contrast (CPT 73721).

Criterion 1 (CONSERVATIVE_TX): Conservative Therapy Trial.
The clinical documentation must demonstrate at least 4 to 6 weeks of conservative management
prior to MRI ordering, such as supervised physical therapy, home exercise program, oral or
topical NSAIDs, or structured activity modification, unless acute locked knee or suspected
acute ligament/tendon rupture is documented.

Criterion 2 (BASELINE_XRAY): Baseline Plain Radiographs.
Weight-bearing or standard plain knee radiographs (X-rays) must have been completed and
reviewed prior to advanced imaging to rule out fracture, severe osteoarthritis, or osseous
pathology. An X-ray that is only ordered or pending does not satisfy this criterion.

Criterion 3 (CLINICAL_FINDING): Persistent Clinical or Mechanical Findings.
Documentation must include persistent localized knee pain, joint effusion, mechanical symptoms
(locking, catching, or giving way), or a positive physical examination maneuver (such as
McMurray, Lachman, anterior drawer, or joint line tenderness).
""".strip()


def chunk_policy(text: str = POLICY_TEXT) -> list[dict[str, str]]:
    """Split the policy into semantic sections with stable chunk keys."""
    sections = [s.strip() for s in text.split("\n\n") if s.strip()]
    chunks: list[dict[str, str]] = []
    for idx, section in enumerate(sections):
        first_line = section.splitlines()[0]
        chunks.append({
            "chunk_key": f"{POLICY_ID}-CHUNK-{idx + 1}",
            "title": first_line[:120],
            "content": " ".join(line.strip() for line in section.splitlines())
        })
    return chunks
