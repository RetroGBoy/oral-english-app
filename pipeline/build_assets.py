#!/usr/bin/env python3
"""Build-time asset pipeline: hash authored sources, emit manifest, optionally synthesize audio."""
import argparse
import hashlib
import json
import os
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
VERSION_SOURCES = {
    "0.1": [
        "content/lexicon/chunk_seed_v0.1.json",
        "content/scenes/scene_seed_v0.1.json",
        "content/prompts/prompt_seed_v0.1.json",
        "content/minimal_pairs/minimal_pairs_v0.1.json",
    ],
    "0.2": [
        "content/lexicon/chunk_seed_v0.2.json",
        "content/scenes/scene_seed_v0.2.json",
        "content/prompts/prompt_seed_v0.2.json",
        "content/minimal_pairs/minimal_pairs_v0.2.json",
    ],
    "1.0": [
        "content/lexicon/chunk_seed_v1.0.json",
        "content/scenes/scene_seed_v1.0.json",
        "content/prompts/prompt_seed_v1.0.json",
        "content/minimal_pairs/minimal_pairs_v1.0.json",
    ],
    "2.0": [
        "content/lexicon/chunk_seed_v2.0.json",
        "content/scenes/scene_seed_v2.0.json",
        "content/prompts/prompt_seed_v2.0.json",
        "content/minimal_pairs/minimal_pairs_v2.0.json",
    ],
}
REQUIRED_KEYS = {"origin", "source_id", "license", "review_status", "ai_generated_flag"}
ALLOWED_ORIGINS = {"self_authored", "open_corpus", "public_domain"}
ALLOWED_LICENSES = {"MIT", "Apache-2.0", "BSD-3-Clause", "CC0-1.0", "CC-BY-2.0-FR", "CC-BY-4.0"}


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true", help="only validate & hash, no synthesis")
    ap.add_argument("--version", default="0.2", choices=sorted(VERSION_SOURCES))
    ap.add_argument("--out", default=None)
    args = ap.parse_args()
    out = args.out or f"content/manifest/asset_manifest.v{args.version}.json"
    sources = VERSION_SOURCES[args.version]

    entries = []
    total_items = 0
    for rel in sources:
        p = os.path.join(ROOT, rel)
        assert os.path.isfile(p), rel
        data = json.load(open(p, encoding="utf-8"))
        items = data.get("items", [])
        for item in items:
            missing = REQUIRED_KEYS - set(item)
            assert not missing, (rel, item.get("id"), missing)
            assert item["origin"] in ALLOWED_ORIGINS, (rel, item.get("id"))
            assert item["license"] in ALLOWED_LICENSES, (rel, item.get("id"))
            assert isinstance(item["ai_generated_flag"], bool), (rel, item.get("id"))
            if item["origin"] == "self_authored":
                assert item["ai_generated_flag"] is True, (rel, item.get("id"))
        total_items += len(items)
        entries.append({
            "path": rel, "sha256": sha256(p), "item_count": len(items),
            "license": "mixed:CC-BY-2.0-FR/CC-BY-4.0/MIT/BSD-3-Clause" if args.version == "2.0" else "MIT",
            "origin": "open_corpus" if args.version == "2.0" else "self_authored",
            "ai_generated_flag": args.version != "2.0",
        })

    if args.version == "2.0":
        # The v2.0 manifest is produced by pipeline/build_open_corpus.py, which owns audio
        # attribution and human-recording metadata; never overwrite it with the legacy template.
        print(f"OK: validated {total_items} open-corpus items across {len(entries)} sources (manifest owned by build_open_corpus.py)")
        return 0

    audio_rel_dir = "content/audio" if args.version == "0.1" else f"content/audio/v{args.version}"
    audio_manifest_path = os.path.join(ROOT, audio_rel_dir, "audio_manifest.json")
    audio_assets = []
    if os.path.isfile(audio_manifest_path):
        am = json.load(open(audio_manifest_path, encoding="utf-8"))
        for a in am["assets"]:
            wav = os.path.join(ROOT, audio_rel_dir, f"{a['asset_id'].replace('aud_', '')}.wav")
            assert os.path.isfile(wav), wav
            assert sha256(wav) == a["sha256"], a["asset_id"]
            assert a["ai_generated_flag"] is True and a["model_id"] and a["license_id"]
            audio_assets.append(a)

    manifest = {
        "version": f"{args.version}.0",
        "generated_by": "pipeline/build_assets.py",
        "audio_synthesis": {
            "model_id": "kokoro-82m", "license_id": "Apache-2.0",
            "dual_label": True, "voice_profile_id": "neutral_en_v1",
            "audio_dir": audio_rel_dir,
            "status": "synthesized" if audio_assets else ("dry_run" if args.dry_run else "pending_weights"),
        },
        "sources": entries,
        "audio_assets": audio_assets,
        "total_authored_items": total_items,
        "capacity_budget_mb": {"core_offline_package": [160, 220], "full_12_domain_packages": [500, 1500]},
    }
    out_path = os.path.join(ROOT, out)
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print(f"OK: {total_items} authored items, {len(entries)} sources hashed -> {out}")
    if not args.dry_run:
        print("NOTE: install kokoro-onnx and pin model weights/sha256 in models/README.md before synthesis.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
