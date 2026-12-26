import os
import re

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
NETWORK_CLIENTS = re.compile(r"(?i)(OkHttpClient|HttpURLConnection|Retrofit|URLConnection|requests\.(post|put)|urllib\.request\.urlopen)")


def test_no_network_client_in_on_device_engine():
    for rel in [
        "app/android/app/src/main/java/com/oralenglish/app/engine/OnDeviceEval.kt",
        "app/android/app/src/main/java/com/oralenglish/app/data/LocalDb.kt",
    ]:
        text = open(os.path.join(ROOT, rel), encoding="utf-8").read()
        assert not NETWORK_CLIENTS.search(text), rel
        assert not re.search(r"(?i)(INTERNET|upload|socket|http)", text), rel


def test_audio_handle_not_serializable():
    text = open(os.path.join(ROOT, "app/android/app/src/main/java/com/oralenglish/app/engine/OnDeviceEval.kt"), encoding="utf-8").read()
    code = re.sub(r"/\*[\s\S]*?\*/", "", text)
    code = re.sub(r"//.*", "", code)
    assert "Parcelable" not in code and "Serializable" not in code
    assert ": AudioHandle" in code or "AudioHandle internal constructor" in code
    assert "fun release()" in code


def test_forbidden_scan_passes():
    import subprocess
    import sys
    r = subprocess.run([sys.executable, os.path.join(ROOT, "app/core/scripts/scan_forbidden.py")], capture_output=True, text=True)
    assert r.returncode == 0, r.stderr + r.stdout


def test_sbom_and_notices_generated():
    import subprocess
    import sys
    r = subprocess.run([sys.executable, os.path.join(ROOT, "app/core/scripts/sbom_notice.py")], capture_output=True, text=True)
    assert r.returncode == 0, r.stderr + r.stdout
    assert os.path.isfile(os.path.join(ROOT, "compliance/sbom.json"))
    assert os.path.isfile(os.path.join(ROOT, "compliance/NOTICES.md"))
