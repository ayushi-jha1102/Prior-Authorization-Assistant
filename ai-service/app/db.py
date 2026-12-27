"""PostgreSQL + pgvector storage and retrieval for policy chunks."""

from __future__ import annotations

import os
import numpy as np
import psycopg
from pgvector.psycopg import register_vector

from app.embeddings import EMBEDDING_DIM, embed_texts
from app.policy import POLICY_ID, chunk_policy


def get_database_url() -> str:
    return os.getenv(
        "DATABASE_URL",
        "postgresql://prior_auth:prior_auth_dev@localhost:5432/prior_auth",
    )


def ensure_policy_chunks_seeded() -> int:
    """Ensure policy_chunks table exists and is populated with embedded policy chunks."""
    chunks = chunk_policy()
    vectors = embed_texts([c["content"] for c in chunks])

    with psycopg.connect(get_database_url()) as conn:
        conn.execute("CREATE EXTENSION IF NOT EXISTS vector")
        conn.execute(
            f"""
            CREATE TABLE IF NOT EXISTS policy_chunks (
                id BIGSERIAL PRIMARY KEY,
                policy_id VARCHAR(60) NOT NULL,
                chunk_key VARCHAR(80) NOT NULL UNIQUE,
                title VARCHAR(255) NOT NULL,
                content TEXT NOT NULL,
                embedding vector({EMBEDDING_DIM}) NOT NULL,
                created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
            )
            """
        )
        register_vector(conn)

        for chunk, vec in zip(chunks, vectors):
            conn.execute(
                """
                INSERT INTO policy_chunks (policy_id, chunk_key, title, content, embedding)
                VALUES (%s, %s, %s, %s, %s)
                ON CONFLICT (chunk_key) DO UPDATE
                SET title = EXCLUDED.title,
                    content = EXCLUDED.content,
                    embedding = EXCLUDED.embedding
                """,
                (POLICY_ID, chunk["chunk_key"], chunk["title"], chunk["content"], np.array(vec, dtype=np.float32)),
            )
        conn.commit()
    return len(chunks)


def retrieve_policy_passages(query_text: str, top_k: int = 3) -> list[dict[str, str]]:
    """Retrieve top-k policy passages from pgvector, falling back to in-memory cosine similarity."""
    query_vec = embed_texts([query_text])[0]
    try:
        with psycopg.connect(get_database_url(), connect_timeout=2) as conn:
            register_vector(conn)
            rows = conn.execute(
                """
                SELECT chunk_key, title, content
                FROM policy_chunks
                ORDER BY embedding <=> %s
                LIMIT %s
                """,
                (np.array(query_vec, dtype=np.float32), top_k),
            ).fetchall()
            if rows:
                return [
                    {"chunk_key": r[0], "title": r[1], "content": r[2]}
                    for r in rows
                ]
    except Exception:
        pass

    # Fallback in-memory cosine retrieval if pgvector is not reachable
    chunks = chunk_policy()
    chunk_vecs = embed_texts([c["content"] for c in chunks])
    q = np.array(query_vec, dtype=np.float32)
    scored = []
    for chunk, vec in zip(chunks, chunk_vecs):
        v = np.array(vec, dtype=np.float32)
        score = float(np.dot(q, v))
        scored.append((score, chunk))
    scored.sort(key=lambda item: item[0], reverse=True)
    return [item[1] for item in scored[:top_k]]
