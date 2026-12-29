# 变更日志（Changelog）

## 2.1.0-20261229.5 · 2026-12-29 · 发布候选与课程进度同步修复

- 修复从跟读或听写返回课程页时阶段进度不自动刷新的问题：覆盖层关闭与生命周期恢复均触发学习证据同步，`course_progress` 完成后立即重组界面（`CourseScreen`、`AppShell`）。
- 修复合并执行 `assembleDebug` + `assembleRelease` 时 debug 包误丢 x86_64 原生库的问题：改为按构建类型配置 ABI（debug 三架构含模拟器，release 仅真机两架构，`-PemuRelease` 可覆盖）。
- 应用内 OTA 默认更新源指向仓库 `update.json`（HTTPS 清单、SHA-256 与签名证书校验）；发布包版本融合当日日期 `2.1.0-20261229.5`（`versionCode=2026122905`）。
- 全量自动化复核：JVM 70 项、Python 40 项、契约与禁用词扫描、`lintVitalRelease`、debug/签名 release 构建及 `apksigner` 验签全部通过。

## 2.1.0-20261228.4 · 2026-12-28 · 听写卡片、分龄双语故事与四阶段课程路径

在 v2.0 真实开放语料底座上补齐「听 → 排 → 核 → 说」的学习层次，全部端侧离线，不引入云端大模型或在线语音依赖。详见 `docs/26_PRODUCT_REDESIGN.md` 第 9 节。

### 1. 端侧听写卡片与词卡复习（借鉴 OpenLingo 题型，保留本机更强的 DSR 调度）
- 新增 `DictationEvaluator`：复用逐词对齐，给出 0–100 准确度、逐词 ✓/≈/× 判定、错词列表、拼错与漏词区分，并映射到 0–4 DSR 质量分。
- 新增 `DictationScreen`：听示范音 → 点词块排句 → 核对 → 点错词单独复听 → 跟读这句；结果写入 `dsr_state`，到期听写卡自动回到「今日」复习，不污染口语能力证据样本。
- v2.1 内容包新增 **64 张听写卡**（39 张配 CC BY 4.0 真人录音，其余端侧语音兜底），词块含目标词与 2 个干扰词，儿童友好过滤，中文释义统一简体。

### 2. 分龄双语小故事（借鉴 StoryCraft 的分龄双语结构，零在线绘图与零虚构剧情）
- v2.1 新增 **12 篇主题双语故事**（3–5 / 6–8 / 9–12 岁），由真实 Tatoeba 英中对照句按主题与难度组篇；每句保留上游句 ID、许可与中文人工对应翻译，标题为主题标签而非编造剧情。
- 新增 `StoryScreen`：逐句听音、点选显示中文、音标要点、逐句进入跟读评分，默认隐藏中文直到点选。

### 3. 四阶段本地课程路径（借鉴 OpenMAIC 的导入→讲解→练习→小测节奏）
- v2.1 新增 **12 门四阶段课程**：导入（主题词听读）→ 示范（听音跟读）→ 练习（听写核对）→ 小测（独立跟读），每条都引用已校验的语料/听写/故事 ID。
- DB-L 升至 v4，追加 `course_progress` 表；标准范式的完成进度由真实学习证据（跟读评分、听写核对）触发，听音类阶段提供显式完成确认。
- 新增 `CourseScreen`，「今日」与「内容」页均提供入口；旧版本 v2.0 / v1.0 / v0.2 / v0.1 保持可回滚。

### 开源资源核查与边界
- 逐仓库核实 GitHub 实况：OpenMAIC 49,481★ MIT、DeepTutor 69,524★ Apache-2.0 属实；VisualLearning.Skill 337★、Math-To-Manim 3,477★、StoryCraft 415★、OpenLingo 407★，星数被文案显著夸大。
- 前两者及后四者均为服务端 Web/Python 平台、依赖云端 LLM/API，仅吸收可离线落地的交互结构与题型设计；云端陪练、语音克隆、在线 TTS/STT 与 3D 动画均不进主包，保持零上传与儿童隐私契约。

## 2.0.0-20261228.3 · 2026-12-28 · 开放语料内容库与逐词音标纠错

用真实开放许可语料替换自编例句作为学习主体，详见 `docs/26_PRODUCT_REDESIGN.md` 第 8 节与 `content/OPEN_SOURCES.md`。

### 内容资源库
- v2.0 内容包共 **1,060 条真实语料跟读句**：80 条 Tatoeba CC BY 4.0 真人录音 + 220 条 LibriSpeech dev-clean（CC BY 4.0）真人录音 + 760 条 Tatoeba 英中对照句（本机语音即时合成示范音）。
- 348 段随包音频（300 段真人录音 + 沿用 48 段最小对立词音），28 MB；中文释义经开源繁简工具规范为简体，仅点选后显示。
- 按 wordfreq Zipf 词频与句长客观分级 A1–B2，按词表归类 11 个题材域；31 个情境、28 张题卡、35 组最小对立对。
- 每条句含上游句 ID、许可、署名；每段真人录音含音频 ID、许可与朗读者署名链接。严格排除 NC / ND / SA / 仅限站内音频，命中 VOA 等版权标签的句子直接剔除。
- 新增可复现管线 `pipeline/fetch_open_corpus.sh`（逐文件 SHA-256 校验）、`pipeline/build_open_corpus.py` 与 `pipeline/generate_notice.py`；`license_whitelist.json`、`compliance/NOTICES.md` 同步更新，300 条真人录音逐条署名随 `assets/content/NOTICE.txt` 打包进 APK。

### 功能优化
- `ContentRepository` / `ContentVersionManager` 改为来源与许可白名单校验（`open_corpus` / `public_domain` / `self_authored`），不再把真实语料误拒为「非自产」。
- 引入 CMUdict（BSD-3-Clause）逐词 IPA 与难点音素提示：内容页可查看「音标与要点」；跟读评分时只针对读错的词给出咬舌音、长短元音、卷舌音等具体改法（`HybridEval.refineCorrections`）。
- 无打包录音的句子在点击示范音或开始跟读时由本机英语语音即时合成，并作为内存参考进入声学比对链路；最小对立词卡同样支持本机语音兜底。
- 版本默认升至 `2.0.0-20261227.3`（`versionCode=2026122703`），v1.0 / v0.2 / v0.1 保留可回滚。
- 签名密钥已持久化到沙箱受控目录供后续版本复用；由于上一版临时密钥未保留，从 `2.0.0-20261227.2` 通过 OTA 升级到本版时会因签名证书校验被拒，需全新安装一次，之后版本的 OTA 身份保持一致。

## 2.0.0-20261227.2 · 2026-12-27 · 发音纠错闭环与内容导入（产品架构重构）

按产品经理视角重设功能框架与目标，详见 `docs/26_PRODUCT_REDESIGN.md`；同步更新 `docs/01_PRD.md`、`docs/02_IA_NAVIGATION.md`、`requirements/SRS-03_SESSION_EVAL.md`。

### 重设的闭环
- 选句 / 导入 → 听示范音 → 录音 → 逐词比对与准确度评分 → 错词复听与针对性纠正 → 再试一次（显示与上轮差值）→ 入库复习。
- 判定口径改为 0–100 准确度 + 明确结论（读准了 / 基本准确 / 需要再练 / 先听再跟），替代原先只给 0–4 模糊分档、无对错定位的反馈。

### 新增与改造
- `PronunciationScorer` 输出逐词状态（✓ 准确 / ≈ 需打磨 / × 未读出或读错）与疑似替代词；`PronunciationAssessment` 合成准确度、完整度、节奏流畅度与示范接近度，并生成指向具体词的纠正建议。识别原文仍只在内存比对后丢弃。
- `SessionScreen` 重做反馈区：大号准确度、判定、维度条、可点击逐词标签（点击朗读该词）、纠正清单、重练进步对比；`FeedbackComposer`、`TodayScreen`、`ProgressScreen` 同步改为准确度口径，新增准确度趋势卡。
- 新增导入闭环：`ImportedSentenceParser`（粘贴/.txt 自动分句、去重、限长）、`ImportedVoiceSynthesizer`（设备英语语音合成 16 kHz PCM16 示范音，临时 WAV 即读即删）、`ImportedContentStore`、`ImportScreen`；导入句与内置句共用同一评分链路，无英语音色时仍可做逐词识别评分。
- 数据库 v3：追加 `session_result.accuracy` 列与 `imported_item` 表，v1→v2→v3 仅追加迁移，一键删除同步清理导入内容。
- 版本默认升至 `2.0.0-20261227.2`（`versionCode=2026122702`），高于上一版以支持 OTA 升级识别。

### 验证
- JVM 单测 56 项（新增 8 项逐词判定、准确度映射、导入分句与重采样测试）、Python 32 项全过；debug 与签名 release 构建成功，`lintVitalRelease` 通过，`apksigner` 验签有效。
- 模拟器装机走查受限于纯软件模拟与损坏的 AVD 快照，见 `pm/04_STATUS.md` 的验证边界。

## 1.0.0-20261227.1 · 2026-12-27 · 日期化版本与 OTA 更新

### 新增
- 版本编号融合构建日期与当日迭代序号：`versionName = 1.0.0-20261227.1`，`versionCode = 2026122701`（`yyyyMMdd * 100 + seq`，严格单调递增）；`BuildConfig.VERSION_DATE` 提供 `yyyy-MM-dd` 展示日期。支持 `-PversionBase` / `-PbuildDate` / `-PversionSeq` 固定参数复现构建。
- 应用内 OTA 更新：设置页新增「软件更新」，可配置更新地址、手动检查、自动检查（24 小时节流，未配置地址时零网络请求）、查看版本号与发布日期及更新说明、下载进度、取消与安装。
- 发布侧 `pipeline/release_update_manifest.py` 从已签名 APK 生成 `update.json`（版本、日期、下载地址、SHA-256、大小、说明、最低兼容版本）。
- 安全校验：更新源与 APK 地址要求 HTTPS（仅本地回环允许 HTTP）；仅接受严格更高的 `versionCode`；下载后逐项校验大小、SHA-256、包名与签名证书链，全部通过才通过 FileProvider 调起系统安装；失败不留半成品。

### 验证
- JVM 单测 48 项（含真实本机 HTTP 环回下载、SHA-256 成功/失败、版本融合与升级规则）、Python 32 项全过；debug 与签名 release 构建成功，`apksigner` 验签有效，`aapt2` 确认日期化版本编号。
- 未能完成模拟器装机端到端验证：纯软件模拟 9 分钟仍处于 `offline`，已终止并清理进程。

## 1.0.0-rc2 · 2026-12-26 · 模拟器实跑版

在 Android 14 模拟器（纯软件模拟）上实际运行并走查后发布。

### 修复
- **致命：** 年龄确认、同意、设置开关等持久化状态改变后界面不刷新，任何用户都会卡在第一屏。现所有设置写入都会触发界面重新绘制。
- 练习完成后不再直接关闭页面，新增总结卡片（本次记录内容、录音已释放、下一步建议）。
- 底部导航栏改用页面底色；内容页筛选标签改为横向滑动，不再换行；同意页标题字号调小；测评页补充已完成次数。

### 实跑结论
通过：启动与年龄确认、同意、今日、测评、成果、设置页开关、真实录音、静音降级自评、练习总结、测评作答；全程无代码崩溃。
未走到：内容详情（点选释义与播放）、最小对立听辨页、设置页下半部分、有声音时的评测。

### 已知问题
- 启动时在主线程读取并校验全部内置音频、内容页一次性绘制全部卡片，在慢速模拟器上多次触发“应用无响应”；真机耗时待实测。
- 成果页“情绪安全”在无数据时显示满格，待确认是否合理。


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
