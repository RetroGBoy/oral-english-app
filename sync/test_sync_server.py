"""Server-side DB-U boundary tests: strict 8-field whitelist, conflict safety, revocation cascade."""
import json
import os
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ROOT)


def valid_payload(seq: int = 1, aid: str = "a" * 64, bucket: str = "2026-12-26T10:00:00Z") -> dict:
    return {
        "snapshot_seq": seq,
        "account_id_hash": aid,
        "level_band": "data_accumulating",
        "level_uncertainty": 0.5,
        "dimension_vector": [0.0, 0.0, 0.0, 0.0, 0.0],
        "mastery_progress": {"reviewed_count": 0, "stable_count": 0},
        "engagement_summary": {
            "active_sessions_bucket": 0,
            "voluntary_extra_bucket": 0,
            "return_after_frustration": 0,
        },
        "created_at_bucket": bucket,
    }


def test_end_to_end_boundary():
    from fastapi.testclient import TestClient
    import sync.server as srv

    with tempfile.TemporaryDirectory() as tmp:
        srv.DB_PATH = srv.Path(tmp) / "db_u.sqlite"
        srv.init_db()
        client = TestClient(srv.app)
        aid = "b" * 64
        assert client.get("/healthz").json() == {"status": "OK", "whitelist_fields": 8, "audio_endpoint": False}

        # Pairing requires only account_id_hash; no plaintext device id.
        pair = client.post("/v1/pair", json={"account_id_hash": aid})
        assert pair.status_code == 200
        token = pair.json()["pairing_token"]
        headers = {"Authorization": f"Bearer {token}"}

        # Exactly 8 fields accepted.
        r = client.post("/v1/snapshot", json=valid_payload(1, aid), headers=headers)
        assert r.status_code == 200 and r.json()["status"] == "ACKED"

        # One extra field rejected (audio/transcript/item trace cannot pass).
        for forbidden in ("audio_bytes", "asr_transcript", "voiceprint", "item_level_sequence", "hint_level_trace"):
            p = valid_payload(2, aid)
            p[forbidden] = "leak"
            assert client.post("/v1/snapshot", json=p, headers=headers).status_code == 422

        # Missing field rejected.
        p = valid_payload(2, aid)
        p.pop("created_at_bucket")
        assert client.post("/v1/snapshot", json=p, headers=headers).status_code == 422

        # Millisecond timestamp rejected (hour bucket enforced).
        assert client.post("/v1/snapshot", json=valid_payload(2, aid, "2026-12-26T10:15:30Z"), headers=headers).status_code == 422

        # Nested extra field rejected.
        p = valid_payload(2, aid)
        p["engagement_summary"]["raw_click_trace"] = 3
        assert client.post("/v1/snapshot", json=p, headers=headers).status_code == 422

        # Equal/older seq -> 409 CONFLICT, never silently overwrites DB-L or server snapshot.
        assert client.post("/v1/snapshot", json=valid_payload(1, aid), headers=headers).status_code == 409
        got = client.get("/v1/snapshot", headers=headers).json()["snapshot"]
        assert got["snapshot_seq"] == 1

        # Newer seq accepted.
        assert client.post("/v1/snapshot", json=valid_payload(2, aid), headers=headers).status_code == 200

        # Revocation cascades hard deletion of snapshots and tokens.
        rev = client.post("/v1/revoke", headers=headers)
        assert rev.status_code == 200 and rev.json()["deleted_snapshots"] == 1
        assert client.get("/v1/snapshot", headers=headers).status_code == 401
        import sqlite3
        with sqlite3.connect(srv.DB_PATH) as con:
            assert con.execute("SELECT COUNT(*) FROM account_snapshot").fetchone()[0] == 0
            assert con.execute("SELECT COUNT(*) FROM pairing_token").fetchone()[0] == 0


if __name__ == "__main__":
    test_end_to_end_boundary()
    print("OK: sync server boundary tests passed")
