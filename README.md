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
| H2 | 零未授权内容、零采购、零声音克隆；仅用白名单开放许可语料与真人录音并逐件署名 | `app/core/spec/license_whitelist.json`、`content/OPEN_SOURCES.md`、`compliance/NOTICES.md` |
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
  android/             # Gradle + Kotlin + Compose 完整 Android 工程（端侧 ASR、双通道评分、OTA）
  ios/                 # 后续：SwiftUI + Core ML / ORT（契约与 Android 相同）
content/               # v0.1–v1.0 自产内容 + v2.0 开放语料库（1060 条真实句、300 段真人录音）+ 逐件 SHA-256
pipeline/              # 构建期合成、质检、SHA-256、asset_manifest、OTA update.json 生成
models/                # 仅开放许可白名单模型，权重/AAR 不入库，由 fetch_model.sh 按哈希拉取
compliance/            # SBOM、NOTICES.md、PIA、29 项 M0 待补核
tests/                 # 契约、零上传、禁用词、OTA 与内容资产断言
```

## 5. 当前状态（2.1.0-20261229.5）与本地运行

版本编号融合更新日期与当日迭代：`versionName = <base>-yyyyMMdd.<seq>`、`versionCode = yyyyMMdd * 100 + seq`。当前版本 `2.1.0-20261229.5`（`versionCode=2026122905`）；默认应用内更新源为仓库根目录 `update.json`（HTTPS，设置页可改）。

**已实现**：5 Tab（今日 / 内容 / 测评 / 成果 / 设置）、年龄门与同意、**内容 v2.1 开放语料学习包**（在 v2.0 的 1060 条真实跟读句、300 段 CC BY 4.0 真人录音、CMUdict 逐词音标之上，新增 64 张听写卡、12 篇分龄双语小故事、12 门四阶段课程）、0–100 准确度与逐词发音纠错、点词排句听写与错词复听、DSR 间隔调度与课程阶段进度（DB-L v4）、导入自己的英文内容并自动转语音比对、离线 ASR（sherpa-onnx + Moonshine）、最小对立听辨、投入度四维与趋势、等级模拟、可选同步（8 字段白名单、默认关闭）、应用内 OTA 更新（HTTPS 清单、SHA-256 与签名证书校验、FileProvider 安装）、统一视觉锤设计系统。全部学习链路端侧离线，零上传；300 条真人录音署名随 `assets/content/NOTICE.txt` 打包。

**验证边界**：JVM 70 项（debug/release 各全量）+ Python 40 项单测、v2.0/v2.1 全量溯源与 348 段音频 SHA-256 APK 合约、契约与禁用词扫描、debug/签名 release 构建、`lintVitalRelease` 及验签全部通过；真机性能压测、心理测量试测、法务逐源复核与真机端到端 OTA 安装仍需真实环境完成，沙箱不能替代。详见 `pm/04_STATUS.md` 与 `CHANGELOG.md`。

配套体系：`pm/`（14 份治理 + 看板）、`docs/`（26 份产品/技术/合规/测试）、`requirements/`（5 份 SRS）、`design/`（2 份状态机与架构图）。

```bash
# 1. 首次构建前拉取哈希锁定的端侧 ASR 模型与 AAR（不入库）
sh models/asr/fetch_model.sh

# 2. 契约、内容、合规与 Python 测试
python3 app/core/scripts/validate_contract.py
python3 app/core/scripts/sbom_notice.py
python3 app/core/scripts/scan_forbidden.py
python3 pipeline/build_assets.py --dry-run
python3 pipeline/quality_check.py
python3 -m pytest -q

# 3. Android Debug / 签名 Release 与 JVM 单测（需 Android SDK 35 + JDK 17+）
cd app/android && gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease

# 4. 发布 OTA 清单（APK 上传到 HTTPS 目录后生成 update.json）
python3 pipeline/release_update_manifest.py \
  --apk <签名APK路径> --base-url https://<更新域名>/releases/ --notes "更新说明" --out update.json
```

> 版本复现构建可用 `-PversionBase=1.0.0 -PbuildDate=20261227 -PversionSeq=1`；ota 地址可用 `-PupdateManifestUrl` 或环境变量 `ORAL_ENGLISH_UPDATE_URL` 预置。

## 6. 仓库与发布

源码由 Git 托管；签名密钥、APK、ASR 权重与 AAR 按 `.gitignore` 排除。安装包通过 GitHub Releases 发布，详见 `docs/14_RELEASE_OPS.md`。
