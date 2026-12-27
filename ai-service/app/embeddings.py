"""Embedding helper using sentence-transformers with deterministic fallback for offline unit tests."""

from __future__ import annotations

import hashlib
import os
from functools import lru_cache
import numpy as np

EMBEDDING_MODEL_NAME = os.getenv("EMBEDDING_MODEL", "all-MiniLM-L6-v2")
EMBEDDING_DIM = 384


@lru_cache(maxsize=1)
def _load_model():
    if os.getenv("AI_USE_HASH_EMBEDDINGS", "false").lower() == "true":
        return None
    try:
        from sentence_transformers import SentenceTransformer

        return SentenceTransformer(EMBEDDING_MODEL_NAME)
    except Exception:
        return None


def embed_texts(texts: list[str]) -> list[list[float]]:
    model = _load_model()
    if model is not None:
        vectors = model.encode(texts, normalize_embeddings=True)
        return [vec.tolist() for vec in vectors]

    # Deterministic fallback when model weights are unavailable (e.g. offline test env)
    result: list[list[float]] = []
    for text in texts:
        vec = np.zeros(EMBEDDING_DIM, dtype=np.float32)
        for token in text.lower().split():
            digest = hashlib.sha256(token.encode("utf-8")).digest()
            idx = int.from_bytes(digest[:4], "big") % EMBEDDING_DIM
            vec[idx] += 1.0
        norm = float(np.linalg.norm(vec))
        if norm > 0:
            vec = vec / norm
        result.append(vec.tolist())
    return result
