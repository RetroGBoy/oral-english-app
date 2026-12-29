#!/usr/bin/env python3
"""Generate content/NOTICE.txt from the v2.0 open-corpus manifests for APK bundling.

CC BY 4.0 requires attribution in the distributed product. Every human recording
shipped in the APK must appear here with its speaker/attribution, source id and license.
"""
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONTENT = os.path.join(ROOT, "content")


def main() -> None:
    audio_path = os.path.join(CONTENT, "audio", "v2.0", "audio_manifest.json")
    with open(audio_path, encoding="utf-8") as f:
        assets = json.load(f)["assets"]
    human = [a for a in assets if not a.get("ai_generated_flag")]
    lines = [
        "NOTICES — Oral English 开源内容许可与署名",
        "",
        "本应用 v2.0 内容包使用以下开放许可资源；每条来源与录音署名均可逐件追溯。",
        "",
        "一、语料与组件",
        "- Tatoeba 句库与英中对照：CC0-1.0 / CC-BY-2.0-FR，Tatoeba contributors (https://tatoeba.org)",
        "- LibriSpeech dev-clean (OpenSLR 12)：CC BY 4.0，LibriSpeech / LibriVox readers (https://www.openslr.org/12)",
        "- CMU Pronouncing Dictionary：BSD-3-Clause，Carnegie Mellon University",
        "- Kokoro-82M (仅 v1.0 沿用最小对立对词音)：Apache-2.0",
        "- sherpa-onnx：Apache-2.0；onnxruntime：MIT；wordfreq（仅构建期）：Apache-2.0",
        "",
        f"二、真人开源录音逐条署名（共 {len(human)} 条，CC BY 4.0 / CC0 1.0）",
        "字段：音频 ID｜文本｜署名｜上游来源｜许可｜署名链接",
        "",
    ]
    for a in human:
        url = "https://tatoeba.org/en/sentences/show/" + a["source_id"].split(":")[-1] \
            if a["source_id"].startswith("tatoeba-audio:") else "https://www.openslr.org/12"
        lines.append("｜".join([
            a["asset_id"],
            a["text"],
            a.get("attribution", "").replace("｜", "/"),
            a["source_id"],
            a["license_id"],
            url,
        ]))
    lines.append("")
    out = os.path.join(CONTENT, "NOTICE.txt")
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))
    print(f"wrote {out}: {len(human)} human recording attributions")


if __name__ == "__main__":
    main()
