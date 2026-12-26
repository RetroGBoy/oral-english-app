# 变更日志（Changelog）

## 0.2.0-w2 · 2026-12-26 · 功能性 MVP

### 新增
- PM 治理体系 14 份 + 可视化看板 `pm/DASHBOARD.html`：章程、WBS、57 条具体需求池、迭代计划、状态看板、13 项风险、DoD、追溯矩阵、Issue Log、10 条 ADR、资源计划、发布计划、例会机制。
- 配套文档 26 份（`docs/`）：PRD、信息架构、UI/UX、内容生产、音频、数据字典、同步契约、隐私政策、同意文案、PIA、未成年人保护、测试策略、测试用例库、发布运维、七组 A/B、心理测量、错误码、文案台账、无障碍、崩溃日志、商店素材、客服申诉、内容审核 SOP、开源治理、真机验收清单。
- 模块级 SRS 5 份（`requirements/`）与状态机/架构图 2 份（`design/`）。
- 自产内容 v0.2：60 词块 / 18 情境 / 18 题卡 / 12 最小对立（共 108 条）+ 24 条 Kokoro-82M 构建期合成音频与双标识 sidecar；`asset_manifest.v0.2.json` SHA-256 全校验。
- Android 功能性应用：18 个 Kotlin 源文件，覆盖 5 Tab 导航、年龄门禁（ADULT/MINOR/CHILD_SENSITIVE）、同意与只读态、`ContentRepository`（manifest 校验与 RIFF 解码）、`AudioCapture`/`AudioPlayer`、`SignalFeatures`/`SignalCompareEval`、`FeedbackComposer`、`DsrScheduler`、`AbilityEstimator`、`SessionController` 状态机、今日/内容/测评/成果/设置页。
- `tests/test_w2_delivery.py` 与 `OnDeviceEngineContractTest.kt`；APK 打包 `assets/content` v0.2 与 `androidResources.noCompress += "wav"`。

### 修复
- 修复 W1 APK「框架性文件被当作功能成品」的交付口径落差（`pm/04_STATUS.md` 明示边界）。
- 修复 `LocalDb.onUpgrade` 空实现：改为显式附加索引迁移，不静默清空用户表；新增字段级 AES-GCM 加密与完整 CRUD。
- 修复 `build.gradle.kts` 内容资产复制路径，确保 `assets/content/manifest` 与 `audio/v0.2` 精确落位。
- 修复反馈文案、UI 与台账中的禁用宣称扫描命中；校准 Backlog 57 条需求状态，不虚报完成率。

### 验证
- `pytest -q`：29 passed；JVM：5 tests / 0 failures / 0 errors；Gradle `assembleDebug`：BUILD SUCCESSFUL；APK 11MB。
- 五道 CI 断言、v0.1 8/8 与 v0.2 24/24 音频质检全绿。

### 未关闭（外部门禁 / 后续迭代）
- M-1 真机性能与抓包复检、M0 法务 29 项逐源复核、心理测量试测、GitHub 远端授权。
- W3：sherpa-onnx 离线识别与最小对立听辨；W4：内容 v0.3、IRT 标定与一键回滚；W5：8 字段同步后端；W6：七组 A/B 与情绪安全校准；W7：iOS 接入。

## 0.1.0-w1 · 2026-12-26 · 契约与地基

- 5 份 spec、2 份 schema、8 个 Python 参考引擎、10 个 Python 测试、内容 v0.1（38 条/8 音频）、Android 骨架与框架验证 APK（8.4MB）。
