"""Verify the v2.0 open-corpus pack: provenance, license hygiene, hashes and audio linkage."""
import hashlib
import json
import os
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
MANIFEST = os.path.join(ROOT, "content", "manifest", "asset_manifest.v2.0.json")
AUDIO_DIR = os.path.join(ROOT, "content", "audio", "v2.0")
ALLOWED_ORIGINS = {"self_authored", "open_corpus", "public_domain"}
ALLOWED_LICENSES = {"MIT", "Apache-2.0", "BSD-3-Clause", "CC0-1.0", "CC-BY-2.0-FR", "CC-BY-4.0"}
ALLOWED_AUDIO_LICENSES = {"CC-BY-4.0", "CC BY 4.0", "CC0-1.0", "CC0 1.0", "Apache-2.0", "MIT"}


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def test_v2_manifest_hashes_and_provenance():
    assert os.path.isfile(MANIFEST)
    m = json.load(open(MANIFEST, encoding="utf-8"))
    assert m["version"] == "2.0.0"
    for s in m["sources"]:
        p = os.path.join(ROOT, s["path"])
        assert os.path.isfile(p), s["path"]
        assert sha256(p) == s["sha256"], s["path"]
        data = json.load(open(p, encoding="utf-8"))
        assert len(data["items"]) == s["item_count"]
        for item in data["items"]:
            for key in ("origin", "source_id", "license", "review_status", "ai_generated_flag",
                        "attribution"):
                assert key in item, (s["path"], item.get("id"), key)
            assert item["origin"] in ALLOWED_ORIGINS, item
            assert item["license"] in ALLOWED_LICENSES, item
            assert isinstance(item["ai_generated_flag"], bool), item
            assert "NC" not in item["license"] and "ND" not in item["license"]


def test_v2_chunks_link_real_audio_and_phonetics():
    chunks = json.load(open(os.path.join(ROOT, "content", "lexicon", "chunk_seed_v2.0.json"),
                            encoding="utf-8"))["items"]
    m = json.load(open(MANIFEST, encoding="utf-8"))
    audio = {a["asset_id"]: a for a in m["audio_assets"]}
    assert len(chunks) >= 900, len(chunks)
    assert len(audio) >= 300, len(audio)
    linked = 0
    ipa_count = 0
    cue_count = 0
    for c in chunks:
        assert c["cefr_ref"] in {"A1", "A2", "B1", "B2"}
        assert c["domain"]
        assert len(c["en"].split()) >= 3
        aid = c["audio_asset_id"]
        if aid:
            linked += 1
            a = audio[aid]
            assert a["text"] == c["en"], (c["id"], a["asset_id"])
            assert a["license_id"] in ALLOWED_AUDIO_LICENSES, a
            assert a["attribution"] and a["source_id"]
            wav = os.path.join(AUDIO_DIR, aid.replace("aud_", "") + ".wav")
            assert os.path.isfile(wav), wav
            assert sha256(wav) == a["sha256"], wav
        if c.get("ipa"):
            ipa_count += 1
        if c.get("word_cues"):
            cue_count += 1
    assert linked >= 300, linked
    assert ipa_count >= 500, ipa_count
    assert cue_count >= 200, cue_count
    assert any(c["corpus"] == "tatoeba" for c in chunks)
    assert any(c["corpus"] == "librispeech" for c in chunks)
    stats = m["statistics"]
    assert stats["tatoeba_human"] >= 80, stats
    assert stats["librispeech_human"] >= 150, stats


def test_v2_apk_packages_full_pack():
    apk = os.path.join(ROOT, "app", "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk")
    if not os.path.isfile(apk):
        return
    m = json.load(open(MANIFEST, encoding="utf-8"))
    with zipfile.ZipFile(apk) as z:
        names = set(z.namelist())
        for s in m["sources"]:
            assert "assets/" + s["path"] in names, s["path"]
        assert "assets/content/audio/2.0/audio_manifest.json" in names
        for a in m["audio_assets"][:10]:
            wav = "assets/content/audio/2.0/" + a["asset_id"].replace("aud_", "") + ".wav"
            assert wav in names, wav
