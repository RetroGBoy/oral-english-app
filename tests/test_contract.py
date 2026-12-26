import hashlib
import json
import os
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
sys.path.insert(0, os.path.join(ROOT, "app", "core", "scripts"))


def test_contract_validator_passes():
    r = subprocess.run([sys.executable, os.path.join(ROOT, "app/core/scripts/validate_contract.py")], capture_output=True, text=True)
    assert r.returncode == 0, r.stderr + r.stdout


def test_manifest_hashes_match_sources():
    m = json.load(open(os.path.join(ROOT, "content/manifest/asset_manifest.v0.1.json"), encoding="utf-8"))
    for entry in m["sources"]:
        p = os.path.join(ROOT, entry["path"])
        h = hashlib.sha256(open(p, "rb").read()).hexdigest()
        assert h == entry["sha256"], entry["path"]
        data = json.load(open(p, encoding="utf-8"))
        assert len(data["items"]) == entry["item_count"]
        assert all(i["origin"] == "self_authored" for i in data["items"])


def test_db_u_schema_matches_whitelist():
    dc = json.load(open(os.path.join(ROOT, "app/core/spec/data_contract.json"), encoding="utf-8"))
    du = json.load(open(os.path.join(ROOT, "app/core/schema/db_u_sync.json"), encoding="utf-8"))
    assert set(du["required"]) == set(dc["db_u_whitelist"])
    assert du["additionalProperties"] is False
    assert not (set(dc["on_device_only_fields"]) & set(dc["db_u_whitelist"]))


def test_emotional_value_is_engagement_mechanism():
    fr = json.load(open(os.path.join(ROOT, "app/core/spec/feedback_rules.json"), encoding="utf-8"))
    assert "engagement" in fr["positioning"]
    assert fr["budget"]["T3_per_week_max"] <= 2
    assert fr["public_ranking_default"] is False
    assert fr["required_evidence_binding"] is True
