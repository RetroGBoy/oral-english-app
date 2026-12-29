#!/usr/bin/env python3
"""Generate compliance/sbom.json and compliance/NOTICES.md from license whitelist."""
import json
import os
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
WL = os.path.join(ROOT, "app", "core", "spec", "license_whitelist.json")
OUT = os.path.join(ROOT, "compliance")


def main():
    wl = json.load(open(WL, encoding="utf-8"))
    os.makedirs(OUT, exist_ok=True)
    sbom = {
        "bomFormat": "custom-whitelist-sbom",
        "version": wl["version"],
        "policy": wl["policy"],
        "components": wl["components"],
        "excluded_from_main_bundle": wl["excluded_from_main_bundle"],
        "build_time_only": wl["build_time_only"],
    }
    with open(os.path.join(OUT, "sbom.json"), "w", encoding="utf-8") as f:
        json.dump(sbom, f, ensure_ascii=False, indent=2)
        f.write("\n")
    lines = [
        "# NOTICES — 开源组件许可与署名台账",
        "",
        "> 由 `app/core/scripts/sbom_notice.py` 自动生成，勿手工编辑；仅收录白名单开放许可内容，逐件署名，零未授权素材、零采购、零声音克隆。",
        "",
        "| 组件 | 用途 | 许可 | 义务与备注 |",
        "|---|---|---|---|",
    ]
    for c in wl["components"]:
        lines.append(f"| {c['id']} | {c['role']} | {c['license']} | {c['notes'] or '保留原许可文本'} |")
    lines += [
        "",
        "## 明确排除进主包的许可",
        "",
        ", ".join(wl["excluded_from_main_bundle"]),
        "",
        "## 仅构建期 / 独立进程",
        "",
        ", ".join(wl["build_time_only"]),
        "",
        "## 合成音频双标识",
        "",
        "所有构建期合成音频须携带显式标识（内容页提示为 AI 合成示范音）与隐式标识（资产元数据 `ai_generated_flag=true`、`model_id`、`license_id`），并通过非特定自然人声纹审计。",
        "",
    ]
    with open(os.path.join(OUT, "NOTICES.md"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines))
    print(f"OK: sbom.json ({len(wl['components'])} components), NOTICES.md")
    return 0


if __name__ == "__main__":
    sys.exit(main())
