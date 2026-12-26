# 可执行测试用例库（TC）

> 每条包含前置、步骤、预期结果；W2 起逐条在 Debug APK 上执行并标注结果。

## AC · 启动与合规

| TC | 前置 | 步骤 | 预期 |
|---|---|---|---|
| TC-AC-01 | 全新安装 | 启动应用 | 仅显示年龄门禁，无 Tab、无训练入口 |
| TC-AC-02 | 选择「未满 18」 | 完成同意并进入设置与成果页 | MINOR 模式；无分享入口；反馈语气上限 T1；T3 计数不增 |
| TC-AC-03 | 选择「未满 14」 | 进入流程 | CHILD_SENSITIVE；上传锁定；出现监护人同意 |
| TC-AC-04 | 首次启动 | 在隐私同意页点「仅浏览内容」 | 可浏览只读内容；`identity` 表无新增记录 |
| TC-AC-05 | 任意状态 | 查看 `local_user_id` | 以 `lu_` 开头；无 IMEI/Android ID/MAC 读取记录 |
| TC-AC-06 | 无账号 | 走通 J2/J3/J4/J5/J6 | 无登录墙，全部本地功能可用 |
| TC-AC-07 | 有学习数据 | 设置→一键删除本机全部学习数据→二次确认 | DB-L 表清空；重启重新触发年龄门禁与同意 |
| TC-AC-09 | 任意状态 | 设置→零上传自检 | 显示 8 个上传字段与 16 项禁出端字段；无真实敏感数据 |
| TC-AC-10 | 已开启同步后撤回 | 设置→撤回同意 | `sync_queue` 清空；状态 `REVOKED`；不再发起请求 |

## CT · 内容与示范音

| TC | 前置 | 步骤 | 预期 |
|---|---|---|---|
| TC-CT-01 | 进入内容页 | 观察任一学习卡默认态 | 仅英文与情境可见；中文释义文本不存在 |
| TC-CT-02 | 同 TC-CT-01 | 点「查看中文释义」→ 再点收起 | 点选后出现中文；收起后消失 |
| TC-CT-03 | 有音频资产 | 点「播放示范音」 | 播放 16kHz WAV；显示「AI 合成示范音」 |
| TC-CT-04 | 内容列表 | 按 domain + CEFR 组合筛选 | 结果与资产数量一致 |
| TC-CT-05 | 任一内容 | 打开溯源详情 | 显示 origin/source_id/license/version/review_status/ai_generated_flag |
| TC-CT-08 | 故意破坏 manifest 哈希 | 启动应用 | 拒绝加载并提示回滚至上一版本 manifest |
| TC-CT-10 | 音频详情 | 查看模型信息 | 显示 `kokoro-82m` / `Apache-2.0` / voice_profile_id |

## EV · 录音、评测与反馈

| TC | 前置 | 步骤 | 预期 |
|---|---|---|---|
| TC-EV-01 | 已授权麦克风 | 开始说→发声 3 秒→结束 | AudioRecord 16kHz 单声道；电平可视化 |
| TC-EV-02 | 同 TC-EV-01 | 录音期间与结束后检查文件与网络 | 无音频文件落盘；无任何网络请求；`AudioHandle.release()` 已调用 |
| TC-EV-03 | 同 TC-EV-01 | 等待评测结果 | ≤3 秒返回可理解度分档 0–4 与提示层级 0–5 |
| TC-EV-04 | 同 TC-EV-03 | 查看反馈文案 | 无 ASR 裸分/准确率百分比；仅分档与下一步动作 |
| TC-EV-05 | 同 TC-EV-03 | 对照参考音频 | 输出基于时长/能量包络/过零率/频谱质心的本机对比结果 |
| TC-EV-07 | FEEDBACK 态 | 点「再试一次」→ 重录 | 状态 FEEDBACK→REPAIR_RETRY→FEEDBACK；更新 evidence_id |
| TC-EV-08 | 模拟低电量/评测失败 | 进入会话 | DEGRADED：仅自评 1–5 + 原音对比；无云端按钮 |
| TC-EV-09 | CAPTURE 态 | 触发来电或撤回同意 | 进入 ABORTED；句柄释放；不写 session_result |
| TC-EV-10 | 完成会话 | 查询 DB-L | `session_result` 与 `feedback_evidence` 各新增且 evidence_id 一致 |
| TC-EV-11 | 任意反馈 | 检查文案 | 指向具体动作，无人格表扬、无他人比较，符合 E0–E4/T1–T3 |
| TC-EV-12 | 设置页 | 关闭附带效果层 → 训练 | 无夸赞横幅/庆祝/分享入口；训练闭环不变 |
| TC-EV-13 | 成年模式一周内 | 触发第 3 次 T3 | 自动降为 T2；预算计数 ≤2 |
| TC-EV-14 | 任意庆祝反馈 | 查看下一步 | `next_step` 非空且为具体动作 |

## LR / SY · 复习、等级、成果与同步

| TC | 前置 | 步骤 | 预期 |
|---|---|---|---|
| TC-LR-01 | 有 DSR 数据 | 打开今日页 | 到期数量与 `dsr_state.due_at <= now` 一致 |
| TC-LR-02 | 完成一次训练 | 检查 `dsr_state` | difficulty/stability/retrievability/due_at/reps 按 DSR 单调更新 |
| TC-LR-03 | 完成训练后重启 | 打开今日页 | 到期队列与重启前一致 |
| TC-LR-04 | ≥10 次会话 | 进入测评结果 | 显示 level_band 与 level_uncertainty |
| TC-LR-05 | <10 次会话 | 进入测评结果 | 显示 `data_accumulating`，不显示确定性等级 |
| TC-LR-07 | 有投入度事件 | 成果页 | 展示精力/兴趣/坚持/情绪安全四维趋势 |
| TC-LR-09 | 成果页 | 查找排名与等效分 | 无他人名次、无官方等效分、无裂变入口 |
| TC-SY-01 | 构造快照 | 调用 `SyncWhitelist.validate` | 键集合恰好 8 字段；多/少字段均拒绝 |
| TC-SY-02 | 构造快照 | 检查时间戳 | 仅小时桶，无毫秒级逐题时间戳 |
| TC-SY-04 | 设置页 | 打开上传字段预览 | 展示 8 字段样例，不含真实敏感数据 |
| TC-SY-06 | 未登录 | 飞行模式 + 抓包 | `sync_queue` 为空；无出端请求 |
