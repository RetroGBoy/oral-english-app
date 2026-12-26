# 内容生产规范（ZELD 自产表达层）

## 1. 硬约束

- 100% 自产（或明确落在 `license_whitelist.json` 的开放许可素材），零教材摘录、零题库搬运、零真人录音、零声音克隆。
- 逐件必填元数据：`id`、`origin=self_authored`、`source_id`、`license`、`version`、`review_status`、`ai_generated_flag`。缺任一字段禁止进入 `asset_manifest`。

## 2. 内容类型与最小字段

| 类型 | 文件 | 必填字段 |
|---|---|---|
| 词块 `chunk` | `content/lexicon/*.json` | `id,en,pos,zh_tap_only,domain,cefr_ref` + 元数据 7 项 |
| 情境 `scene` | `content/scenes/*.json` | `id,title,en_prompt,domain,cefr_ref` + 元数据 |
| 题卡 `prompt` | `content/prompts/*.json` | `id,task_type,en_instruction,prep_seconds,target_turns` + 元数据 |
| 最小对立 `minimal_pair` | `content/minimal_pairs/*.json` | `id,pair_a,pair_b,contrast_phoneme,domain` + 元数据 |

## 3. 中文释义规则（REQ-01）

- `zh_tap_only` 仅作点选后辅助，**禁止**在默认视图渲染。
- 释义以「场景义」优先，不做逐词直译；每条释义长度 ≤20 字。
- 默认呈现路径：英文词块 → 情境图/情境描述 → 示范音 → 开口任务。

## 4. 分级与梯度（CEFR 参考）

| 级别 | 词块特征 | 情境复杂度 | 目标任务 |
|---|---|---|---|
| A1 | 高频动作与指路/点单短语 | 单轮、信息明确 | 复述 + 短句回答 |
| A2 | 带条件/时间/地点的表达 | 双轮、含一个问题 | 问答 + 简单解释 |
| B1 | 观点与理由表达 | 3 轮、含转折 | 独白 45–60 秒 |
| B2 | 抽象议题与委婉表达 | 多轮、隐含意图 | 即兴与跟进问答 |

## 5. 入库流程

1. 编写自产内容 → 2. `pipeline/build_assets.py` 校验 7 项元数据与禁用词 → 3. 计算 SHA-256 写入 `asset_manifest.vX.json` → 4. `pipeline/quality_check.py` 质检 → 5. 教研人工抽检（`docs/23_CONTENT_REVIEW_SOP.md`）→ 6. 双目录 + 原子指针切换发布；任一哈希失败一键回滚。

## 6. 扩容计划

| 版本 | 词块 | 情境 | 题卡 | 最小对立 | 音频 |
|---|---|---|---|---|---|
| v0.1（W1 已交付） | 20 | 6 | 6 | 6 | 8 |
| v0.2（W2 目标） | 60 | 18 | 18 | 12 | 24 |
| v0.3（W4 目标） | 150 | 40 | 40 | 30 | 60+ |
