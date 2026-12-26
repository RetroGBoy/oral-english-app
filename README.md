# OralEnglish — 英语口语练习 APP 开发仓

> 唯一设计依据：`/workspace/英语口语练习APP完整方案.html`（v12.0，28 节、91 张表、76 条一手链接）。
> 本仓实现其硬约束，不另立口径。

## 1. 一句话定位

不是背词 App，而是把已学词汇转化为「可理解、可迁移、敢开口」的口语训练系统。
情绪价值是**通过积极正面反馈引导学习投入度**的动机主机制；夸赞、成绩页、分享与传播均为**附带效果层**。

## 2. 四条不可破的硬约束

| # | 硬约束 | 工程落点 |
|---|---|---|
| H1 | 音频、声纹、ASR 转写、逐题行为**零上传**；端侧完成全部评测与校准 | `app/core/spec/data_contract.json`、`tests/test_zero_upload.py`、CI 断言 1/2/3 |
| H2 | 零外部内容版权、零采购、零真人录音、零声音克隆（ZELD） | `app/core/spec/license_whitelist.json`、`pipeline/`、`compliance/NOTICES.md` |
| H3 | 数据边界与同意可由用户独立核验；未成年人不承接原声分享 | `app/core/schema/db_u_sync.json`、`app/core/spec/feedback_rules.json` |
| H4 | 能力效果仅由延迟保持与真实迁移结案；禁用满意度/转发/点赞结案 | `app/core/spec/REQ.md`、`compliance/pending_checklist.md` |

## 3. iOS / Android 文件结构是否共用？

**规格与资产共用，原生工程不共用。**

| 层 | 目录 | 是否共用 | 理由 |
|---|---|---|---|
| 契约与规格 | `app/core/spec/`、`app/core/schema/` | ✅ 完全共用 | REQ、字段白名单、状态机、反馈规则、DB-L/DB-U schema 是平台无关单一事实源 |
| 内容与资产 | `content/`、`pipeline/`、`models/`、`compliance/` | ✅ 完全共用 | 构建期产物为平台无关 JSON/WAV/OPUS/manifest，双端按 `asset_manifest` 消费 |
| 原生工程 | `app/android/`、`app/ios/` | ❌ 不共用 | SwiftUI/Core ML/Keychain 与 Compose/ORT Mobile/Keystore 的构建、生命周期与加密实现不同 |

**起步顺序**：先开发 Android（`app/android/`），`app/core` 从第一行起按双端契约编写；Android 跑通「听→说→本机比对→反馈」零上传闭环后，iOS 按同一 `data_contract.json` 与 `state_machine.json` 接入。禁止把 Android 专有代码复制进 `app/core`。

## 4. 目录结构

```
app/
  core/                # 平台无关单一事实源（双端共用）
    spec/              # REQ、端云白名单、状态机、反馈规则、许可白名单
    schema/            # DB-L SQLite DDL、DB-U 最小快照 JSON Schema
    engine/            # 可运行参考引擎：DSR、反馈规则、DB-U 白名单、能力模型、版本原子切换、年龄门禁、端侧评测
    scripts/           # 契约校验、SBOM/NOTICE 生成、禁用词与脱敏扫描
  android/             # 先开发：Gradle + Kotlin + Compose 骨架
  ios/                 # 后续：SwiftUI + Core ML / ORT（契约与 Android 相同）
content/               # 100% 自产表达层源文件 + 原创性抽检记录
pipeline/              # 构建期合成、编码、双标识、SHA-256、asset_manifest
models/                # 仅开放许可白名单模型，权重不入库，记录 URL/哈希/许可
compliance/            # SBOM、NOTICES.md、PIA、29 项 M0 待补核
tests/                 # 契约、零上传、禁用词与合成质检断言
```

## 5. 当前状态（0.2.0-w2）与本地运行

**W1（0.1.0-w1）是框架性验证 APK**：仅静态 `SessionScreen`，无录音、播放、导航、题库、成绩页与门禁。
**W2（0.2.0-w2）是功能性 MVP APK（11MB）**：5 Tab 导航、年龄门禁/同意、内容点选释义与 AI 示范音播放、真实 AudioRecord 录音、端侧信号特征比对与证据绑定反馈、修复重试/降级自评、DSR 复习队列、等级模拟、成果四维、设置/自检/8 字段预览/导出/一键删除；内置 108 条自产内容与 24 条双标识合成音频。
**外部门禁仍 OPEN**：中端真机压测、法务 29 项 M0 复核、心理测量、云同步（W5）。详见 `pm/04_STATUS.md` 与 `pm/DASHBOARD.html`。

配套体系：`pm/`（14 份治理 + 看板）、`docs/`（26 份产品/技术/合规/测试）、`requirements/`（5 份 SRS）、`design/`（2 份状态机与架构图）。

```bash
# 全新 clone 首次构建前：用开放许可模型构建期合成示范音（WAV 不入库）
python3 pipeline/synthesize_kokoro.py --lexicon content/lexicon/chunk_seed_v0.1.json --limit 8 --out content/audio
python3 pipeline/synthesize_kokoro.py --lexicon content/lexicon/chunk_seed_v0.2.json --limit 24 --out content/audio/v0.2
python3 pipeline/build_assets.py --version 0.1 --dry-run
python3 pipeline/build_assets.py --version 0.2 --dry-run

python3 app/core/scripts/validate_contract.py
python3 app/core/scripts/sbom_notice.py
python3 app/core/scripts/scan_forbidden.py
python3 pipeline/build_assets.py --dry-run
python3 pipeline/quality_check.py
python3 -m pytest -q

# Android Debug 编译与 JVM 单元测试（需 Android SDK 35 + JDK 17+）
cd app/android && gradle assembleDebug testDebugUnitTest
```

> 沙箱已完成契约、核心引擎、端到端离线闭环、内容流水线与合规断言的全量验证，并完成 Android Debug APK 编译与 JVM 单测。
> **真机性能压测（内存峰值 / P95 延迟 / 电量 / 离线包容量）、心理测量试测与法务逐源复核，仍须按方案 M-1 / M0 门禁在真实设备与法务流程完成，沙箱不能替代。**

## 6. GitHub 推送（待授权）

当前会话未接通 GitHub 连接器，故先以本地 Git 仓托管。授权后执行：

```bash
git remote add origin <your-repo-url>
git push -u origin main
```
