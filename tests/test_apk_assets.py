"""Verify built APK packages platform-neutral contracts at the path Kotlin reads."""
import os
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
APK = os.path.join(ROOT, "app", "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk")
REQUIRED = ["db_l.sqlite.sql", "db_u_sync.json", "data_contract.json", "feedback_rules.json", "state_machine.json"]


def test_apk_contract_assets_path():
    if not os.path.isfile(APK):
        return  # APK not built in this environment
    with zipfile.ZipFile(APK) as z:
        names = set(z.namelist())
        for name in REQUIRED:
            assert f"assets/core/{name}" in names, f"missing assets/core/{name}"
        assert not any(n.startswith("assets/core/core/") for n in names), "duplicated core/ path in APK"
