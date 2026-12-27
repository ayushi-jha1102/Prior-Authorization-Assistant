from app.quote_verifier import enforce_quote_verification, verify_quote_in_notes


def test_verify_quote_in_notes_normalizes_whitespace_and_case():
    notes = "Patient completed 6 weeks of   physical therapy.\nPlain radiographs negative for fracture."
    assert verify_quote_in_notes("completed 6 weeks of physical therapy.", notes) is True
    assert verify_quote_in_notes("PLAIN RADIOGRAPHS NEGATIVE FOR FRACTURE.", notes) is True


def test_enforce_quote_verification_downgrades_fabricated_quote_to_unclear():
    notes = "Right knee pain for 8 weeks. Plain radiographs negative for fracture."
    criteria = [
        {
            "criterion_code": "CONSERVATIVE_TX",
            "criterion_label": "Conservative therapy",
            "status": "met",
            "supporting_quote": "Completed 6 weeks of supervised physical therapy.",
            "policy_passage": "Policy passage",
        },
        {
            "criterion_code": "BASELINE_XRAY",
            "criterion_label": "Baseline X-ray",
            "status": "met",
            "supporting_quote": "Plain radiographs negative for fracture.",
            "policy_passage": "Policy passage",
        },
    ]

    verified = enforce_quote_verification(criteria, notes)

    assert verified[0]["status"] == "unclear"
    assert verified[0]["quote_verified"] is False
    assert verified[1]["status"] == "met"
    assert verified[1]["quote_verified"] is True


def test_enforce_quote_verification_downgrades_blank_quote_to_unclear():
    notes = "Knee pain."
    criteria = [
        {
            "criterion_code": "CLINICAL_FINDING",
            "criterion_label": "Clinical finding",
            "status": "met",
            "supporting_quote": "   ",
            "policy_passage": "Policy passage",
        }
    ]
    verified = enforce_quote_verification(criteria, notes)
    assert verified[0]["status"] == "unclear"
    assert verified[0]["quote_verified"] is False
