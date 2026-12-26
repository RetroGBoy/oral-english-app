# 变更日志（Changelog）

## 1.0.0-rc1 · 2026-12-26 · 候选版本（自动化全绿，未经真机验证）

### 新增
- 内容库 v1.0：216 条自产内容 + 168 条 Kokoro-82M 构建期合成音频，逐件溯源、SHA-256 校验，全部打入 APK。
- 端侧评测升级：MFCC、语速、停顿、频谱质心等多维声学与韵律特征比对，输出分项差距与阶梯提示；始终在本机完成，音频不落盘、不上传。
- 最小对立听辨训练页；交错练习调度；等级测评与样本不足保护。
- 内容版本管理：内置 v0.1 / v0.2 / v1.0 三个不可变版本，可切换与回滚；支持导入自产内容包并逐条校验溯源字段与禁用宣称。
- 最小同步后端 `sync/server.py`（8 字段严格白名单、配对令牌、小时桶、冲突不静默覆盖、撤回后级联删除）与端侧配对 / 上传 / 撤回入口；默认关闭。
- 投入度四维信号聚合与证据绑定反馈；Material 3 主题与组件库。
- 新增 JVM 测试：`FinalEnginesTest`（特征、调度、同步契约）、`ApkAudioPathContractTest`（直接检查 APK 成品中的音频路径）。

### 修复
- 更正交付口径：0.2.0-w2 之后一度报告“编译完成”，实际是命令以 `| tail` 结尾、退出码取自 `tail`，掩盖了编译失败；当时的 APK 仍是 W2 产物。本轮改为直接读取构建工具的退出码。
- `SoftCard` 内容参数类型写错，导致所有页面编译失败。
- 打包脚本把音频目录拼成 `content/content/audio/...`，任务不报错但 APK 内没有任何音频。
- 应用按仓库路径查找音频，与 APK 内实际路径不一致，会导致内容加载失败；同时加入单个音频缺失时的降级。
- 等级带映射测试、小时桶测试中的错误期望（其中一个时间戳为手算，偏差一年）。
- 导入校验器不再硬编码一份禁用宣称词表，改为读取随包分发的唯一规则文件；读取失败则拒绝导入。

### 未完成（如实列出）
- 离线语音识别（T-301）与真机性能基线（T-304）。
- T3 周预算计数器、七组 A/B 埋点、心理测量试测。
- 抓包与渗透复核、法务逐源复核、商店上架材料。
- iOS 工程。
- 所有界面行为尚未在真机或模拟器上运行验证（当前环境不具备）。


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
