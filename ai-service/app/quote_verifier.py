"""Quote verification helpers to prevent hallucinated supporting quotes."""

from __future__ import annotations

import re


def _normalize(text: str) -> str:
    return re.sub(r"\s+", " ", text).strip().lower()


def verify_quote_in_notes(quote: str | None, clinical_notes: str | None) -> bool:
    """Return True iff non-empty quote appears verbatim (case/whitespace-insensitive) in clinical_notes."""
    if not quote or not clinical_notes:
        return False
    norm_quote = _normalize(quote)
    norm_notes = _normalize(clinical_notes)
    if not norm_quote:
        return False
    return norm_quote in norm_notes


def enforce_quote_verification(criteria: list[dict], clinical_notes: str) -> list[dict]:
    """Downgrade any 'met' criterion whose quote does not appear in clinical_notes to 'unclear'."""
    verified: list[dict] = []
    for item in criteria:
        updated = dict(item)
        status = (updated.get("status") or "unclear").lower()
        quote = updated.get("supporting_quote") or ""
        quote_ok = verify_quote_in_notes(quote, clinical_notes)

        if status == "met" and not quote_ok:
            updated["status"] = "unclear"
            updated["quote_verified"] = False
        else:
            updated["status"] = status if status in {"met", "not_met", "unclear"} else "unclear"
            updated["quote_verified"] = quote_ok

        verified.append(updated)
    return verified
