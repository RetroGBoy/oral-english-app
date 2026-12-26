# 资源与配套需求（Resource Plan）

> 只列具体需求，不写泛化建议。每一项标明「用途 / 最低配置 / 当前有无 / 缺口处置」。

## 1. 人力角色（最低配置）

| 角色 | 具体职责 | 最低投入 | 当前 |
|---|---|---|---|
| PM | 维护 WBS/Backlog/Status/Risk/Issue/ADR；每迭代验收六条旅程 | 0.5 人 | 本会话担任 |
| Android 客户端 | Compose、AudioRecord、MediaPlayer、SQLite、状态机、单测 | 1 人 | 本会话执行 |
| 算法/端侧推理 | 信号特征、sherpa-onnx/ORT 集成、延迟与内存优化 | 0.5 人 | W2 由客户端兼任；W3 需专职 |
| 内容与教研 | 自产表达层、CEFR 分级、情境与题卡、人工抽检 | 0.5 人 | 本会话生成种子；v0.3 需人工 |
| 合规/法务 | 29 项 M0 逐源复核、PIA、未成年人、NOTICES | 外部顾问 | **缺失（外部门禁）** |
| 心理测量 | 信度、效度、DIF、情绪安全试测 | 持证外部 | **缺失（外部门禁）** |
| QA/真机测试 | 中端安卓真机压测、飞行模式、抓包 | 0.5 人 | **缺失（外部门禁）** |
| 后端/运维（W5） | DB-U 8 字段 API、签名配对、删除级联、崩溃监控 | 1 人 | W5 启动 |

## 2. 软硬件与环境

| 项 | 具体要求 | 当前 |
|---|---|---|
| Android SDK | compileSdk 35 / minSdk 26 / targetSdk 35 | ✅ 已具备 |
| JDK / Gradle | JDK 17+、Gradle 8.x、Kotlin 2.0 | ✅ 已具备 |
| Python | 3.11 + pytest/numpy/scipy(可选) | ✅ 已具备 |
| 音频合成环境 | Kokoro-82M Apache-2.0 或 piper CC0，离线构建期运行 | ✅ 8 条已合成，扩容需批量 |
| 中端安卓真机 | Android 10+，4GB RAM，飞行模式可测，USB 调试 | ❌ 需采购/借用 |
| 抓包工具 | Charles/mitmproxy + 证书，验证零上传 | ❌ 真机阶段配置 |
| macOS + Xcode（W7） | iOS 17+ 真机与 TestFlight | ❌ iOS 阶段配置 |
| 代码托管 | GitHub 私仓 + CI | ❌ OAuth 待授权；本地 Git 已运行 |

## 3. 合规与上架配套

| 项 | 具体需求 | 当前 |
|---|---|---|
| 隐私政策正文 | 完整可上架文本，含字段清单、删除权、未成年人条款 | 待 `docs/08_PRIVACY_POLICY.md` |
| 同意与授权文案 | 首次启动、同步开关、DB-X 单独同意、撤回 | 待 `docs/09_CONSENT_COPY.md` |
| PIA 报告 | 个人信息保护影响评估与留存期限 | 待 `docs/10_PIA.md` |
| SBOM/NOTICES | 构建期自动生成，逐源哈希与许可 | ✅ 已生成，待法务复核 |
| 应用商店素材 | 图标、截图、双标识说明、隐私标签 | 待 `docs/21_APP_STORE_KIT.md` |
| 备案与域名（W5） | 同步 API 域名 ICP 备案、TLS 证书 | W5 前完成 |

## 4. 质量配套

| 项 | 具体要求 | 当前 |
|---|---|---|
| 自动化断言 | 五道 CI 断言 + pytest + JVM 单测 + APK 资产校验 | ✅ W1 全绿，W2 待扩充 |
| 测试用例库 | `docs/13_TEST_CASES.md` 逐条可执行步骤与预期 | 待补 |
| 真机验收清单 | 内存/P95/电量/容量/飞行模式逐项打勾 | 待 `docs/25_DEVICE_QA_CHECKLIST.md` |
| 崩溃与日志规范 | 只收集脱敏异常类型栈，不含音频与逐题序列 | 待 `docs/20_CRASH_LOG_POLICY.md` |
