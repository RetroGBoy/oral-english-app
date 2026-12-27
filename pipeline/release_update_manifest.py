#!/usr/bin/env python3
"""Generate the static OTA update descriptor (update.json) from a signed release APK.

Usage:
    python3 pipeline/release_update_manifest.py \
        --apk /path/to/OralEnglish_1.0.0-20261227.1.apk \
        --base-url https://updates.example.com/ \
        --notes "优化口语练习体验" \
        --out /path/to/update.json
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
from urllib.parse import urlparse

VERSION_RE = re.compile(r"^(\d+\.\d+\.\d+)-(\d{8})\.(\d{1,2})$")
SHA_RE = re.compile(r"^[a-fA-F0-9]{64}$")


def read_badging(apk_path):
    aapt2 = shutil.which("aapt2") or "/root/android-sdk/build-tools/35.0.0/aapt2"
    result = subprocess.run([aapt2, "dump", "badging", apk_path], capture_output=True, text=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.strip() or "aapt2 dump badging failed")
    first = result.stdout.splitlines()[0]
    code = re.search(r"versionCode='(\d+)'", first)
    name = re.search(r"versionName='([^']+)'", first)
    pkg = re.search(r"name='([^']+)'", first)
    if not (code and name and pkg):
        raise RuntimeError("cannot read versionCode/versionName/package from APK")
    return pkg.group(1), int(code.group(1)), name.group(1)


def sha256_and_size(path):
    h = hashlib.sha256()
    size = 0
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
            size += len(chunk)
    return h.hexdigest(), size


def build_manifest(apk_path, base_url, notes="", min_version_code=0):
    pkg, version_code, version_name = read_badging(apk_path)
    if pkg != "com.oralenglish.app":
        raise ValueError(f"unexpected package: {pkg}")
    match = VERSION_RE.match(version_name)
    if not match:
        raise ValueError(f"version_name '{version_name}' must fuse the build date: <base>-yyyyMMdd.<seq>")
    compact_date, seq = match.group(2), int(match.group(3))
    expected_code = int(compact_date) * 100 + seq
    if version_code != expected_code:
        raise ValueError(f"versionCode {version_code} does not match date-fused {expected_code}")
    release_date = f"{compact_date[:4]}-{compact_date[4:6]}-{compact_date[6:8]}"

    parsed = urlparse(base_url)
    if parsed.scheme not in ("https", "http") or not parsed.netloc:
        raise ValueError("base-url must be an absolute https URL (http allowed on loopback only)")
    if parsed.scheme == "http" and parsed.hostname not in ("localhost", "127.0.0.1", "::1"):
        raise ValueError("plain http base-url is allowed on loopback only")
    apk_url = base_url.rstrip("/") + "/" + os.path.basename(apk_path)
    digest, size = sha256_and_size(apk_path)
    return {
        "version_name": version_name,
        "version_code": version_code,
        "release_date": release_date,
        "apk_url": apk_url,
        "sha256": digest,
        "size_bytes": size,
        "notes": notes[:400],
        "min_version_code": min_version_code,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", required=True)
    parser.add_argument("--base-url", required=True)
    parser.add_argument("--notes", default="")
    parser.add_argument("--min-version-code", type=int, default=0)
    parser.add_argument("--out", default=None)
    args = parser.parse_args()
    if not os.path.isfile(args.apk):
        print(f"APK not found: {args.apk}", file=sys.stderr)
        return 1
    try:
        manifest = build_manifest(args.apk, args.base_url, args.notes, args.min_version_code)
    except (RuntimeError, ValueError) as e:
        print(f"FAIL: {e}", file=sys.stderr)
        return 1
    text = json.dumps(manifest, ensure_ascii=False, indent=2) + "\n"
    if args.out:
        os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
        with open(args.out, "w", encoding="utf-8") as f:
            f.write(text)
        print(f"Wrote {args.out}")
    else:
        print(text, end="")
    return 0


if __name__ == "__main__":
    sys.exit(main())
