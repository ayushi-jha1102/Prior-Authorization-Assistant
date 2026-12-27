"""Evaluation script for 50 hand-labelled synthetic Knee MRI cases.

Reports exact counts (correct out of total) without altering labels to hit targets.
"""

from __future__ import annotations

import argparse
import json
import os
from pathlib import Path

os.environ.setdefault("AI_USE_HASH_EMBEDDINGS", "true")

from app.analyzer import analyze_case  # noqa: E402


def main() -> None:
    parser = argparse.ArgumentParser(description="Evaluate AI analyzer on 50 synthetic knee MRI cases.")
    parser.add_argument("--live", action="store_true", help="Use live LLM_API_KEY if set instead of forcing mock mode.")
    args = parser.parse_args()

    cases_path = Path(__file__).parent / "cases_50.json"
    cases = json.loads(cases_path.read_text(encoding="utf-8"))

    total_cases = len(cases)
    exact_case_matches = 0
    per_criterion_correct = {
        "CONSERVATIVE_TX": 0,
        "BASELINE_XRAY": 0,
        "CLINICAL_FINDING": 0,
    }
    total_criteria = total_cases * 3
    correct_criteria = 0
    mismatches: list[str] = []

    for case in cases:
        result = analyze_case(
            patient_name=f"Synthetic Patient {case['id']}",
            member_id=f"APX-EVAL-{case['id']:03d}",
            procedure_code="73721",
            procedure_name="Knee MRI without contrast",
            insurer_name="Apex Health Plan",
            clinical_notes=case["notes"],
            force_mock=not args.live,
        )
        predicted = {c["criterion_code"]: c["status"] for c in result["criteria"]}
        expected = case["expected"]

        case_ok = True
        for code, exp_status in expected.items():
            pred_status = predicted.get(code, "missing")
            if pred_status == exp_status:
                per_criterion_correct[code] += 1
                correct_criteria += 1
            else:
                case_ok = False
                mismatches.append(f"Case {case['id']} [{code}]: expected={exp_status}, predicted={pred_status}")

        if case_ok:
            exact_case_matches += 1

    print(f"Total cases evaluated: {total_cases}")
    print(f"Exact all-3-criteria case matches: {exact_case_matches} / {total_cases}")
    print(f"Overall criterion accuracy: {correct_criteria} / {total_criteria}")
    for code, count in per_criterion_correct.items():
        print(f"  {code}: {count} / {total_cases}")

    if mismatches:
        print(f"\nMismatches ({len(mismatches)}):")
        for line in mismatches[:15]:
            print(f"  - {line}")


if __name__ == "__main__":
    main()
