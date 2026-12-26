# 开放许可模型台账

模型权重**不入库**（见 `.gitignore`）。本文件登记 `model_id / license_id / version / url / sha256 / voice_profile_id`，由 `pipeline/build_assets.py` 在构建期校验后写入 `asset_manifest`。

| model_id | 角色 | 许可 | 状态 |
|---|---|---|---|
| kokoro-82m | 构建期离线 TTS | Apache-2.0 | 待 W1 锁定版本与上游署名核验 |
| piper-voices-cc0 | 后备音色 | CC0-1.0 / Public Domain | 逐音色核验 |
| sherpa-onnx | 端侧 ASR/VAD/对齐 | Apache-2.0 | 待 W3 机型分级压测 |

禁止：GPL/AGPL/NC/SA 组件进入主包；真人录音、名人声音、用户声音克隆一律排除。
