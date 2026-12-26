#!/usr/bin/env python3
"""CI assertion 5: forbidden claims, private-field leaks and sensitive log patterns."""
import json
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
FR = json.load(open(os.path.join(ROOT, "app", "core", "spec", "feedback_rules.json"), encoding="utf-8"))
DC = json.load(open(os.path.join(ROOT, "app", "core", "spec", "data_contract.json"), encoding="utf-8"))

SCAN_DIRS = ["app/core/spec", "app/core/schema", "content", "pipeline", "compliance", "app/android"]
SKIP_NAMES = {"feedback_rules.json", "REQ.md", "NOTICES.md"}
SENSITIVE_LOG = re.compile(r"(?i)(Log\.[dvie]\([^\n]*(audio|transcript|utterance|voiceprint|mfcc)|print\([^\n]*(audio_bytes|asr_transcript|voiceprint))")

errors = []
for d in SCAN_DIRS:
    base = os.path.join(ROOT, d)
    if not os.path.isdir(base):
        continue
    for dirpath, _, names in os.walk(base):
        for name in names:
            if name in SKIP_NAMES or not name.endswith((".json", ".md", ".py", ".kt", ".sql", ".xml", ".kts")):
                continue
            p = os.path.join(dirpath, name)
            text = open(p, encoding="utf-8", errors="ignore").read()
            rel = os.path.relpath(p, ROOT)
            for term in FR["forbidden_terms"]:
                if term in text and "forbidden_terms" not in text:
                    errors.append(f"{rel}: forbidden term '{term.strip()}'")
            if SENSITIVE_LOG.search(text):
                errors.append(f"{rel}: sensitive log/print pattern")

# Whitelist invariant re-check
assert not (set(DC["on_device_only_fields"]) & set(DC["db_u_whitelist"]))

if errors:
    print("FAIL:", *errors, sep="\n  ")
    sys.exit(1)
print("OK: forbidden claims = 0, sensitive log patterns = 0, whitelist disjoint")
