# 需求—实现—测试—验收追溯矩阵

> 每行四要素齐备才算闭环；`—` 表示尚未实现，**不得**标为通过。

| REQ | 需求摘要 | 实现文件（W1） | 实现文件（W2 目标） | 验收用例 | 当前 |
|---|---|---|---|---|---|
| REQ-01 | 英文直连情境，中文点选才可见 | `ui/SessionScreen.kt` | `ui/LearnScreen.kt`, `data/ContentRepository.kt` | TC-CT-01/02 | 部分 |
| REQ-02 | 内容 100% 自产逐件溯源 | `content/**`, `pipeline/build_assets.py` | `content/**` v0.2 | `validate_contract.py`, TC-CT-05 | DONE(v0.1) |
| REQ-03 | 开放许可模型构建期合成 + 双标识 | `pipeline/synthesize_kokoro.py` | `ui/LearnScreen.kt` 播放与标签 | `pipeline/quality_check.py`, TC-CT-03/10 | 部分 |
| REQ-04 | 端侧听→说→本机比对→反馈闭环 | `engine/OnDeviceEval.kt`(占位) | `audio/AudioCapture.kt`, `engine/SignalFeatures.kt`, `ui/SessionViewModel.kt` | TC-EV-01/02/03/05 | — → W2 |
| REQ-05 | 可理解度优先，禁 ASR 裸分展示 | `spec/feedback_rules.json` | `engine/FeedbackComposer.kt` | `scan_forbidden.py`, TC-EV-04 | 部分 |
| REQ-06 | 积极反馈引导投入度，E0–E4/T1–T3 | `core/engine/feedback.py` | `engine/FeedbackComposer.kt` | `test_engine_feedback.py`, TC-EV-11/14 | 部分 |
| REQ-07 | 附带效果层可关，T3 周 ≤2 | `spec/feedback_rules.json` | `ui/SettingsScreen.kt`, `engine/FeedbackComposer.kt` | `test_engine_feedback.py`, TC-EV-12/13 | 部分 |
| REQ-08 | DB-L 本地唯一事实源、加密存储 | `data/LocalDb.kt`, `schema/db_l.sqlite.sql` | `data/LocalDb.kt` 扩展读写 | `test_zero_upload.py`, TC-LR-02 | 部分 |
| REQ-09 | `local_user_id` 与 `account_id` 解耦 | `data/LocalDb.kt` | `ui/SettingsScreen.kt` | `SyncWhitelistContractTest.kt`, TC-AC-05/06 | DONE(核心) |
| REQ-10 | DB-U 仅同步最小快照 | `data/SyncWhitelist.kt`, `schema/db_u_sync.json` | `ui/SyncPreview.kt` | `SyncWhitelistContractTest.kt`, TC-SY-01/04 | DONE(核心) |
| REQ-11 | 时间戳粗化、撤回删除级联 | `core/engine/sync.py` | `ui/SettingsScreen.kt` | `test_engine_sync_ability.py`, TC-AC-10/SY-02 | 部分 |
| REQ-12 | 音频/声纹/转写/逐题行为零上传 | `engine/OnDeviceEval.kt`, `tests/test_zero_upload.py` | `audio/AudioCapture.kt` | CI 断言 1/2/3, TC-EV-02 | DONE(契约)/W2(采集) |
| REQ-13 | SBOM/NOTICES 100% 溯源 | `core/scripts/sbom_notice.py`, `compliance/*` | 同左 | CI 断言 4 | DONE |
| REQ-14 | 18+ 首发、未成年人隔离 | `core/engine/age_gate.py`, `spec/state_machine.json` | `ui/SettingsScreen.kt`, `ui/AgeGate.kt` | `test_contract.py`, TC-AC-01/02/03 | 部分 |
| REQ-15 | 会话/同步/版本原子状态机与回滚 | `spec/state_machine.json`, `core/engine/manifest.py` | `ui/SessionViewModel.kt`, `data/ContentRepository.kt` | `test_engine_sync_ability.py`, TC-EV-08/09, CT-08 | 部分 |
| REQ-16 | 排名/官方等效分/裂变默认关闭 | `spec/feedback_rules.json` | `ui/ProgressScreen.kt` | `scan_forbidden.py`, TC-LR-09/10 | 部分 |
