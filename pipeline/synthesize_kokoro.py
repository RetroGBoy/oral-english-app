#!/usr/bin/env python3
"""Build-time synthesis of demo audio using open-licensed Kokoro-82M (Apache-2.0).

Zero human recordings, zero commercial voice licenses, zero voice cloning.
Every output WAV carries a dual-label sidecar (explicit notice + implicit metadata).
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
LEXICON = os.path.join(ROOT, "content", "lexicon", "chunk_seed_v0.1.json")


def sha256(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--limit", type=int, default=8)
    ap.add_argument("--voice", default="af_alloy")
    ap.add_argument("--lang", default="a")
    ap.add_argument("--out", default="content/audio")
    ap.add_argument("--lexicon", default=LEXICON)
    args = ap.parse_args()

    try:
        from kokoro import KPipeline
    except ImportError as exc:
        print("ERROR: kokoro package is required", exc, file=sys.stderr)
        return 2

    items = json.load(open(os.path.join(ROOT, args.lexicon), encoding="utf-8"))["items"][: args.limit]
    out_dir = os.path.join(ROOT, args.out)
    os.makedirs(out_dir, exist_ok=True)
    pipeline = KPipeline(lang_code=args.lang)
    produced = []

    for item in items:
        chunks = []
        for _, _, audio in pipeline(item["en"], voice=args.voice, speed=1.0):
            arr = np.asarray(audio, dtype=np.float32)
            chunks.append(resample_poly(arr, 2, 3))  # 24 kHz -> 16 kHz
        if not chunks:
            raise RuntimeError(f"no audio produced for {item['id']}")
        pcm = np.concatenate(chunks)
        peak = float(np.max(np.abs(pcm)))
        if peak <= 0:
            raise RuntimeError(f"silent synthesis for {item['id']}")
        pcm = pcm * (0.85 / peak)
        pcm_i16 = np.clip(pcm * 32767.0, -32767, 32767).astype("<i2")
        wav_path = os.path.join(out_dir, f"{item['id']}.wav")
        sf.write(wav_path, pcm_i16, 16000, subtype="PCM_16")
        sidecar = {
            "asset_id": f"aud_{item['id']}",
            "text": item["en"],
            "model_id": "kokoro-82m",
            "license_id": "Apache-2.0",
            "voice_profile_id": "neutral_en_v1",
            "ai_generated_flag": True,
            "explicit_label": "AI 合成示范音",
            "sample_rate": 16000,
            "channels": 1,
            "duration_sec": round(len(pcm_i16) / 16000.0, 3),
            "sha256": sha256(wav_path),
        }
        with open(os.path.join(out_dir, f"{item['id']}.json"), "w", encoding="utf-8") as f:
            json.dump(sidecar, f, ensure_ascii=False, indent=2)
            f.write("\n")
        produced.append(sidecar)
        print(f"OK: {item['id']} {sidecar['duration_sec']}s")

    with open(os.path.join(out_dir, "audio_manifest.json"), "w", encoding="utf-8") as f:
        json.dump({"version": "0.1.0", "count": len(produced), "assets": produced}, f, ensure_ascii=False, indent=2)
        f.write("\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
