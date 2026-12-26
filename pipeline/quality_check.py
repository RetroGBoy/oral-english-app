#!/usr/bin/env python3
"""Check synthesized audio duration, clipping, sample rate and dual-label sidecars."""
import argparse
import json
import os
import sys
import wave


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", default="content/audio")
    args = ap.parse_args()
    d = os.path.join(os.path.dirname(os.path.dirname(__file__)), args.dir)
    files = sorted(f for f in os.listdir(d) if f.endswith(".wav")) if os.path.isdir(d) else []
    for f in files:
        meta = os.path.splitext(f)[0] + ".json"
        assert os.path.isfile(os.path.join(d, meta)), f"missing dual-label sidecar for {f}"
        m = json.load(open(os.path.join(d, meta), encoding="utf-8"))
        assert m.get("ai_generated_flag") is True and m.get("model_id") and m.get("license_id"), meta
        with wave.open(os.path.join(d, f), "rb") as w:
            assert w.getframerate() == 16000, f
            assert w.getnchannels() == 1, f
            assert w.getsampwidth() == 2, f
            frames = w.readframes(w.getnframes())
            assert 0.3 <= w.getnframes() / w.getframerate() <= 30.0, f
        import array
        pcm = array.array("h")
        pcm.frombytes(frames)
        peak = max(abs(x) for x in pcm) if pcm else 0
        rms = (sum(x * x for x in pcm) / max(1, len(pcm))) ** 0.5
        assert peak < 32767, f"{f}: clipping"
        assert rms > 100.0, f"{f}: near-silent"
        assert "voice_profile_id" in m and "sha256" in m, meta
    print(f"OK: audio quality checked ({len(files)} files)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
