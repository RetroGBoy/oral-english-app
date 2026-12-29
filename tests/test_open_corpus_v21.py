"""Verify the v2.1 derived learning pack: dictation, bilingual stories and four-stage courses."""
import hashlib
import json
import os
import re
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
MANIFEST = os.path.join(ROOT, "content", "manifest", "asset_manifest.v2.1.json")
ALLOWED_ORIGINS = {"self_authored", "open_corpus", "public_domain"}
ALLOWED_LICENSES = {"MIT", "Apache-2.0", "BSD-3-Clause", "CC0-1.0", "CC-BY-2.0-FR", "CC-BY-4.0"}


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(65536), b""):
            h.update(block)
    return h.hexdigest()


def load(rel):
    with open(os.path.join(ROOT, rel), encoding="utf-8") as f:
        return json.load(f)


def test_v21_manifest_hashes_every_source():
    m = load("content/manifest/asset_manifest.v2.1.json")
    assert m["version"] == "2.1.0"
    assert m["derived_from"] == "2.0.0"
    assert len(m["sources"]) == 7
    for s in m["sources"]:
        p = os.path.join(ROOT, s["path"])
        assert os.path.isfile(p), s["path"]
        assert sha256(p) == s["sha256"], s["path"]
        data = load(s["path"])
        assert len(data["items"]) == s["item_count"]
        for item in data["items"]:
            for key in ("origin", "source_id", "license", "review_status", "ai_generated_flag", "attribution"):
                assert key in item, (s["path"], item.get("id"), key)
            assert item["origin"] in ALLOWED_ORIGINS
            assert item["license"] in ALLOWED_LICENSES
            assert isinstance(item["ai_generated_flag"], bool)
            assert "NC" not in item["license"] and "ND" not in item["license"]


def test_dictation_cards_cover_target_words():
    cards = load("content/dictation/dictation_seed_v2.1.json")["items"]
    assert len(cards) >= 60
    for c in cards:
        words = re.findall(r"[A-Za-z']+", c["en"])
        assert 3 <= len(words) <= 7, c["en"]
        assert all(w in c["word_bank"] for w in words), c["en"]
        assert len(c["word_bank"]) == len(words) + 2
        assert 1 <= len(c["focus_words"]) <= 3
        assert c["zh_tap_only"] and "著" not in c["zh_tap_only"]
        if c["audio_asset_id"]:
            assert c["audio_asset_id"] in {a["asset_id"] for a in load("content/audio/v2.0/audio_manifest.json")["assets"]}
    assert sum(1 for c in cards if c["audio_asset_id"]) >= 35


def test_stories_are_age_graded_and_traceable():
    chunks = {c["id"]: c for c in load("content/lexicon/chunk_seed_v2.1.json")["items"]}
    stories = load("content/stories/story_seed_v2.1.json")["items"]
    assert len(stories) >= 10
    for s in stories:
        assert s["age_band"] in {"3-5 岁", "6-8 岁", "9-12 岁"}
        assert s["cefr_ref"] in {"A1", "A2", "B1"}
        assert 3 <= len(s["sentences"]) <= 5
        assert s["source_id"] and s["attribution"]
        for line in s["sentences"]:
            c = chunks[line["chunk_ref"]]
            assert line["en"] == c["en"]
            assert line["zh_tap_only"] and "著" not in line["zh_tap_only"]
            assert line["audio_asset_id"] == c["audio_asset_id"]
            assert line["source_id"] == c["source_id"]


def test_courses_have_four_valid_stages():
    chunks = {c["id"] for c in load("content/lexicon/chunk_seed_v2.1.json")["items"]}
    dicts = {d["id"] for d in load("content/dictation/dictation_seed_v2.1.json")["items"]}
    stories = {s["id"] for s in load("content/stories/story_seed_v2.1.json")["items"]}
    courses = load("content/courses/course_seed_v2.1.json")["items"]
    assert len(courses) >= 10
    for c in courses:
        assert c["story_id"] in stories
        assert [s["key"] for s in c["stages"]] == ["lead_in", "model", "practice", "check"]
        for stage in c["stages"]:
            assert stage["instruction"] and stage["title"]
            assert all(x in chunks for x in stage.get("chunk_ids", []))
            assert all(x in dicts for x in stage.get("dictation_ids", []))
        assert c["stages"][0]["words"]
        assert c["stages"][1]["chunk_ids"] and c["stages"][3]["chunk_ids"]


def test_v21_apk_packages_all_layers():
    apk = os.path.join(ROOT, "app", "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk")
    if not os.path.isfile(apk):
        return
    m = load("content/manifest/asset_manifest.v2.1.json")
    with zipfile.ZipFile(apk) as z:
        names = set(z.namelist())
        for s in m["sources"]:
            assert "assets/" + s["path"] in names, s["path"]
        assert "assets/content/audio/2.1/audio_manifest.json" in names
        assert "assets/content/NOTICE.txt" in names
        for a in m["audio_assets"][:10]:
            wav = "assets/content/audio/2.1/" + a["asset_id"].replace("aud_", "") + ".wav"
            assert wav in names, wav
