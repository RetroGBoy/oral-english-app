# REQ 追溯矩阵（与方案 23.2 节对齐，精简可执行版）

每条 REQ 必须同时具备：章节依据、端侧/构建期模块、验收用例、L1 合规门禁；缺一不计入 DoD。

| ID | 类别 | 需求 | 依据章节 | 模块 | 验收用例 | L1 门禁 |
|---|---|---|---|---|---|---|
| REQ-01 | C | 英文直连物体/情境，中文释义点选才可见 | 3、19.1 | `app/android/.../ui/` | UI 默认不渲染中文；点选后才加载 | 无 |
| REQ-02 | C | 内容主体采用白名单开源语料，逐件溯源与署名 | 1、2、25 | `content/`、`pipeline/` | `asset_manifest` 100% 有 `origin/source_id/license/attribution`，且许可在白名单内 | 逐件许可与署名抽检 |
| REQ-03 | C | 示范音优先使用开放许可真人录音；无录音时由端侧语音即时合成 | 2.4、25.2–25.3 | `pipeline/build_open_corpus.py`、`ImportedVoiceSynthesizer` | 真人录音带 `license_id/attribution`；合成音带 `ai_generated_flag=true` 与模型标识 | 许可白名单 + 合成标识 |
| REQ-04 | A | 端侧「听→说→本机比对→反馈」闭环 | 7.2、23.3 | `OnDeviceEval.kt` | 离线飞行模式完成会话 | 无云 ASR |
| REQ-05 | A | 可理解度优先，禁 ASR 裸分对外展示 | 7.3、8.1 | `FeedbackRules` | 禁用词扫描通过 | 宣称口径 |
| REQ-06 | A | 积极反馈引导投入度，E0–E4 / T1–T3 分层 | 17.0、17.5 | `feedback_rules.json` | 每条夸赞绑定本机证据 ID | 禁人格表扬 |
| REQ-07 | A | 附带效果层可关闭，T3 每周 ≤2 次 | 17.5–17.8 | `feedback_rules.json` | 预算计数器单测通过 | 情绪安全 |
| REQ-08 | E | DB-L 为本地唯一事实源，加密存储 | 6、23.3–23.5 | `LocalDb.kt` | KeyStore 密钥 + 加密库断言 | 个保法 |
| REQ-09 | E | `local_user_id` 与 `account_id` 双 ID 解耦 | 6.2 | `LocalDb.kt` | 未登录可用完整训练 | 无强绑身份 |
| REQ-10 | E | DB-U 仅同步最小成绩/进度快照 | 5.2、23.5 | `SyncWhitelist.kt` | 白名单单测 + 抓包断言 | 个保法最小必要 |
| REQ-11 | E | 时间戳粗化、撤回删除级联 | 23.5 | `SyncWhitelist.kt` | 快照仅含小时桶、撤回级联 | 删除权 |
| REQ-12 | X | 零音频/声纹/转写/逐题行为出端 | 5.2、23.6 | `tests/test_zero_upload.py` | CI 断言 1/2/3 全绿 | GB/T 41807-2022 |
| REQ-13 | X | SBOM 与 NOTICES 自动生成且 100% 溯源 | 25.2、25.4 | `sbom_notice.py` | CI 断言 4 通过 | 开源许可义务 |
| REQ-14 | X | 18+ 首发，未成年人隔离与单独同意 | 10、20.5 | `state_machine.json` | 年龄门禁状态机单测 | 未成年人条例 |
| REQ-15 | E | 会话/同步/内容版本原子状态机与回滚 | 23.3–23.4 | `state_machine.json` | 哈希校验 + 双目录切换 | 数据完整性 |
| REQ-16 | X | 公开排名、官方等效分、裂变奖励默认关闭 | 16.1、18.3、24.4 | `feedback_rules.json` | 禁用词扫描通过 | 广告法/个保法 |
