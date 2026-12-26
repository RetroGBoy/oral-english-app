# 缺陷与问题台账（Issue Log）

> 编号规则：ISS-YYYYMMDD-NN；状态 `OPEN` / `FIXED` / `VERIFIED` / `DEFERRED` / `EXTERNAL`。

| ID | 发现日期 | 严重度 | 描述 | 影响 | 处置 | 状态 |
|---|---|---|---|---|---|---|
| ISS-20261226-01 | 2026-12-26 | P0 | W1 APK 仅含静态 `SessionScreen`，无录音/播放/导航/题库/成绩页/门禁，属于框架验证版而非功能成品 | 用户无法进行口语训练；验收落差 | W2 T-203…T-213 功能化；0.2.0-w2 APK 六条旅程代码闭环，29 pytest + 5 JVM 全绿 | VERIFIED（自动化层）；真机待验 |
| ISS-20261226-02 | 2026-12-26 | P0 | `LocalBaselineEval` 为确定性占位（仅按样本长度返回 intelligibility=2），非真实语音比对 | 反馈无证据价值 | W2 `SignalCompareEval` + `SignalFeatures`（时长/能量包络/过零率/频谱质心）端侧比对；W3 接入 sherpa-onnx | FIXED（W2 基线）/ OPEN（W3 识别） |
| ISS-20261226-03 | 2026-12-26 | P1 | `LocalDb.onUpgrade` 为空实现，版本升级迁移未定义 | 后续 schema 升级可能失败 | W2 明确 `DB_VERSION=1` 与附加索引迁移策略，不静默清空 | VERIFIED |
| ISS-20261226-04 | 2026-12-26 | P1 | `LocalDb` 创建 AndroidKeyStore 密钥但未对敏感元数据做字段级加密封装 | 数据库文件内容可被 root 读取 | W2 新增 `encryptMeta` AES-GCM 字段级加密；整库加密方案留待真机安全复核 | FIXED（字段级）/ OPEN（整库复核） |
| ISS-20261226-05 | 2026-12-26 | P1 | 内容库仅 38 条、8 条音频，不足以支撑多情境多题型与 DSR 调度 | 训练重复、等级覆盖不足 | W2 扩容 v0.2 至 108 条 + 24 条双标识音频，manifest SHA-256 全过 | VERIFIED |
| ISS-20261226-06 | 2026-12-26 | P1 | `app/android/.kotlin/errors/*.log` 被纳入 Git 跟踪 | 仓库噪音 | 加入 `.gitignore` 并 `git rm --cached` | FIXED |
| ISS-20261226-07 | 2026-12-26 | P2 | GitHub 连接器 OAuth 网关 404、无 token，远端仓未建立 | 协作与备份受限 | 本地 Git 托管持续交付；授权后 `git remote add` + push | EXTERNAL |
| ISS-20261226-08 | 2026-12-26 | P0 | 29 项 M0 法务逐源复核、心理测量与中端真机压测尚未执行 | 不具备上架资格 | 输出完整清单、隐私政策、PIA、A/B 与真机验收表；标记外部门禁，不虚报 | EXTERNAL |

> 历史已修复项（W1）：IRT θ 梯度符号反向、18 条内容资产缺溯源字段、Gradle init 脚本冲突、Kotlin 2.0 编译 API 变更、APK `assets/core/core/` 双路径残留、pytest 插件异常。详见 `pm/09_DECISION_LOG.md` 与 git log。
| I-009 | 高 | 已解决 | 2026-12-26 | 构建命令以管道结尾导致退出码失真，编译失败被报告为成功，APK 实为旧产物 | 改为直接读取构建工具退出码；每项检查单独记录 rc |
| ISS-20261226-10 | 2026-12-26 | 高 | `SoftCard` 接收者类型写错，全部页面无法编译 | 交付可信度受损 | 修正为 `ColumnScope` | CLOSED |
| ISS-20261226-11 | 2026-12-26 | 高 | 打包路径重复拼接 `content/`，APK 内无任何音频且任务不报错 | 交付可信度受损 | 修正路径；新增直接检查 APK 成品的 JVM 测试 | CLOSED |
| ISS-20261226-12 | 2026-12-26 | 高 | 应用按仓库路径查找音频，与包内路径不一致，内容加载会失败 | 交付可信度受损 | 统一为包内路径；单条音频缺失时降级 | CLOSED |
| ISS-20261226-13 | 2026-12-26 | 高 | 界面行为从未在真机或模拟器上运行验证（环境无设备） | 不具备真机可用性与上架资格 | 需在 Android 真机上按 `docs/25_DEVICE_QA_CHECKLIST.md` 走查 | OPEN |
| ISS-20261226-14 | 2026-12-26 | 高 | 离线语音识别未接入，发音评测仅为声学特征比对 | 不具备真机可用性与上架资格 | T-301；需先确认 Android 库发布坐标并具备可运行设备 | OPEN |

