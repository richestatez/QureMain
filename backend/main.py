import base64
import hashlib
import json
import logging
import os
import re
import secrets
from datetime import datetime, timezone
from typing import Any

import firebase_admin
from firebase_admin import auth as firebase_auth
from fastapi import Depends, FastAPI, Header, HTTPException, Request
from google.cloud import kms_v1, pubsub_v1, storage
from pydantic import BaseModel, Field
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"))
log = logging.getLogger("sentinel")

PROJECT_ID = os.environ["GOOGLE_CLOUD_PROJECT"]
BUCKET_NAME = os.environ["SENTINEL_BUCKET"]
KMS_KEY_NAME = os.environ["SENTINEL_KMS_KEY_NAME"]
TOPIC_NAME = os.getenv("SENTINEL_EVENTS_TOPIC", "")
MAX_EVENT_BYTES = 64 * 1024
MAX_BACKUP_BYTES = 10 * 1024 * 1024

if not firebase_admin._apps:
    firebase_admin.initialize_app(options={"projectId": PROJECT_ID})

storage_client = storage.Client(project=PROJECT_ID)
kms_client = kms_v1.KeyManagementServiceClient()
publisher = pubsub_v1.PublisherClient() if TOPIC_NAME else None
bucket = storage_client.bucket(BUCKET_NAME)

app = FastAPI(title="Sentinel Security API", version="1.0.0")


class Record(BaseModel):
    record_type: str = Field(min_length=1, max_length=64, pattern=r"^[a-zA-Z0-9_.-]+$")
    payload: dict[str, Any]


def current_user(authorization: str | None = Header(default=None)) -> dict:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing Firebase bearer token")
    token = authorization[7:].strip()
    try:
        # check_revoked=True checks revoked/disabled Firebase user sessions.
        return firebase_auth.verify_id_token(token, check_revoked=True)
    except Exception:
        raise HTTPException(status_code=401, detail="Invalid or expired sign-in token")


def encrypt_envelope(plaintext: bytes) -> bytes:
    # Envelope encryption: AES-256-GCM for payload, Cloud KMS wraps the DEK.
    dek = secrets.token_bytes(32)
    nonce = secrets.token_bytes(12)
    ciphertext = AESGCM(dek).encrypt(nonce, plaintext, None)
    response = kms_client.encrypt(
        request={"name": KMS_KEY_NAME, "plaintext": dek}
    )
    envelope = {
        "version": 1,
        "algorithm": "AES-256-GCM",
        "key_name": KMS_KEY_NAME,
        "wrapped_dek": base64.b64encode(response.ciphertext).decode("ascii"),
        "nonce": base64.b64encode(nonce).decode("ascii"),
        "ciphertext": base64.b64encode(ciphertext).decode("ascii"),
    }
    return json.dumps(envelope, separators=(",", ":")).encode("utf-8")


def publish_metadata(uid: str, record_type: str, object_name: str) -> None:
    # Do not publish user payloads, email addresses, or raw identifiers.
    uid_hash = hashlib.sha256(uid.encode("utf-8")).hexdigest()[:20]
    metadata = {
        "event": "sentinel_record_stored",
        "record_type": record_type,
        "user_ref": uid_hash,
        "object_ref": hashlib.sha256(object_name.encode("utf-8")).hexdigest()[:20],
        "timestamp": datetime.now(timezone.utc).isoformat(),
    }
    log.info(json.dumps(metadata))
    if publisher and TOPIC_NAME:
        future = publisher.publish(
            TOPIC_NAME, json.dumps(metadata).encode("utf-8")
        )
        future.result(timeout=10)


async def store_record(record: Record, user: dict, max_bytes: int) -> dict:
    raw = json.dumps(record.payload, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    if len(raw) > max_bytes:
        raise HTTPException(status_code=413, detail="Record exceeds size limit")
    uid = user["uid"]
    # UID is taken only from the verified Firebase token, never from request data.
    safe_type = re.sub(r"[^a-zA-Z0-9_.-]", "_", record.record_type)[:64]
    object_name = f"users/{uid}/{safe_type}/{secrets.token_hex(16)}.json.enc"
    encrypted = encrypt_envelope(raw)
    blob = bucket.blob(object_name)
    blob.upload_from_string(
        encrypted,
        content_type="application/vnd.sentinel.encrypted+json",
        if_generation_match=0,
    )
    publish_metadata(uid, safe_type, object_name)
    return {"stored": True, "record_type": safe_type, "record_id": object_name.rsplit("/", 1)[-1]}


@app.get("/healthz")
async def healthz():
    return {"status": "ok", "service": "sentinel-api"}


@app.post("/v1/events")
async def create_event(record: Record, user: dict = Depends(current_user)):
    return await store_record(record, user, MAX_EVENT_BYTES)


@app.post("/v1/backups")
async def create_backup(record: Record, user: dict = Depends(current_user)):
    return await store_record(record, user, MAX_BACKUP_BYTES)


@app.get("/v1/me")
async def who_am_i(user: dict = Depends(current_user)):
    return {"authenticated": True, "uid": user["uid"]}
