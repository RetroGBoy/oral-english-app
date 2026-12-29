#!/usr/bin/env python3
"""Validate platform-neutral contracts and whitelist invariants."""
import json
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
SPEC = os.path.join(ROOT, "app", "core", "spec")
SCHEMA = os.path.join(ROOT, "app", "core", "schema")


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def main():
    dc = load(os.path.join(SPEC, "data_contract.json"))
    sm = load(os.path.join(SPEC, "state_machine.json"))
    fr = load(os.path.join(SPEC, "feedback_rules.json"))
    lw = load(os.path.join(SPEC, "license_whitelist.json"))
    du = load(os.path.join(SCHEMA, "db_u_sync.json"))

    forbidden = set(dc["on_device_only_fields"])
    whitelist = set(dc["db_u_whitelist"])
    assert not (forbidden & whitelist), f"whitelist leak: {forbidden & whitelist}"
    assert set(du["required"]) == whitelist, "DB-U schema must match whitelist exactly"
    assert du["additionalProperties"] is False, "DB-U must deny additional properties"

    for name, machine in sm["machines"].items():
        valid = set(machine["states"]) | {"ANY"}
        for t in machine["transitions"]:
            assert t["from"] in valid, (name, t)
            assert t["to"] in valid, (name, t)

    assert fr["tone_tiers"]["T3"] == "slightly_exaggerated"
    assert fr["budget"]["T3_per_week_max"] <= 2
    assert fr["public_ranking_default"] is False and fr["audio_share_default"] is False

    allowed = {
        "Apache-2.0", "MIT", "BSD-3-Clause", "Simplified BSD", "ISC",
        "CC0-1.0", "CC BY-SA 4.0", "CC0-1.0 / Public Domain",
        "CC-BY-4.0", "CC0-1.0 / CC-BY-2.0-FR", "CC-BY-4.0 / CC0-1.0",
    }
    for c in lw["components"]:
        assert c["license"] in allowed, (c["id"], c["license"])
        assert "NC" not in c["license"] and "ND" not in c["license"], c["id"]

    ddl = open(os.path.join(SCHEMA, "db_l.sqlite.sql"), encoding="utf-8").read()
    assert re.search(r"CREATE TABLE IF NOT EXISTS dsr_state", ddl)
    assert not re.search(r"(?i)(audio_bytes|voiceprint|asr_transcript)\s+(BLOB|TEXT)", ddl), "DB-L must not store raw audio/biometrics"
    return 0


if __name__ == "__main__":
    sys.exit(main())
