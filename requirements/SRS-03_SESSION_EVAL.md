# SRS-03 · 会话、录音、端侧评测与反馈（具体需求）

| ID | 输入 | 处理 | 输出 | 异常 | 验收 |
|---|---|---|---|---|---|
| SRS03-1 | 选择任务，事件 `start_task` | `IDLE→PREPARE`，按 `prep_seconds` 倒计时 | 准备界面 | 倒计时为 0 | 自动进入 CAPTURE |
| SRS03-2 | 点「开始说」 | 请求 `RECORD_AUDIO`；AudioRecord 16kHz/mono/16bit；样本写入内存 `AudioHandle` | 电平可视化 | 权限拒绝 | E-1001，可进入 DEGRADED |
| SRS03-3 | 点「结束」 | `CAPTURE→ON_DEVICE_EVAL`；离线词识别 + 逐词对齐 + 声学/节奏对照；识别文本比对后立即丢弃 | `accuracy 0–100`、`word_verdicts`、`completeness`、`fluency`、`similarity`、`intelligibility 0–4`（兼容存储）、`evidence_id` | 超时/低电量/无识别 | `DEGRADED`（E-1003/1004），仅自评与示范音对照，不虚构逐词 |
| SRS03-4 | 评测结果 | `ON_DEVICE_EVAL→FEEDBACK`；生成明确判定、逐词状态、具体改法与 `next_step`；写 `session_result` 与 `feedback_evidence` | 准确度 + 判定 + 逐词对错 + 维度 + 针对性提示 | — | 每个目标词都有状态；错词给出具体改法；识别原文不显示、不落盘（2.0 口径见 `docs/26_PRODUCT_REDESIGN.md`） |
| SRS03-5 | 点「再试一次」 | `FEEDBACK→REPAIR_RETRY→PREPARE`，保留 task_id | 重录流程 | — | 重评后 `repaired=1`（TC-EV-07） |
| SRS03-6 | 来电/撤回同意 | `CAPTURE→ABORTED`；`AudioHandle.release()` | 取消提示 | — | 不写 session_result（TC-EV-09） |
| SRS03-7 | 附带效果层开关 | 关：不显示夸赞横幅/庆祝/分享；核心训练不变 | 偏好持久化 | — | 开关可独立控制（TC-EV-12） |
| SRS03-8 | T3 预算 | 按自然周统计 T3；第 3 次降 T2；MINOR 上限 T1；低成就高焦虑上限 T2 | 实际 tone_tier | — | T3 周 ≤2（TC-EV-13） |

新增需求（2.0）：
| SRS03-9 | 导入英文文本 | 粘贴或 `.txt` → 分句成卡 → 本机合成 16kHz 示范音 | 导入句列表 + 示范音 | 无英语合成音色 | 仍按文字跟读并逐词评分，提示可跟读 |
| SRS03-10 | 点击错词 | 单独回放该词的示范读法（可用合成音时） | 词级对照听音 | 无示范音 | 回放整句或安静忽略 |
| SRS03-11 | 修复重试 | 保留上一轮准确度，重评后显示本轮与上轮差值 | 进步对比 | — | 差值仅在同句同轮次展示 |

硬约束：识别原文不显示、不落盘、不上传；逐词结果只基于目标词与判定状态，不得输出用户原句转写；不得与他人比较。
