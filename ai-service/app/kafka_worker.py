"""Kafka consumer/producer worker for async case.analysis.requested -> case.analysis.completed."""

from __future__ import annotations

from collections import OrderedDict
import json
import logging
import os
import threading
import time

from app.analyzer import analyze_case

logger = logging.getLogger(__name__)

REQUESTED_TOPIC = os.getenv("KAFKA_REQUESTED_TOPIC", "case.analysis.requested")
COMPLETED_TOPIC = os.getenv("KAFKA_COMPLETED_TOPIC", "case.analysis.completed")
BOOTSTRAP_SERVERS = os.getenv("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092")
GROUP_ID = os.getenv("KAFKA_GROUP_ID", "prior-auth-ai-service")

_MAX_SEEN_IDS = 5000


class IdempotentEventCache:
    def __init__(self, max_size: int = _MAX_SEEN_IDS):
        self._max_size = max_size
        self._seen: OrderedDict[str, None] = OrderedDict()

    def seen_or_add(self, request_id: str) -> bool:
        if request_id in self._seen:
            return True
        self._seen[request_id] = None
        if len(self._seen) > self._max_size:
            self._seen.popitem(last=False)
        return False


def build_completed_event(payload: dict, cache: IdempotentEventCache) -> dict | None:
    """Process a single case.analysis.requested payload and return the completed/failed event dict."""
    request_id = payload.get("request_id")
    case_id = payload.get("case_id")
    if not request_id or case_id is None:
        return None

    if cache.seen_or_add(request_id):
        logger.info("Skipping duplicate Kafka request_id=%s", request_id)
        return None

    try:
        result = analyze_case(
            patient_name=payload.get("patient_name") or "Synthetic Patient",
            member_id=payload.get("member_id") or "SYN-MEMBER",
            procedure_code=payload.get("procedure_code") or "73721",
            procedure_name=payload.get("procedure_name") or "Knee MRI without contrast",
            insurer_name=payload.get("insurer_name") or "Apex Health Plan",
            clinical_notes=payload.get("clinical_notes") or "",
        )
        return {
            "request_id": request_id,
            "case_id": case_id,
            "status": "COMPLETED",
            "policy_id": result["policy_id"],
            "mode": result["mode"],
            "mock_notice": result["mock_notice"],
            "criteria": result["criteria"],
            "draft_request": result["draft_request"],
            "error_message": None,
        }
    except Exception as exc:
        logger.exception("Analysis failed for request_id=%s: %s", request_id, exc)
        return {
            "request_id": request_id,
            "case_id": case_id,
            "status": "FAILED",
            "policy_id": None,
            "mode": None,
            "mock_notice": None,
            "criteria": [],
            "draft_request": None,
            "error_message": str(exc),
        }


def _run_consumer_loop(stop_event: threading.Event) -> None:
    from kafka import KafkaConsumer, KafkaProducer

    cache = IdempotentEventCache()
    while not stop_event.is_set():
        consumer = None
        producer = None
        try:
            consumer = KafkaConsumer(
                REQUESTED_TOPIC,
                bootstrap_servers=BOOTSTRAP_SERVERS.split(","),
                group_id=GROUP_ID,
                auto_offset_reset="earliest",
                enable_auto_commit=True,
                value_deserializer=lambda v: json.loads(v.decode("utf-8")),
                consumer_timeout_ms=1000,
            )
            producer = KafkaProducer(
                bootstrap_servers=BOOTSTRAP_SERVERS.split(","),
                value_serializer=lambda v: json.dumps(v).encode("utf-8"),
                key_serializer=lambda k: k.encode("utf-8") if k else None,
            )
            logger.info("AI Kafka worker connected to %s", BOOTSTRAP_SERVERS)

            while not stop_event.is_set():
                for message in consumer:
                    if stop_event.is_set():
                        break
                    event = build_completed_event(message.value, cache)
                    if event is not None:
                        producer.send(COMPLETED_TOPIC, key=str(event["case_id"]), value=event)
                        producer.flush()
        except Exception as exc:
            logger.warning("Kafka worker error (%s); retrying in 5s...", exc)
            time.sleep(5)
        finally:
            if consumer is not None:
                try:
                    consumer.close()
                except Exception:
                    pass
            if producer is not None:
                try:
                    producer.close()
                except Exception:
                    pass


def start_kafka_worker() -> tuple[threading.Event, threading.Thread]:
    stop_event = threading.Event()
    thread = threading.Thread(target=_run_consumer_loop, args=(stop_event,), daemon=True, name="ai-kafka-worker")
    thread.start()
    return stop_event, thread
