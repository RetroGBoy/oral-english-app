# NOTICES — 开源组件许可与署名台账

> 由 `app/core/scripts/sbom_notice.py` 自动生成，勿手工编辑；仅收录白名单开放许可内容，逐件署名，零未授权素材、零采购、零声音克隆。

| 组件 | 用途 | 许可 | 义务与备注 |
|---|---|---|---|
| kokoro-82m | offline TTS build-time synthesis | Apache-2.0 | upstream training-data attributions (CC BY 3.0/4.0) must be verified in M0; non-specific-voiceprint audit required |
| piper-voices-cc0 | fallback TTS voices | CC0-1.0 / Public Domain | verify each voice card individually |
| sherpa-onnx | on-device ASR/VAD/alignment | Apache-2.0 | verify per-model upstream license |
| onnxruntime | inference runtime | MIT | 保留原许可文本 |
| executorch | optional mobile inference | BSD-3-Clause | 保留原许可文本 |
| cmudict | phoneme lexicon | Simplified BSD | attribution required; commercial unrestricted |
| ipa-chart | IPA symbol chart only | CC BY-SA 4.0 | isolated to symbol chart; SA must not contaminate product |
| lucide | UI icons | ISC | keep LICENSE |
| tabler-icons | UI icons | MIT | keep LICENSE |
| simple-icons | brand icons | CC0-1.0 | trademark check separately |
| tatoeba-corpus | open English-Chinese sentence pairs (v2.0) | CC0-1.0 / CC-BY-2.0-FR | attribute Tatoeba contributors; per-sentence IDs stored in chunk_seed_v2.0.json |
| tatoeba-human-audio | open CC BY 4.0 native speaker recordings (v2.0) | CC-BY-4.0 / CC0-1.0 | per-clip speaker + attribution URL stored in audio_manifest.json; NC/ND/Tatoeba-only audio excluded |
| librispeech-dev-clean | open read-speech recordings (v2.0) | CC-BY-4.0 | attribute LibriSpeech / LibriVox readers; OpenSLR 12 |
| wordfreq | build-time Zipf frequency grading (v2.0) | Apache-2.0 | algorithm only; no corpus text redistributed |

## 明确排除进主包的许可

GPL-3.0, AGPL-3.0, CC BY-NC, CC BY-ND, CC BY-SA (except isolated IPA chart), CC BY-NC-ND, Tatoeba-only audio

## 仅构建期 / 独立进程

piper1-gpl, espeak-ng (GPL-3.0)

## 合成音频双标识

所有构建期合成音频须携带显式标识（内容页提示为 AI 合成示范音）与隐式标识（资产元数据 `ai_generated_flag=true`、`model_id`、`license_id`），并通过非特定自然人声纹审计。
