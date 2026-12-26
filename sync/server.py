#!/usr/bin/env python3
"""Minimal self-hosted DB-U sync service.

Invariants (app/core/schema/db_u_sync.json):
- Exactly 8 whitelisted snapshot fields, nested objects closed, hour-bucket timestamps.
- Strict JSON Schema validation on the server: one extra or missing field -> 422.
- Conflict (older/equal snapshot_seq) returns 409; never silently overwrites DB-L.
- Signed pairing token; no plaintext device id; HMAC-SHA256 only.
- Revocation cascades hard deletion of every stored snapshot and token for that account hash.
- No audio, voiceprint, transcript or item-level behavior endpoint exists.
"""
from __future__ import annotations

import hashlib
import hmac
import json
import os
import secrets
import sqlite3
import time
from pathlib import Path

from fastapi import Depends, FastAPI, Header, HTTPException, Request, status
from fastapi.responses import JSONResponse

ROOT = Path(__file__).resolve().parent.parent
SCHEMA_PATH = ROOT / "app/core/schema/db_u_sync.json"
SCHEMA = json.loads(SCHEMA_PATH.read_text(encoding="utf-8"))
WHITELIST = set(SCHEMA["required"])
DB_PATH = Path(os.environ.get("SYNC_DB_PATH", str(ROOT / "sync/db_u.sqlite")))
SECRET = os.environ.get("SYNC_HMAC_SECRET", "local-dev-only-change-before-deploy")

try:
    import jsonschema
except ImportError:  # pragma: no cover - fallback validator uses the same schema file
    jsonschema = None

app = FastAPI(title="OralEnglish Minimal Snapshot Sync", version="1.0.0")


def init_db() -> None:
    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    with sqlite3.connect(DB_PATH) as con:
        con.execute("""CREATE TABLE IF NOT EXISTS account_snapshot (
            account_id_hash TEXT PRIMARY KEY,
            payload TEXT NOT NULL,
            updated_at INTEGER NOT NULL
        )""")
        con.execute("""CREATE TABLE IF NOT EXISTS pairing_token (
            token_hash TEXT PRIMARY KEY,
            account_id_hash TEXT NOT NULL,
            created_at INTEGER NOT NULL
        )""")
        con.execute("""CREATE TABLE IF NOT EXISTS audit_log (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            account_id_hash TEXT NOT NULL,
            action TEXT NOT NULL,
            field_count INTEGER NOT NULL,
            created_at INTEGER NOT NULL
        )""")
        con.commit()


init_db()


def _validate_schema(payload: dict) -> None:
    if set(payload.keys()) != WHITELIST:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail={"code": "E-SY-01", "message": "payload keys must be exactly the 8 DB-U whitelisted fields"},
        )
    if jsonschema is None:
        # Minimal deterministic structural check against the same schema contract.
        import re
        assert isinstance(payload["snapshot_seq"], int) and payload["snapshot_seq"] >= 1
        assert re.fullmatch(r"[a-f0-9]{64}", payload["account_id_hash"])
        assert payload["level_band"] in {"A1", "A2", "B1", "B2", "C1", "data_accumulating", None}
        assert 0 <= payload["level_uncertainty"] <= 1
        assert isinstance(payload["dimension_vector"], list) and len(payload["dimension_vector"]) == 5
        assert set(payload["mastery_progress"]) == {"reviewed_count", "stable_count"}
        assert set(payload["engagement_summary"]) == {
            "active_sessions_bucket", "voluntary_extra_bucket", "return_after_frustration"
        }
        assert re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:00:00Z", payload["created_at_bucket"])
    else:
        try:
            jsonschema.validate(payload, SCHEMA)
        except jsonschema.ValidationError as exc:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                detail={"code": "E-SY-02", "message": str(exc.message)},
            ) from exc


def sign_pairing_token(account_id_hash: str, nonce: str) -> str:
    msg = f"{account_id_hash}:{nonce}".encode("utf-8")
    sig = hmac.new(SECRET.encode("utf-8"), msg, hashlib.sha256).hexdigest()
    return f"{nonce}.{sig}"


def verify_pairing_token(token: str, account_id_hash: str) -> bool:
    parts = token.split(".")
    if len(parts) != 2:
        return False
    expected = sign_pairing_token(account_id_hash, parts[0])
    return hmac.compare_digest(expected, token)


def account_from_token(authorization: str | None = Header(default=None)) -> str:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail={"code": "E-SY-03", "message": "pairing token required"})
    token = authorization[7:]
    with sqlite3.connect(DB_PATH) as con:
        row = con.execute(
            "SELECT account_id_hash FROM pairing_token WHERE token_hash=?",
            (hashlib.sha256(token.encode()).hexdigest(),),
        ).fetchone()
    if not row:
        raise HTTPException(status_code=401, detail={"code": "E-SY-04", "message": "pairing revoked or unknown"})
    return row[0]


@app.post("/v1/pair")
def pair(body: dict):
    if set(body.keys()) != {"account_id_hash"}:
        raise HTTPException(status_code=422, detail={"code": "E-SY-05", "message": "pair accepts only account_id_hash"})
    aid = body["account_id_hash"]
    import re
    if not isinstance(aid, str) or not re.fullmatch(r"[a-f0-9]{64}", aid):
        raise HTTPException(status_code=422, detail={"code": "E-SY-06", "message": "invalid account_id_hash"})
    token = sign_pairing_token(aid, secrets.token_hex(16))
    with sqlite3.connect(DB_PATH) as con:
        con.execute(
            "INSERT OR REPLACE INTO pairing_token VALUES (?,?,?)",
            (hashlib.sha256(token.encode()).hexdigest(), aid, int(time.time())),
        )
        con.commit()
    return {"status": "PAIRED", "pairing_token": token}


@app.post("/v1/snapshot")
async def upload_snapshot(request: Request, account_id_hash: str = Depends(account_from_token)):
    try:
        payload = await request.json()
    except Exception as exc:
        raise HTTPException(status_code=400, detail={"code": "E-SY-07", "message": "invalid JSON"}) from exc
    if not isinstance(payload, dict):
        raise HTTPException(status_code=422, detail={"code": "E-SY-08", "message": "object required"})
    _validate_schema(payload)
    if payload["account_id_hash"] != account_id_hash:
        raise HTTPException(status_code=403, detail={"code": "E-SY-09", "message": "token/account mismatch"})
    with sqlite3.connect(DB_PATH) as con:
        row = con.execute(
            "SELECT payload FROM account_snapshot WHERE account_id_hash=?", (account_id_hash,)
        ).fetchone()
        current = json.loads(row[0]) if row else None
        if current and payload["snapshot_seq"] <= current["snapshot_seq"]:
            con.execute(
                "INSERT INTO audit_log (account_id_hash, action, field_count, created_at) VALUES (?,?,?,?)",
                (account_id_hash, "CONFLICT", len(payload), int(time.time())),
            )
            con.commit()
            return JSONResponse(
                status_code=409,
                content={"status": "CONFLICT", "code": "E-SY-10", "server_seq": current["snapshot_seq"]},
            )
        con.execute(
            "INSERT OR REPLACE INTO account_snapshot VALUES (?,?,?)",
            (account_id_hash, json.dumps(payload, ensure_ascii=False, sort_keys=True), int(time.time())),
        )
        con.execute(
            "INSERT INTO audit_log (account_id_hash, action, field_count, created_at) VALUES (?,?,?,?)",
            (account_id_hash, "ACKED", len(payload), int(time.time())),
        )
        con.commit()
    return {"status": "ACKED", "snapshot_seq": payload["snapshot_seq"]}


@app.get("/v1/snapshot")
def get_snapshot(account_id_hash: str = Depends(account_from_token)):
    with sqlite3.connect(DB_PATH) as con:
        row = con.execute(
            "SELECT payload FROM account_snapshot WHERE account_id_hash=?", (account_id_hash,)
        ).fetchone()
    return {"status": "OK", "snapshot": json.loads(row[0]) if row else None}


@app.post("/v1/revoke")
def revoke(account_id_hash: str = Depends(account_from_token)):
    with sqlite3.connect(DB_PATH) as con:
        cur = con.execute("DELETE FROM account_snapshot WHERE account_id_hash=?", (account_id_hash,))
        tokens = con.execute("DELETE FROM pairing_token WHERE account_id_hash=?", (account_id_hash,))
        con.execute(
            "INSERT INTO audit_log (account_id_hash, action, field_count, created_at) VALUES (?,?,?,?)",
            (account_id_hash, "REVOKED", 0, int(time.time())),
        )
        con.commit()
    return {"status": "REVOKED", "deleted_snapshots": cur.rowcount, "deleted_tokens": tokens.rowcount}


@app.get("/healthz")
def healthz():
    return {"status": "OK", "whitelist_fields": len(WHITELIST), "audio_endpoint": False}
