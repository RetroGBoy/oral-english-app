# 未成年人保护方案

## 1. 状态机（`app/core/spec/state_machine.json`）

`UNKNOWN → ADULT (age≥18)` / `UNKNOWN → MINOR (14≤age<18)` / `UNKNOWN → CHILD_SENSITIVE (age<14)`；生日更新可将 MINOR 转入 CHILD_SENSITIVE；状态不可逆降级为 ADULT 除非重新完成年龄核验。

## 2. 分级限制矩阵

| 能力 | ADULT | MINOR | CHILD_SENSITIVE |
|---|---|---|---|
| 核心训练闭环 | ✓ | ✓ | 需监护人同意后 ✓ |
| 原声分享 | 默认关，可手动开 | **永久关闭** | **永久关闭** |
| 陌生人社交 | 默认关 | **永久关闭** | **永久关闭** |
| 反馈语气上限 | T3（周 ≤2） | **T1** | **T1** |
| 附带效果层 | 可开可关 | 仅非传播部分，默认关 | 默认关 |
| 公开排名 | 默认关 | 关闭 | 关闭 |
| 账号同步 | 可选 | 需监护人同意 | 需监护人同意 |
| 敏感个人信息处理 | — | — | 单独同意 + 监护人确认 |

## 3. 工程落点

- `age_gate.py` 与 Android `AgeGate.kt` 共用同一规则；`feedback_rules.json` 中 `minor_mode_max_tone="T1"` 强制生效。
- 进入 MINOR/CHILD_SENSITIVE 时，UI 隐藏分享入口；服务端（W5）对未成年人账号拒绝任何分享与社交接口请求。
- 首发 18+，未成年人模式作为合规保护路径而非营销卖点。

## 4. 验收用例

TC-AC-01（未选择年龄不可进入）、TC-AC-02（MINOR 无分享入口且语气 ≤T1）、TC-AC-03（CHILD_SENSITIVE 锁定上传并触发监护人同意）。
