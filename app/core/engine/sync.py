"""DB-U minimal snapshot whitelist, coarse timestamps, conflict arbitration and revocation."""
from __future__ import annotations

import datetime as dt
import json
import os
from typing import Callable

CONTRACT_PATH = os.path.abspath(
    os.path.join(os.path.dirname(__file__), "..", "spec", "data_contract.json")
)
SCHEMA_PATH = os.path.abspath(
    os.path.join(os.path.dirname(__file__), "..", "schema", "db_u_sync.json")
)


def load_contract():
    with open(CONTRACT_PATH, encoding="utf-8") as f:
        return json.load(f)


def load_schema():
    with open(SCHEMA_PATH, encoding="utf-8") as f:
        return json.load(f)


def coarse_bucket(epoch: int) -> str:
    """Hour bucket only; no exact timestamp leaves the device."""
    return dt.datetime.fromtimestamp(epoch, dt.timezone.utc).strftime("%Y-%m-%dT%H:00:00Z")


def build_snapshot(raw: dict, contract: dict | None = None, schema: dict | None = None) -> dict:
    contract = contract or load_contract()
    schema = schema or load_schema()
    whitelist = set(contract["db_u_whitelist"])
    forbidden = set(contract["on_device_only_fields"])
    leaked = (set(raw) & forbidden) | (set(raw) - whitelist)
    if leaked:
        raise ValueError(f"DB-U whitelist violation: {sorted(leaked)}")
    required = set(schema["required"])
    if set(raw) != required:
        raise ValueError(f"DB-U must contain exactly {len(required)} fields")
    if "created_at_bucket" in raw:
        raw = dict(raw)
        raw["created_at_bucket"] = coarse_bucket(
            dt.datetime.strptime(raw["created_at_bucket"], "%Y-%m-%dT%H:00:00Z")
            .replace(tzinfo=dt.timezone.utc)
            .timestamp()
        )
    return dict(raw)


def resolve_conflict(
    local_seq: int,
    remote_seq: int,
    local_device_priority: int,
    remote_device_priority: int,
    user_choice: str | None = None,
) -> str:
    """Never silently overwrite DB-L with a remote snapshot."""
    if local_seq == remote_seq and local_device_priority == remote_device_priority:
        return "no_conflict"
    winner = "local" if (local_seq, local_device_priority) >= (remote_seq, remote_device_priority) else "remote"
    if winner == "local":
        return "keep_local"
    if user_choice == "accept_remote":
        return "accept_remote_after_confirmation"
    return "hold_and_ask_user"


def cascade_delete(
    account_id_hash: str,
    cloud_delete: Callable[[str], None],
    local_unlink: Callable[[str], None],
) -> None:
    cloud_delete(account_id_hash)
    local_unlink(account_id_hash)
