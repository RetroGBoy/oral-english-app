# 数据字典（DB-K / DB-L / DB-U / DB-X）

> 单一事实源：`app/core/spec/data_contract.json`、`app/core/schema/db_l.sqlite.sql`、`app/core/schema/db_u_sync.json`。

## 1. DB-K（随包内容库，只读）

字段：`id, en, zh_tap_only, pos, domain, cefr_ref, title, en_prompt, task_type, en_instruction, prep_seconds, target_turns, pair_a, pair_b, contrast_phoneme, origin, source_id, license, version, review_status, ai_generated_flag, audio_asset_id`。SHA-256 由 `asset_manifest` 覆盖。

## 2. DB-L（端侧加密 SQLite，本地唯一事实源）

| 表 | 字段 | 说明 |
|---|---|---|
| `identity` | `local_user_id`(PK), `account_id_hash`, `pairing_token`, `created_at`, `consent_version` | 首次启动生成随机 `lu_` ID；无设备标识派生 |
| `dsr_state` | `item_id`(PK), `difficulty`, `stability`, `retrievability`, `due_at`, `reps`, `lapses`, `updated_at` | 按 `core/engine/dsr.py` 调度 |
| `session_result` | `session_id`(PK), `task_id`, `started_at`, `completed_at`, `intelligibility(0–4)`, `hint_level(0–5)`, `repaired(0/1)`, `self_rating(1–5)`, `degraded_mode` | 不存音频、不存转写 |
| `engagement_event` | `event_id`(PK), `event_type`, `occurred_at`, `evidence_ref` | 类型：`active_review / voluntary_extra / return_after_frustration / self_open / interest_self_rating` |
| `feedback_evidence` | `evidence_id`(PK), `session_id`, `dimension(energy/interest/persistence/safety)`, `tone_tier(T1/T2/T3)`, `intensity(E0..E4)`, `rule_id`, `created_at` | 每条反馈必绑定证据 |
| `sync_queue` | `snapshot_seq`(PK), `payload_json`, `created_at_bucket`, `acked` | `payload_json` 必须恰好满足 DB-U 白名单 |

## 3. DB-U（云端最小快照，恰好 8 字段，`additionalProperties: false`）

`snapshot_seq`、`account_id_hash`、`level_band`、`level_uncertainty`、`dimension_vector`、`mastery_progress`、`engagement_summary`、`created_at_bucket`（小时桶）。

## 4. 禁出端字段（`on_device_only_fields`，16 项）

`audio_path, audio_bytes, audio_handle, mfcc, log_mel, pitch_track, asr_transcript, user_utterance, voiceprint, speaker_embedding, item_level_sequence, hint_level_trace, repair_attempt_trace, raw_calibration` 及任何逐题明细字段。与 DB-U 白名单交集必须为空。

## 5. DB-X（匿名统计，默认禁用）

只在用户二次单独同意后启用；仅汇总匿名聚合计数，不含逐题序列与时间戳到秒级。

## 6. 最小样本与展示规则

- `level_band_min_sessions = 10`；不足 10 次会话显示 `data_accumulating`。
- 百分位默认仅自我参照，不展示他人排名。
- 年龄门禁：`adult_first_release=true`，`minimum_age=18`，未 18 进入 `MINOR`/`CHILD_SENSITIVE`。
