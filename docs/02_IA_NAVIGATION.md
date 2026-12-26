# 信息架构与导航规范

## 1. 顶层结构（5 Tab，Material 3 NavigationBar）

| Tab | 页面 | 主职责 | REQ |
|---|---|---|---|
| 今日 | `TodayScreen` | 到期复习数、今日推荐任务、继续上次会话 | REQ-08 |
| 内容 | `LearnScreen` | 词块/情境/题卡浏览、点选释义、示范音播放、溯源详情 | REQ-01/02/03 |
| 测评 | `AssessmentScreen` | 4 类题型等级模拟、θ 估计、样本不足提示 | 方案16 |
| 成果 | `ProgressScreen` | 投入度四维、进步证据、自我参照趋势 | REQ-06/16 |
| 设置 | `SettingsScreen` | 年龄门禁、同意、附带效果层、自检、白名单预览、删除 | REQ-07/10/14 |

## 2. 训练会话子流程（Modal 全屏，不可被 Tab 切换静默丢弃）

```
Today / Learn / Assessment
   └─ SessionScreen (IDLE → PREPARE → CAPTURE → ON_DEVICE_EVAL
                     → FEEDBACK ⇄ REPAIR_RETRY → SUMMARY
                     ↘ DEGRADED → SUMMARY ; CAPTURE → ABORTED)
```

## 3. 导航与返回栈规则

1. 会话处于 `CAPTURE` 或 `ON_DEVICE_EVAL` 时，系统返回键触发 `ABORTED` 并释放 `AudioHandle`，不静默退出。
2. 会话处于 `FEEDBACK` 时返回 → 进入 `SUMMARY` 并落库，避免丢失证据。
3. Tab 切换不销毁 DB-L 状态；`SessionViewModel` 在进程重建时从 DB-L 还原到期队列。
4. 年龄门禁未完成前，所有 Tab 与训练路由被拦截，仅显示 `AgeGateScreen`。
5. 未成年人模式：设置页隐藏「分享」与「公开排名」入口；成果页无他人比较模块。

## 4. 状态到路由映射

| 状态机 | UI 表现 |
|---|---|
| `session.IDLE / PREPARE` | 任务卡 + 准备倒计时 + 「开始说」 |
| `session.CAPTURE` | 录音电平 + 计时 + 「结束/取消」 |
| `session.ON_DEVICE_EVAL` | 「本机分析中」进度指示（≤3s） |
| `session.FEEDBACK` | 可理解度分档 + 阶梯提示 + 证据绑定反馈 + 「再试一次 / 完成」 |
| `session.REPAIR_RETRY` | 回到 PREPARE，保留原任务 ID |
| `session.DEGRADED` | 「本机识别受限：自评 + 原音对比」，无云端按钮 |
| `session.ABORTED` | 「已安全取消，未保存录音」 |
| `sync.REVOKED` | 设置页显示「已撤回同意，队列已清空」 |
