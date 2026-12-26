"""Asset manifest verification, dual-directory atomic switch and one-tap rollback (23.3)."""
from __future__ import annotations

import hashlib
import json
import os
from pathlib import Path


def sha256(path: str | Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def verify_manifest(manifest_path: str | Path, root: str | Path) -> dict:
    root = Path(root)
    manifest = json.loads(Path(manifest_path).read_text(encoding="utf-8"))
    for entry in manifest["sources"]:
        p = root / entry["path"]
        if not p.is_file():
            raise FileNotFoundError(entry["path"])
        actual = sha256(p)
        if actual != entry["sha256"]:
            raise ValueError(f"sha256 mismatch: {entry['path']}")
    return manifest


def atomic_switch(pointer_path: str | Path, next_dir: str | Path, next_manifest: str | Path) -> None:
    """Swap a pointer atomically; content lives in two directories (A/B)."""
    pointer = Path(pointer_path)
    pointer.parent.mkdir(parents=True, exist_ok=True)
    payload = json.dumps({"active_dir": str(next_dir), "manifest": str(next_manifest)}, ensure_ascii=False)
    tmp = pointer.with_suffix(".tmp")
    tmp.write_text(payload, encoding="utf-8")
    os.replace(tmp, pointer)


def rollback(pointer_path: str | Path, previous_snapshot: dict) -> dict:
    atomic_switch(pointer_path, previous_snapshot["active_dir"], previous_snapshot["manifest"])
    return json.loads(Path(pointer_path).read_text(encoding="utf-8"))
