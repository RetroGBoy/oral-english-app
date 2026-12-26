# 产品需求池（Backlog · 具体可执行需求）

> 格式约定：每条需求必须可判定「通过/不通过」，禁止"体验更好""界面美观"类不可验收表述。
> 优先级：P0 = 闭环必需；P1 = 核心体验；P2 = 增强与商业化边界；P3 = 后续迭代。
> 状态：`DONE`（代码+测试已验）/ `WIP` / `TODO` / `EXTERNAL`（外部门禁）。

## A. 启动、身份与合规（AC）

| ID | 具体需求 | 验收标准 | REQ | 优先级 | 状态 |
|---|---|---|---|---|---|
| AC-01 | 首次启动显示年龄门禁：选择「已满 18 周岁」或「未满 18 周岁」 | 未选择前不进入任何训练页；选未成年人进入 MINOR 模式并永久禁用音频分享 | REQ-14 | P0 | DONE |
| AC-02 | 未成年人模式强制 T1 语气、关闭附带效果层分享、关闭陌生人社交 | 规则引擎读取 `budget.minor_mode_max_tone=T1`；UI 无分享入口 | REQ-07/14 | P0 | DONE |
| AC-03 | 未满 14 周岁进入 `CHILD_SENSITIVE`，触发监护人同意与敏感信息流程 | 状态机出现 `CHILD_SENSITIVE` 且所有上传开关锁定关闭 | REQ-14 | P0 | DONE |
| AC-04 | 首次启动展示隐私政策与同意版本 `v1.0`，用户可拒绝后仅使用本地只读内容 | 拒绝后 DB-L 不写入身份与行为表；同意版本写入 `identity.consent_version` | REQ-08/10 | P0 | DONE |
| AC-05 | `local_user_id` 在本地首次启动生成，与设备标识符无派生关系 | 值为 `lu_` + 随机 UUID；禁用 IMEI/Android ID/MAC 读取 | REQ-09 | P0 | DONE |
| AC-06 | 未注册账号可使用全部训练与本地数据 | 无账号时工作台不出现登录墙、不阻塞任何训练入口 | REQ-09 | P0 | DONE |
| AC-07 | 设置页提供「一键删除本机全部学习数据」 | 删除 DB-L 全部表并重置 `local_user_id`；二次确认后执行 | REQ-08 | P0 | DONE |
| AC-08 | 设置页提供「导出本机数据」为本地 JSON 文件（由用户自行选择保存位置） | 导出内容不含音频/声纹/转写；仅含进度与证据元数据 | REQ-08/12 | P1 | DONE |
| AC-09 | 设置页提供「零上传自检」按钮，展示网络权限与实际出端字段清单 | 自检显示 `db_u_whitelist` 8 字段与 `on_device_only_fields` 16 项；给出本机抓包自检指引 | REQ-12 | P1 | DONE |
| AC-10 | 同意撤回与账号删除触发同步队列级联撤销 | `sync` 状态机进入 `REVOKED`，清队列并发删除请求（后端落地在 W5） | REQ-11 | P0 | 部分（本地撤销 DONE / 云级联 W5） |

## B. 内容与沉浸式展示（CT）

| ID | 具体需求 | 验收标准 | REQ | 优先级 | 状态 |
|---|---|---|---|---|---|
| CT-01 | 学习卡默认只显示英文与情境图/场景描述，**不渲染中文** | 默认 Compose 树中不存在中文释义文本节点；单测断言 | REQ-01 | P0 | DONE |
| CT-02 | 中文释义需用户点选「查看中文释义」后才显示，再次点选收起 | 点选切换 `showGloss`；收起后中文文本节点消失 | REQ-01 | P0 | DONE |
| CT-03 | 每张卡提供示范音频播放按钮，播放构建期 Kokoro 合成音频 | 点击播放 16kHz 单声道 WAV；界面显示「AI 合成示范音」双标识 | REQ-03 | P0 | DONE |
| CT-04 | 内容按领域（travel/daily/work/study/social/health 等）与 CEFR 分级筛选 | 列表可按 domain 与 cefr_ref 组合过滤，结果数量实时展示 | REQ-02 | P1 | DONE |
| CT-05 | 每条内容显示来源标识（自产、版本、审核状态、AI 标识） | 详情页可查 `source_id/license/version/origin/review_status/ai_generated_flag` | REQ-02 | P1 | DONE |
| CT-06 | 情境题卡提供英文本指令、准备倒计时、目标轮次 | 倒计时按 `prep_seconds` 递减归零；`target_turns` 显示 | REQ-02 | P1 | 部分（W4） |
| CT-07 | 最小对立对训练（如 ship/sheep）提供成对示范与听辨选择 | 至少 2 选 1 听辨，答对/答错仅给本机提示，无他人比较 | REQ-02 | P2 | 部分（W3） |
| CT-08 | 内容资产 manifest 校验失败时拒绝加载并提示一键回滚版本 | 校验 SHA-256 失败 → 进入 `ROLLBACK` 提示，加载上一版 manifest | REQ-15 | P0 | 部分（校验 DONE / 一键回滚 W4） |
| CT-09 | 用户可手动扩容本地自产内容包（导入符合 schema 的 JSON） | 导入前逐条校验溯源字段与禁词，任一失败整包拒绝 | REQ-02 | P2 | TODO（W4） |
| CT-10 | 每条示范音附带「AI 合成示范音」显式标签与模型许可信息 | 音频详情页展示 `model_id/license_id/voice_profile_id` | REQ-03 | P0 | DONE |

## C. 录音、端侧评测与反馈（EV）

| ID | 具体需求 | 验收标准 | REQ | 优先级 | 状态 |
|---|---|---|---|---|---|
| EV-01 | 用户点击「开始说」后启动 AudioRecord 录制 16kHz 单声道 PCM | 采样率 16000、单声道；录音状态有可视化电平指示 | REQ-04 | P0 | DONE |
| EV-02 | 录音样本仅驻留内存 `AudioHandle`，不可序列化、不落盘、不联网 | `AudioHandle` 无 Parcelable/Serializable；全局无写音频文件代码路径 | REQ-12 | P0 | DONE |
| EV-03 | 点击「结束」后 3 秒内给出端侧可理解度分档（0–4）与提示层级（0–5） | 纯本机计算；无网络请求；3 秒内返回 | REQ-04/05 | P0 | DONE |
| EV-04 | 对外**禁止展示 ASR 裸分或百分比分数**，只呈现可理解度分档与可操作下一步 | UI 文案扫描无「ASR 裸分/准确率 xx%」；反馈规则禁用词扫描通过 | REQ-05 | P0 | DONE |
| EV-05 | 端侧对比参考音频的时长、能量包络、过零率与频谱质心特征 | 产出 `intelligibility` 与 `hint_level`；低置信进入 `DEGRADED` | REQ-04 | P0 | DONE |
| EV-06 | 提示层级按阶梯给出：先可理解度提示，再重音/节奏/词块提示，最后示范重听 | `hint_level` 0→5 逐层递增，不一次性全给 | REQ-06 | P1 | DONE |
| EV-07 | 用户可点「再试一次」进入 `REPAIR_RETRY`，修复后重评并更新证据 | 会话状态机 FEEDBACK→REPAIR_RETRY→FEEDBACK 路径可达 | REQ-06 | P0 | DONE |
| EV-08 | 降级模式：识别失败或低电量时仅提供自评 1–5 + 原音回放，不云端回退 | `DEGRADED` 状态无网络客户端调用；结果记录 `degraded_mode` | REQ-15 | P0 | DONE |
| EV-09 | 中断（来电/同意撤回）立即释放 `AudioHandle` 并进入 `ABORTED` | `CAPTURE→ABORTED`；句柄置空；不产生 session_result | REQ-12/15 | P0 | DONE |
| EV-10 | 会话结束后写入 `session_result` 与 `feedback_evidence` 到 DB-L | 每条反馈必须绑定 `evidence_id` 与本机证据 | REQ-06/08 | P0 | DONE |
| EV-11 | 积极反馈遵循 E0–E4 强度与 T1–T3 语气，禁止人格表扬与他人比较 | 文案规则见 `docs/18_USER_ONBOARDING_COPY.md`；禁用词扫描通过 | REQ-06/16 | P0 | DONE |
| EV-12 | 附带效果层（夸赞/庆祝/成绩页/分享）提供独立总开关 | 关闭后核心训练全功能可用；开关状态持久化 | REQ-07 | P0 | DONE |
| EV-13 | T3「略微夸张」语气每周最多 2 次，且必须有当次本机证据 | 预算计数器按周统计；第 3 次自动降为 T2 | REQ-07 | P0 | DONE |
| EV-14 | 每次庆祝后必须给出具体下一步动作 | 反馈对象含 `next_step` 非空字段 | REQ-06 | P0 | DONE |
| EV-15 | 低成就高焦虑状态下语气上限自动降为 T2 | 规则引擎按 `low_achievement_high_anxiety_max_tone` 生效 | REQ-07 | P1 | TODO（W6） |

## D. 复习调度、等级测评与成果（LR）

| ID | 具体需求 | 验收标准 | REQ | 优先级 | 状态 |
|---|---|---|---|---|---|
| LR-01 | 首页展示今日到期复习项数量与来源（DSR） | 从 `dsr_state` 按 `due_at <= now` 统计；数量与 DB 一致 | REQ-08 | P0 | DONE |
| LR-02 | 训练完成后按 DSR 更新 difficulty/stability/retrievability/due_at/reps/lapses | 单元测试覆盖成功与遗忘两条路径；单调性断言 | REQ-08 | P0 | DONE |
| LR-03 | 会话恢复后能从 DB-L 还原上次未完成任务的到期队列 | 冷启动后队列条数一致 | REQ-15 | P1 | DONE |
| LR-04 | 口语等级模拟含 A1–C2 展示带与能力雷达维度 | 展示 `level_band`、`level_uncertainty`、`dimension_vector` | REQ-16/方案16 | P0 | DONE |
| LR-05 | 测评样本不足 10 次会话时显示 `data_accumulating`，不显示等级带 | `level_band_min_sessions=10` 强制生效 | data_contract | P0 | DONE |
| LR-06 | 等级测评题库覆盖情境独白、问答follow-up、看图即兴、最小对立听辨 | 4 类题型可完整走通并记录证据 | REQ-02/方案16 | P1 | 部分（W4） |
| LR-07 | 成果页展示投入度四维（精力/兴趣/坚持/情绪安全）的近期趋势 | 四维均由本机 `engagement_event` 聚合，无他人排名 | REQ-06 | P0 | DONE |
| LR-08 | 成果页提供「本周具体进步证据」列表（如某词块可理解度提升） | 每条证据可点开查看对应 session_id 与时间戳（不含音频） | REQ-06 | P1 | 部分（W6） |
| LR-09 | 默认百分位仅自我参照，公开排名默认关闭 | UI 不出现他人名次；`public_ranking_default=false` | REQ-16 | P0 | DONE |
| LR-10 | 禁止显示「官方等效分/预测雅思/三天速成」等宣称 | 禁用词扫描覆盖 UI 资源与文案文件 | REQ-16 | P0 | DONE |

## E. 同步与数据边界（SY）

| ID | 具体需求 | 验收标准 | REQ | 优先级 | 状态 |
|---|---|---|---|---|---|
| SY-01 | 上传前强制通过 `SyncWhitelist.validate`，键集合必须**恰好**等于 8 字段 | 多一个或少一个字段均抛异常；单测覆盖 | REQ-10 | P0 | DONE |
| SY-02 | 时间戳粗化到小时桶 `created_at_bucket` | payload 中无毫秒时间戳 | REQ-11 | P0 | DONE |
| SY-03 | 同步状态机覆盖 LOCAL_ONLY/QUEUED/IN_FLIGHT/ACKED/CONFLICT/REVOKED | 冲突不静默覆盖 DB-L；需用户确认 | REQ-15 | P0 | TODO（W5） |
| SY-04 | 设置页可预览将上传的 8 字段样例（不含真实敏感数据） | 用户可独立核验数据边界 | REQ-10 | P1 | DONE |
| SY-05 | DB-X 匿名统计默认关闭，需单独二次同意 | 未同意时不产生任何统计事件 | data_contract | P0 | 部分（开关 DONE / 统计 W6） |
| SY-06 | 未登录时所有训练可用，`sync_queue` 为空 | 抓包或本机日志无任何出端请求 | REQ-09/12 | P0 | DONE |

## F. 工程与配套（EN）

| ID | 具体需求 | 验收标准 | REQ | 优先级 | 状态 |
|---|---|---|---|---|---|
| EN-01 | 五道 CI 断言：零上传、白名单、禁用词、SBOM/NOTICES、APK 资产 | `pytest -q` 全绿；CI yml 包含全部步骤 | REQ-12/13 | P0 | DONE |
| EN-02 | 内容版本原子切换与一键回滚 | 双目录 + 指针切换；哈希失败自动回滚 | REQ-15 | P1 | TODO（W4） |
| EN-03 | SBOM 与 NOTICES 随每次构建自动生成 | `compliance/sbom.json` 与 `NOTICES.md` 与依赖一致 | REQ-13 | P0 | DONE |
| EN-04 | 每份用户可见文案有情绪安全与禁用词复核记录 | `docs/18_USER_ONBOARDING_COPY.md` + 自动扫描 | REQ-06/16 | P1 | 部分（台账 DONE / 人工复核 M0） |
| EN-05 | 真机验收清单覆盖内存/P95/电量/容量/离线飞行模式 | `docs/25_DEVICE_QA_CHECKLIST.md` 可供测试人员逐项打勾 | M-1 | P0 | 清单 DONE / 真机未执行 |
| EN-06 | 外部法务与心理测量门禁清单 29 项 M0 | `compliance/pending_checklist.md` 逐项有责任人与状态 | M0 | P0 | 清单 DONE / 法务未执行 |
