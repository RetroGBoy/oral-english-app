# 开源许可治理与 SBOM/NOTICES SOP

## 1. 许可白名单（`app/core/spec/license_whitelist.json`）

| 组件类型 | 允许的许可 | 代表组件 |
|---|---|---|
| 合成模型/语音 | Apache-2.0、CC0、Public Domain | Kokoro-82M、piper-voices |
| 端侧推理 | Apache-2.0、MIT、BSD | sherpa-onnx、ONNX Runtime Mobile、ExecuTorch、llama.cpp |
| 词典与图标 | BSD、ISC、MIT、CC0 | CMUdict、Lucide、Tabler、Simple Icons |
| 应用框架与依赖 | Apache-2.0、MIT、BSD | AndroidX、Kotlin、Compose |

GPL/AGPL/SSPL 组件禁止进入主 APK 分发链路；如构建期使用（仅生成资产、不随包分发），需隔离记录于 SBOM 并由法务复核。

## 2. 构建期自动化

`app/core/scripts/sbom_notice.py` 读取依赖与模型台账生成 `compliance/sbom.json` 与 `compliance/NOTICES.md`；CI 断言 4 校验二者一致。每件内容资产附 `license` 与 `source_id`，音频 sidecar 附 `model_id/license_id/explicit_label`。

## 3. 上游署名与哈希锁定

- 模型权重不入库，仅记录下载 URL、SHA-256、许可证版本与署名文本。
- 上游版本或许可变更时：锁定旧哈希 → 法务评估 → 在白名单内切换替代 → 更新 NOTICES 并升内容版本。
- 29 项 M0 逐源复核见 `compliance/pending_checklist.md`（当前 OPEN，需法务签字）。

## 4. 禁止

- 使用来源不明或"仅供研究"权重合成对外分发音频。
- 在未标注 AI 合成的情况下呈现示范音。
- 声音克隆或真人录音冒充实测素材。
