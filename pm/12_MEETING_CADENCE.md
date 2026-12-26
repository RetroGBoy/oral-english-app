# 研发例会与汇报机制（Cadence）

| 机制 | 频率 | 输入 | 输出 | 记录位置 |
|---|---|---|---|---|
| 迭代启动 | 每 W 开始 | `pm/02_BACKLOG.md`、`pm/05_RISK_REGISTER.md` | 本迭代范围与 DoD 确认 | `pm/03_SPRINT_PLAN.md` |
| 每日进度同步 | 每工作日 | `pm/04_STATUS.md`、`pm/08_ISSUE_LOG.md` | 完成/阻塞/次日动作（≤10 行） | `pm/04_STATUS.md` 追加 |
| 缺陷复盘 | 每个 P0 关闭时 | Issue 描述、复现步骤、修复提交 | 根因与防回归断言 | `pm/08_ISSUE_LOG.md` |
| 验收评审 | 每 W 结束 | APK、测试报告、六条旅程录屏/截图 | DONE / 打回（附原因） | `pm/07_ACCEPTANCE_MATRIX.md` |
| 合规与风险评审 | 每 W 结束 | `compliance/pending_checklist.md`、R-01…R-13 | 风险状态更新 | `pm/05_RISK_REGISTER.md` |
| 外部门禁推进 | 每周 | 真机清单、法务清单、心理测量方案 | 预约与签字进度 | `pm/10_RESOURCE_PLAN.md` |

## 汇报口径（强制）

- 只报「可判定事实」：文件路径、测试数量、旅程通过数、APK 版本号。
- 禁止用「基本完成」「大体可用」「框架已就绪」替代功能验收结论。
- 外部门禁必须单列「未执行」，不得混入已完成百分比。
