# 进度状态看板（Status Board）

> 更新时间：2026-12-26；版本：`0.2.0-w2`；基线 commit：`9503852`（W1），W2 待提交。

## 1. 对核心问题的诚实回答

**Q：APP 的功能结构是否已经搭建完成？**
**A：W1 时没有；W2 已搭建完成核心功能结构，但产品全量功能尚未完成（W3–W8 仍在排期）。**
- W1 仅交付契约、参考引擎、内容种子与静态骨架 APK，六条核心用户旅程均未闭环。
- W2 交付了完整的功能结构：5 Tab 导航、年龄门禁/同意、内容浏览与点选释义、AI 示范音播放、真实录音、端侧信号特征比对、证据绑定反馈、DSR 复习队列、等级模拟、成果页、设置/自检/白名单预览/导出/删除。
- 「功能结构完成」≠「可上架成品」：端侧识别准确率（W3）、云同步（W5）、真机性能与法务/心理测量门禁（W8）仍为 OPEN。

**Q：给出的 APK 是框架性文件还是功能性文件？**
**A：W1 的 APK 是框架性验证文件；当前 `0.2.0-w2` 的 APK 是功能性 MVP 文件。**
- W1：`MainActivity` 仅渲染一个静态 `SessionScreen`，无录音/播放/导航/题库/成绩页/门禁。
- W2：APK 11MB，含 `assets/core` 5 份契约、`assets/content` 108 条自产内容与 24 条双标识合成音频；可在 Android 真机走通 J1–J6 六条端侧闭环（飞行模式可用）。

## 2. 当前资产实况

| 层 | 已有 | 判定 |
|---|---|---|
| 契约与 schema | 5 份 spec + 2 份 schema | 完整（W1 级） |
| 平台无关引擎 | 8 个 Python 模块 | 参考实现完整 |
| Android 端 | 18 个 Kotlin 源文件 + 2 个 JVM 单测类（5 项） | **功能性 MVP**（W2） |
| 内容库 | v0.2 共 108 条自产内容 + 24 条 Kokoro 合成音频 | 规模扩展完成，人工抽检待教研 |
| 合规与台账 | SBOM/NOTICES、29 项 M0 清单、隐私政策/PIA/同意文案 | 文档齐备，逐源复核待法务 |
| PM 与配套 | 14 份 PM + 26 份 docs + 5 份 SRS + 2 份 design + 看板 | 49 份，均为具体可执行需求 |
| 测试 | 11 个 Python 测试文件、29 项断言 + 5 项 JVM | W2 范围全绿 |

## 3. 需求与旅程完成率（严格口径）

| 指标 | W1 实测 | W2 实测 | 说明 |
|---|---|---|---|
| Backlog 总需求 / P0 | 57 / 42 | 57 / 42 | `pm/02_BACKLOG.md` |
| 需求 DONE / P0 DONE | 7 / 6 | **43 / 36** | 其余为「部分」或「TODO（W3–W6）」，不虚报 |
| 核心用户旅程完整闭环 | 0 / 6 | **6 / 6（代码与自动化层）** | 真机实测仍属外部门禁 |
| 真实录音→本机评测→反馈 | ✗ | ✓（信号特征分档，非 ASR） | W3 升级端侧识别 |
| 音频真实播放与双标识 | ✗ | ✓ | MediaPlayer + AssetFileDescriptor，不落盘 |
| 真机压测 / 法务 / 心理测量 | ✗ | ✗ 外部门禁 | 保持 OPEN |

## 4. 自动化验证结果（2026-12-26）

- `python3 -m pytest -q` → **29 passed**
- `gradle assembleDebug testDebugUnitTest` → **BUILD SUCCESSFUL**，JVM 5 tests / 0 failures / 0 errors
- `validate_contract.py` / `scan_forbidden.py` / `sbom_notice.py` → 五道 CI 断言全绿
- `quality_check.py` → v0.1 8/8、v0.2 24/24 音频达标
- `test_apk_assets.py` + `test_w2_delivery.py` → APK 契约、108 条内容、24 条音频、49 份文档闭环全过

## 5. 阻塞与外部依赖（保持 OPEN）

| 项 | 类型 | 说明 |
|---|---|---|
| 中端真机压测（内存/P95/电量/容量/飞行模式） | 外部门禁 | `docs/25_DEVICE_QA_CHECKLIST.md` 17 项未执行 |
| 心理测量信度、效度、DIF 与情绪安全 | 外部门禁 | `docs/16_PSYCHOMETRICS.md` 待持证人员试测 |
| 29 项 M0 法务逐源复核与上游署名 | 外部门禁 | `compliance/pending_checklist.md` |
| 云同步后端与账号体系 | 排期 | W5；W2 仅本地队列与白名单预览 |
| GitHub 远端建仓 | 环境阻塞 | OAuth 网关 404、无 token；本地 Git 已运行 |

## 6. 下一动作（W3）

1. T-301 接入 sherpa-onnx + ONNX Runtime Mobile 离线识别与音素提示，仍禁 ASR 裸分对外。
2. T-302 最小对立对听辨交互（当前仅展示列表）。
3. T-304 执行中端真机性能基线采样，确定内存/P95 阈值。
4. 持续维护 PM 看板与 Issue Log，禁止把外部门禁标为 DONE。
