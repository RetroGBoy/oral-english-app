# SRS-01 · 身份、同意与隐私边界（具体需求）

| ID | 输入 | 处理 | 输出 | 异常 | 验收 |
|---|---|---|---|---|---|
| SRS01-1 | 用户选择年龄范围 | 状态机 `UNKNOWN→ADULT/MINOR/CHILD_SENSITIVE`；MINOR 写 `minor_mode=true` | 进入对应能力集 | 未选择 | 拦截全部训练路由（TC-AC-01） |
| SRS01-2 | 用户同意/拒绝隐私政策 | 同意写 `identity.consent_version=v1.0`；拒绝仅允许 DB-K 只读 | 路由放行或只读态 | 版本变更 | 重新弹 CON-02，不静默沿用 |
| SRS01-3 | 首次启动 | 生成 `lu_` + 随机 UUID | `local_user_id` | 表已有 ID | 复用，不重新生成 |
| SRS01-4 | 用户点「一键删除」 | 二次确认 → 清 `identity/dsr_state/session_result/engagement_event/feedback_evidence/sync_queue` | 回到首次启动态 | 取消 | 数据不变 |
| SRS01-5 | 用户点「零上传自检」 | 列出 `db_u_whitelist` 8 字段与 `on_device_only_fields` 16 项；检测网络层无音频客户端 | 自检报告 | 发现违规 | 显示阻断提示并记录 ISSUE |
| SRS01-6 | 用户撤回同意 | `sync`→`REVOKED`；清空 `sync_queue`；停一切上传 | 撤销状态 | 无账号 | 仅本机撤销 |

硬约束：禁止读取 IMEI/Android ID/MAC；禁止默认勾选同意；禁止强制登录。
