# 工作分解结构（WBS）与里程碑

> 规则：每个 W（迭代）必须同时交付「可运行产物 + 对应文档 + 对应测试」，缺一不算完成。
> 状态标记：`DONE` 已验收 / `WIP` 进行中 / `TODO` 未开始 / `BLOCKED` 外部门禁阻塞。

## W1 · 契约与地基（DONE，commit `9503852`）

| 任务 ID | 内容 | 交付物 | 状态 |
|---|---|---|---|
| T-101 | REQ 追溯矩阵与端云数据契约 | `app/core/spec/REQ.md`, `data_contract.json`, `feedback_rules.json`, `state_machine.json`, `license_whitelist.json` | DONE |
| T-102 | DB-L DDL 与 DB-U 8 字段白名单 schema | `app/core/schema/db_l.sqlite.sql`, `db_u_sync.json` | DONE |
| T-103 | 平台无关参考引擎（DSR/反馈/白名单/能力/版本/年龄门禁/端侧评测） | `app/core/engine/*.py`（8 模块） | DONE |
| T-104 | 五道 CI 断言与合规台账生成 | `app/core/scripts/*.py`, `.github/workflows/ci.yml`, `compliance/*` | DONE |
| T-105 | Android 骨架与 Debug APK 编译链路 | `app/android/**`, `app-debug.apk` | DONE（框架验证版） |
| T-106 | 自产内容种子 v0.1（38 条）+ 8 条 Kokoro 合成音频 | `content/**`, `pipeline/*.py` | DONE |

**W1 结论**：契约、引擎、内容流水线与构建链路已验证；**APK 仅含静态文本页面，功能结构未完成**（见 `pm/04_STATUS.md`）。

## W2 · Android 功能性 MVP（DONE，自动化全绿 / 真机门禁 OPEN）

| 任务 ID | 内容 | 交付物 | 验收标准 | 状态 |
|---|---|---|---|---|
| T-201 | PM 治理体系与配套文档集 | `pm/**`, `docs/**`, `design/**`, `requirements/**` | 每项需求有 ID/依据/验收标准/负责人 | DONE |
| T-202 | 内容库扩容 v0.2 与资产打包 | `content/**`, `content/manifest/asset_manifest.v0.2.json` | 每条含溯源字段；manifest SHA-256 全过；双标识齐备 | DONE |
| T-203 | Android 应用骨架与底部导航 | `MainActivity.kt`, `AppShell.kt` | 5 个主页面可切换且返回栈正确 | DONE |
| T-204 | 内容浏览与点选释义（REQ-01） | `LearnScreen.kt`, `ContentRepository.kt` | 默认不渲染中文；点选后显示；示范音可播放 | DONE |
| T-205 | 真实录音与内存音频句柄（REQ-04/12） | `AudioCapture.kt` | AudioRecord 16kHz 单声道；不写文件、不联网；释放可验证 | DONE |
| T-206 | 端侧信号特征比对评测（REQ-04/05） | `OnDeviceEval.kt`, `SignalFeatures.kt` | 离线产出可理解度分档与提示层级；禁 ASR 裸分对外 | DONE |
| T-207 | 证据绑定反馈与 T3 预算（REQ-06/07） | `FeedbackComposer.kt`, `feedback_rules.json` | 每条反馈记录 evidence_id；T3 周预算 ≤2；附带效果层可关 | DONE |
| T-208 | 会话状态机与修复重试 | `SessionViewModel.kt`, `state_machine.json` | IDLE→…→SUMMARY/DEGRADED/ABORTED 全路径可达 | DONE |
| T-209 | DSR 复习队列与本地持久化（REQ-08/15） | `LocalDb.kt`, `DsrScheduler.kt` | 完成后更新 stability/due_at；重启后状态保留 | DONE |
| T-210 | 等级测评流程与题库 | `AssessmentScreen.kt`, `AbilityEstimator.kt` | θ 更新方向正确；样本不足显示 `data_accumulating` | DONE |
| T-211 | 成果页与投入度四维展示 | `ProgressScreen.kt` | 展示精力/兴趣/坚持/情绪安全，不带他人排名 | DONE |
| T-212 | 设置页：年龄门禁/同意/删除/自检 | `SettingsScreen.kt`, `AgeGate.kt` | 18+ 确认；同意版本；一键删除 DB-L；零上传自检通过 | DONE |
| T-213 | 同步队列白名单预览（REQ-10/11） | `SyncPreview.kt`, `SyncWhitelist.kt` | 仅 8 字段，非白名单字段一律拒绝 | DONE |
| T-214 | W2 测试与 APK 全量验收 | `tests/**`, `app/android/app/src/test/**` | pytest + JVM + Gradle 全绿；APK 资产核验通过 | DONE |

## W3 · 端侧识别与评测增强（部分完成：T-302 / T-303 已实现；T-301、T-304 未完成）

| 任务 ID | 内容 | 验收标准 |
|---|---|---|
| T-301 | sherpa-onnx + ONNX Runtime Mobile 接入与模型打包 | 离线 ASR/音素评分；内存峰值与 P95 达真机门禁 |
| T-302 | 最小对立对（minimal pairs）专项纠音 | 端侧对比反馈，不回传音频 |
| T-303 | 降级模式完善（低电量/识别失败） | 仅自评 + 原音对比，永不云端回退 |
| T-304 | 真机性能基线脚本 | 中端机内存/P95/电量/包容量四指标记录 |

## W4 · 内容与能力模型深化（部分完成：代码侧已实现；人工抽检与标定数据未完成）

| 任务 ID | 内容 | 验收标准 |
|---|---|---|
| T-401 | 内容库 v0.3（CEFR A1–B2 全梯度 + 场景覆盖） | 逐件溯源；人工抽检 100% 通过 |
| T-402 | IRT 题库标定与等级带置信区间 | 最小样本规则强制生效 |
| T-403 | 交错练习与合意困难调度策略 | A/B 指标：延迟保持率 |
| T-404 | 内容版本原子切换与一键回滚 | 双目录 + 指针切换；回滚可测 |

## W5 · 账号与最小同步后端（部分完成：T-501 至 T-503 已实现并有边界测试；T-504 未完成）

| 任务 ID | 内容 | 验收标准 |
|---|---|---|
| T-501 | DB-U 服务端 schema 与 8 字段接口 | 服务端强制字段白名单，拒绝其余字段 |
| T-502 | 签名配对令牌、`account_id_hash`、小时桶时间戳 | 无明文设备标识 |
| T-503 | 冲突解决与撤回删除级联 | 不静默覆盖 DB-L；撤回后云快照全删 |
| T-504 | 抓包与渗透复核 | 无任何音频/转写/逐题字段出端 |

## W6 · 情绪价值主机制与安全校准（部分完成：T-601 已实现；T-602 仅部分；T-603、T-604 未完成）

| 任务 ID | 内容 | 验收标准 |
|---|---|---|
| T-601 | 投入度四维信号与 E0–E4/T1–T3 规则引擎 | 计划/执行/校验分离；禁人格表扬 |
| T-602 | 附带效果层开关与 T3 周预算计数器 | 关掉后不影响核心训练 |
| T-603 | 七组 A/B 实验埋点（仅本机聚合） | 禁用满意度/转发结案 |
| T-604 | 心理测量信度、DIF 与情绪安全试测 | 外部门禁：由持证心理测量人员签字 |

## W7 · iOS 接入（未开始）

| 任务 ID | 内容 | 验收标准 |
|---|---|---|
| T-701 | SwiftUI 工程按同一 `app/core` 契约实现 | 5 道 CI 断言双端共用 |
| T-702 | Keychain + Core ML / ORT 端侧评测 | 与 Android 同源白名单 |
| T-703 | 双端一致性回归套件 | 同一输入产出同等级带 |

## W8 · 真机门禁与发布（BLOCKED：外部资源）

| 任务 ID | 内容 | 验收标准 |
|---|---|---|
| T-801 | 中端真机压测（内存/P95/电量/容量） | 达方案 M-1 阈值 |
| T-802 | 29 项 M0 法务逐源复核与上游署名 | 法务签字 |
| T-803 | 隐私政策、PIA、未成年人模式上架材料 | 应用商店过审 |
| T-804 | 灰度发布与崩溃监控（脱敏） | 崩溃率与零上传复检达标 |

## 里程碑基线

| 里程碑 | 计划内容 | 当前判定 |
|---|---|---|
| M0 | 契约与合规清单冻结 | DONE |
| M1 | W1 框架验证 APK | DONE（非功能成品） |
| M2 | W2 功能性 MVP APK（真实录音+播放+闭环） | DONE（自动化）；真机验证 OPEN |
| M3 | W3 端侧识别与最小对立纠音 | 部分：声学比对与听辨已实现；离线识别未接入 |
| M4 | W5 最小同步后端联调 | 部分：服务端与端侧已实现；抓包复核 OPEN |
| M5 | W8 真机 + 法务 + 上架 | BLOCKED（外部门禁） |
