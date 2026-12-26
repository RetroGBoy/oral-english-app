# SRS-03 · 会话、录音、端侧评测与反馈（具体需求）

| ID | 输入 | 处理 | 输出 | 异常 | 验收 |
|---|---|---|---|---|---|
| SRS03-1 | 选择任务，事件 `start_task` | `IDLE→PREPARE`，按 `prep_seconds` 倒计时 | 准备界面 | 倒计时为 0 | 自动进入 CAPTURE |
| SRS03-2 | 点「开始说」 | 请求 `RECORD_AUDIO`；AudioRecord 16kHz/mono/16bit；样本写入内存 `AudioHandle` | 电平可视化 | 权限拒绝 | E-1001，可进入 DEGRADED |
| SRS03-3 | 点「结束」 | `CAPTURE→ON_DEVICE_EVAL`；计算时长/有效语音占比/能量包络距离/过零率/频谱质心；与参考特征比对 | `intelligibility 0–4`、`hint_level 0–5`、`evidence_id` | 超时/低电量 | `DEGRADED`（E-1003/1004） |
| SRS03-4 | 评测结果 | `ON_DEVICE_EVAL→FEEDBACK`；按规则生成证据绑定文案 + `next_step`；写 `session_result` 与 `feedback_evidence` | 分档 + 阶梯提示 + 积极反馈 | — | 无 ASR 裸分/百分比；每条有 evidence_id（TC-EV-04/10/11/14） |
| SRS03-5 | 点「再试一次」 | `FEEDBACK→REPAIR_RETRY→PREPARE`，保留 task_id | 重录流程 | — | 重评后 `repaired=1`（TC-EV-07） |
| SRS03-6 | 来电/撤回同意 | `CAPTURE→ABORTED`；`AudioHandle.release()` | 取消提示 | — | 不写 session_result（TC-EV-09） |
| SRS03-7 | 附带效果层开关 | 关：不显示夸赞横幅/庆祝/分享；核心训练不变 | 偏好持久化 | — | 开关可独立控制（TC-EV-12） |
| SRS03-8 | T3 预算 | 按自然周统计 T3；第 3 次降 T2；MINOR 上限 T1；低成就高焦虑上限 T2 | 实际 tone_tier | — | T3 周 ≤2（TC-EV-13） |

硬约束：W2 评测不得宣称为 ASR 或 AI 纠音；W3 接入 sherpa-onnx 后仍禁裸分对外展示。
