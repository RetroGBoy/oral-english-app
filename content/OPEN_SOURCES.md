# 开源语料来源与许可台账（v2.0 起）

v2.0 内容包不再依赖自编例句作为主体，全部跟读句来自带明确开放许可、可再分发的真实语料；每条内容在 APK 内均携带 `origin / source_id / license / attribution / review_status / ai_generated_flag`，并逐文件 SHA-256 校验。仅纳入允许商用与再分发的许可，排除 NC / ND / SA 与「仅限站内心使用」的音频。

| 资源 | 用途 | 许可 | 上游 | 署名 / 本地文件 SHA-256 |
|---|---|---|---|---|
| Tatoeba 句库（`eng_sentences.tsv.bz2`、`eng_sentences_CC0.tsv.bz2`） | 真实英语例句、CC0 句源筛选 | CC0-1.0 / CC-BY-2.0-FR | https://downloads.tatoeba.org/exports/per_language/eng/ | Tatoeba contributors（tatoeba.org）；`97eeb4cd…` / `5f618742…` |
| Tatoeba 英中对应句（`eng-cmn_links.tsv.bz2`、`cmn_sentences.tsv.bz2`） | 真实中文对照，仅点击后显示 | CC-BY-2.0-FR | https://downloads.tatoeba.org/exports/per_language/ | Tatoeba contributors；`cccde803…` / `dc296c98…` |
| Tatoeba 音频许可账本（`eng_sentences_with_audio.tsv.bz2`） | 仅筛选 CC BY 4.0 / CC0 真人录音 | CC BY 4.0 / CC0 1.0 | https://downloads.tatoeba.org/exports/per_language/eng/ | 每段音频在 `audio_manifest.json` 记录朗读者与署名 URL；`c1fbdcfe…` |
| Tatoeba 标签（`eng_tags.tsv.bz2`） | 排除新闻/版权标签，辅助题材筛选 | CC-BY-2.0-FR | 同上 | Tatoeba contributors；`45b53c2b…` |
| LibriSpeech dev-clean（OpenSLR 12） | 自然朗读真人与录音示范音 | CC BY 4.0 | https://www.openslr.org/12 | LibriSpeech / LibriVox readers；`76f87d09…`（官方 MD5 `42e2234ba48799c1f50f24a7926300a1`） |
| CMU Pronouncing Dictionary | 逐词音标与发音要点提示 | BSD-3-Clause | https://github.com/cmusphinx/cmudict | Carnegie Mellon University；`81917843…` |
| wordfreq（仅构建期词频分级算法） | 客观 A1–B2 分级，不分发语料文本 | Apache-2.0 | https://github.com/rspeer/wordfreq | 仅用于计算单词 Zipf 频率 |
| Kokoro-82M（仅沿用 v1.0 最小对立对词音） | 已有 24 组最小对立词音 | Apache-2.0 | 见 `models/README.md` | 显式与隐式 AI 合成标识保留在音频元数据中 |

## 合规约束

- **音频许可白名单**：仅 `CC BY 4.0`、`CC0 1.0`、`Public domain`；Tatoeba 中占多数的 `CC BY-NC-ND 3.0` 与空许可一律排除。
- **文本许可白名单**：`CC0-1.0`、`CC-BY-2.0-FR`、`CC-BY-4.0`、`MIT`、`Apache-2.0`、`BSD-3-Clause`。
- **无版权新闻内容**：含 `by VOAnews` / `voanews.com` 等标签的句子在入库前剔除。
- **溯源到单句**：每条跟读句含上游句 ID；每段真人录音含音频 ID、朗读者与署名链接。
- **内容分级**：依据 wordfreq Zipf 词频、句长与实词占比计算 A1–B2，而非人工随意标级。
- **端侧示范音兜底**：无打包录音的句库条目在用户点击时由本机系统英语语音即时合成，仅驻留内存、随用随删，并同样进入声学比对链路。

完整版权声明随应用打包在 `assets/content/NOTICE.txt`（由 `pipeline/generate_notice.py` 生成，含全部 300 条真人录音逐条署名与上游链接）；逐条结构化署名同时保存在 `content/audio/v2.0/audio_manifest.json` 与句库 JSON 中。
