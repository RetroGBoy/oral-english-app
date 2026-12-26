# 音频与合成规范

## 1. 示范音频（构建期生成，随包分发）

| 项 | 规格 |
|---|---|
| 合成模型 | Kokoro-82M（Apache-2.0）或 piper-voices（CC0/PD），锁定版本与权重哈希 |
| 输出 | 16kHz、单声道、16-bit PCM WAV；响度归一化到 -18 LUFS 近似区间，峰值 ≤-1dBFS |
| 命名 | `content/audio/<asset_id>.wav` 与同名 `.json` sidecar |
| 双标识 | 每条 sidecar 必含 `ai_generated_flag=true`、`explicit_label="AI 合成示范音"`、`model_id`、`license_id`、`voice_profile_id` |
| 完整性 | `audio_manifest.json` 与 `asset_manifest.vX.json` 记录 SHA-256，安装/加载时校验 |

## 2. 端侧录音（运行时，零持久化）

| 项 | 规格 |
|---|---|
| 采集 | `AudioRecord`，`MediaRecorder.AudioSource.MIC`，16000Hz，`CHANNEL_IN_MONO`，`ENCODING_PCM_16BIT` |
| 时长上限 | 单次 ≤10 秒（W2）；W3 按题型 10–60 秒可配 |
| 存储 | 仅内存 `ShortArray`，封装为不可序列化 `AudioHandle`；**禁止**写文件、缓存目录、数据库或网络 |
| 释放 | 每个终态（SUMMARY/DEGRADED/ABORTED）与异常路径必须调用 `release()` |
| 权限 | `RECORD_AUDIO` 运行时申请；拒绝后仅允许内容浏览与降级自评 |

## 3. 端侧评测输入特征（W2，非 ASR）

1. 时长（秒）与有效语音段占比（基于短时能量阈值）。
2. 能量包络（20ms 帧 RMS 序列）与参考音频包络对齐后的距离。
3. 过零率均值与方差（清浊与节奏线索）。
4. 频谱质心（用轻量 DFT 在关键帧上估计，避免重型依赖）。

输出：`intelligibility ∈ [0,4]` 可理解度分档 + `hint_level ∈ [0,5]` 提示层级 + `evidence_id`；**不输出也不展示 ASR 裸分/百分比**。低置信度进入 `DEGRADED`。

## 4. W3 升级路径

引入 sherpa-onnx（Apache-2.0）+ ONNX Runtime Mobile（MIT）/ ExecuTorch（BSD），离线识别与音素级提示；模型权重不入库，仅记录 URL/SHA-256/许可；中端真机 P95 与内存峰值作为放行门禁。

## 5. 禁止项

- 禁止录制用户音频用于模型训练或上传。
- 禁止真人录音替换合成音而不走版权复核。
- 禁止声音克隆或"模仿某位老师/名人"的音色描述。
