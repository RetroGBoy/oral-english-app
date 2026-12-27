"""OTA version identity, manifest generation and install plumbing contract."""
import hashlib
import importlib.util
import json
import os
import re

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))


def load_release_script():
    path = os.path.join(ROOT, "pipeline/release_update_manifest.py")
    spec = importlib.util.spec_from_file_location("release_update_manifest", path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def test_gradle_fuses_version_with_build_date():
    gradle = open(os.path.join(ROOT, "app/android/app/build.gradle.kts"), encoding="utf-8").read()
    assert 'versionBase.matches(Regex("\\\\d+\\\\.\\\\d+\\\\.\\\\d+"))' in gradle
    assert 'buildDate.matches(Regex("\\\\d{8}"))' in gradle
    assert 'val fusedVersionName = "$versionBase-$buildDate.$versionSeq"' in gradle
    assert 'val fusedVersionCode = buildDate.toInt() * 100 + versionSeq' in gradle
    assert 'buildConfigField("String", "VERSION_DATE"' in gradle
    assert 'buildConfigField("String", "UPDATE_MANIFEST_URL"' in gradle
    assert "versionCode = fusedVersionCode" in gradle
    assert "versionName = fusedVersionName" in gradle
    ops = open(os.path.join(ROOT, "docs/14_RELEASE_OPS.md"), encoding="utf-8").read()
    assert "<base>-yyyyMMdd.<seq>" in ops


def test_ota_install_plumbing():
    manifest = open(os.path.join(ROOT, "app/android/app/src/main/AndroidManifest.xml"), encoding="utf-8").read()
    assert 'android.permission.REQUEST_INSTALL_PACKAGES' in manifest
    assert 'androidx.core.content.FileProvider' in manifest
    assert '${applicationId}.fileprovider' in manifest
    paths = open(os.path.join(ROOT, "app/android/app/src/main/res/xml/file_paths.xml"), encoding="utf-8").read()
    assert '<cache-path name="update" path="update/" />' in paths
    manager = open(os.path.join(ROOT, "app/android/app/src/main/java/com/oralenglish/app/UpdateManager.kt"), encoding="utf-8").read()
    assert "verifyApkSignature" in manager
    assert "ACTION_INSTALL_PACKAGE" in manager
    client = open(os.path.join(ROOT, "app/android/app/src/main/java/com/oralenglish/app/data/UpdateClient.kt"), encoding="utf-8").read()
    assert '"SHA-256"' in client
    assert "canceled" in client
    settings = open(os.path.join(ROOT, "app/android/app/src/main/java/com/oralenglish/app/ui/UpdateSection.kt"), encoding="utf-8").read()
    assert "BuildConfig.VERSION_NAME" in settings and "BuildConfig.VERSION_DATE" in settings


def test_release_manifest_generator(monkeypatch, tmp_path):
    mod = load_release_script()
    apk = tmp_path / "OralEnglish_1.0.0-20261227.1.apk"
    payload = b"signed-release-bytes"
    apk.write_bytes(payload)
    monkeypatch.setattr(mod, "read_badging", lambda p: ("com.oralenglish.app", 2026122701, "1.0.0-20261227.1"))
    out = mod.build_manifest(str(apk), "https://updates.example.com/releases/", "体验优化")
    assert out["version_name"] == "1.0.0-20261227.1"
    assert out["version_code"] == 2026122701
    assert out["release_date"] == "2026-12-27"
    assert out["apk_url"] == "https://updates.example.com/releases/OralEnglish_1.0.0-20261227.1.apk"
    assert out["sha256"] == hashlib.sha256(payload).hexdigest()
    assert out["size_bytes"] == len(payload)
    assert out["notes"] == "体验优化"

    monkeypatch.setattr(mod, "read_badging", lambda p: ("com.oralenglish.app", 4, "1.0.0"))
    try:
        mod.build_manifest(str(apk), "https://updates.example.com/")
        raise AssertionError("legacy undated version must be rejected")
    except ValueError as e:
        assert "fuse the build date" in str(e)

    monkeypatch.setattr(mod, "read_badging", lambda p: ("com.oralenglish.app", 2026122701, "1.0.0-20261227.1"))
    try:
        mod.build_manifest(str(apk), "http://updates.example.com/")
        raise AssertionError("non-loopback plain http must be rejected")
    except ValueError as e:
        assert "loopback" in str(e)
