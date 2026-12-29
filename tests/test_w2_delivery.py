"""W2 delivery assertions: content v0.2 integrity, dual-label audio, PM/docs closure, APK payload."""
import hashlib
import json
import os
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def test_content_v02_manifest_and_provenance():
    manifest = json.load(open(os.path.join(ROOT, "content/manifest/asset_manifest.v0.2.json"), encoding="utf-8"))
    assert manifest["version"] == "0.2.0"
    assert manifest["total_authored_items"] >= 108
    required = {"origin", "source_id", "license", "review_status", "ai_generated_flag"}
    for src in manifest["sources"]:
        p = os.path.join(ROOT, src["path"])
        assert sha256(p) == src["sha256"], src["path"]
        items = json.load(open(p, encoding="utf-8"))["items"]
        assert len(items) == src["item_count"]
        for item in items:
            assert not (required - set(item)), item.get("id")
            assert item["origin"] == "self_authored"
            assert item["ai_generated_flag"] is True


def test_v02_audio_dual_label_and_hash():
    audio_dir = os.path.join(ROOT, "content/audio/v0.2")
    am = json.load(open(os.path.join(audio_dir, "audio_manifest.json"), encoding="utf-8"))
    assert am["count"] >= 24
    for a in am["assets"]:
        wav = os.path.join(audio_dir, a["asset_id"].replace("aud_", "") + ".wav")
        sidecar = os.path.join(audio_dir, a["asset_id"].replace("aud_", "") + ".json")
        assert os.path.isfile(wav) and os.path.isfile(sidecar)
        assert sha256(wav) == a["sha256"], a["asset_id"]
        m = json.load(open(sidecar, encoding="utf-8"))
        assert m["ai_generated_flag"] is True
        assert m["explicit_label"] == "AI 合成示范音"
        assert m["model_id"] == "kokoro-82m" and m["license_id"] == "Apache-2.0"


def test_pm_and_docs_closure():
    required = [
        "pm/00_CHARTER.md", "pm/01_WBS.md", "pm/02_BACKLOG.md", "pm/03_SPRINT_PLAN.md",
        "pm/04_STATUS.md", "pm/05_RISK_REGISTER.md", "pm/06_DEFINITION_OF_DONE.md",
        "pm/07_ACCEPTANCE_MATRIX.md", "pm/08_ISSUE_LOG.md", "pm/09_DECISION_LOG.md",
        "pm/10_RESOURCE_PLAN.md", "pm/11_RELEASE_PLAN.md", "pm/12_MEETING_CADENCE.md",
        "docs/01_PRD.md", "docs/05_AUDIO_SPEC.md", "docs/06_DATA_DICTIONARY.md",
        "docs/08_PRIVACY_POLICY.md", "docs/10_PIA.md", "docs/11_MINOR_PROTECTION.md",
        "docs/13_TEST_CASES.md", "docs/18_USER_ONBOARDING_COPY.md",
        "docs/25_DEVICE_QA_CHECKLIST.md",
        "requirements/SRS-01_IDENTITY_PRIVACY.md", "requirements/SRS-02_CONTENT_LEARN.md",
        "requirements/SRS-03_SESSION_EVAL.md", "requirements/SRS-04_DSR_ASSESSMENT_PROGRESS.md",
        "requirements/SRS-05_SYNC_PREVIEW.md",
        "design/01_STATE_FLOWS.md", "design/02_ARCHITECTURE.md",
    ]
    for rel in required:
        p = os.path.join(ROOT, rel)
        assert os.path.isfile(p) and os.path.getsize(p) > 200, rel


def test_feedback_copy_forbidden_terms():
    rules = json.load(open(os.path.join(ROOT, "app/core/spec/feedback_rules.json"), encoding="utf-8"))
    raw_copy = open(os.path.join(ROOT, "docs/18_USER_ONBOARDING_COPY.md"), encoding="utf-8").read()
    copy_text = raw_copy.split("## 1. 新手引导文案")[1].split("## 4. 禁止文案清单")[0]
    composer = open(
        os.path.join(ROOT, "app/android/app/src/main/java/com/oralenglish/app/engine/FeedbackComposer.kt"),
        encoding="utf-8",
    ).read()
    for term in rules["forbidden_terms"]:
        assert term.strip() not in copy_text, term
        assert term.strip() not in composer, term
    assert "evidenceId" in composer and "nextStep" in composer


def test_apk_contains_w2_functional_assets():
    apk = os.path.join(ROOT, "app/android/app/build/outputs/apk/debug/app-debug.apk")
    assert os.path.isfile(apk)
    with zipfile.ZipFile(apk) as z:
        names = set(z.namelist())
        for must in [
            "assets/core/db_l.sqlite.sql",
            "assets/core/data_contract.json",
            "assets/content/manifest/asset_manifest.v0.2.json",
            "assets/content/lexicon/chunk_seed_v0.2.json",
            # Every immutable content version bundles its own audio dir and audio manifest.
            "assets/content/audio/0.1/audio_manifest.json",
            "assets/content/audio/0.1/ck_001.wav",
            "assets/content/audio/0.2/audio_manifest.json",
            "assets/content/audio/0.2/ck_001.wav",
            "assets/content/audio/0.2/ck_024.wav",
            "assets/content/manifest/asset_manifest.v1.0.json",
            "assets/content/lexicon/chunk_seed_v1.0.json",
            "assets/content/audio/1.0/audio_manifest.json",
            "assets/content/audio/1.0/ck1_001.wav",
            "assets/content/manifest/asset_manifest.v2.0.json",
            "assets/content/lexicon/chunk_seed_v2.0.json",
            "assets/content/audio/2.0/audio_manifest.json",
        ]:
            assert must in names, must
        # Guard against the duplicate-nesting regression: version dirs must not contain each other.
        assert not any(n.startswith("assets/content/audio/0.1/v") for n in names)
        assert not any(n.startswith("assets/content/audio/core/") for n in names)
