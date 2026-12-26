# 完成定义（Definition of Done）与门禁

## 1. 单条需求 DoD（六项全满足才算 DONE）

1. **追溯**：在 `pm/02_BACKLOG.md` 有唯一 ID、优先级、依据 REQ 与可判定验收标准。
2. **实现**：有明确代码文件路径与版本号；UI 文案登记在 `docs/18_USER_ONBOARDING_COPY.md`。
3. **测试**：有对应自动化断言（Python/JVM）或可复现的人工验收步骤（TC 编号）。
4. **合规**：未引入 `on_device_only_fields` 出端路径；未引入禁用词与外部版权内容。
5. **文档**：相关 PRD/规范/数据字典/SOP 已同步，不出现文档与代码漂移。
6. **构建**：`assembleDebug` 与 `pytest -q` 全绿，APK assets 契约校验通过。

## 2. 迭代 DoD

- 六条核心用户旅程全部可在 Debug APK 走通（W2 起）。
- `pm/04_STATUS.md`、`pm/08_ISSUE_LOG.md`、`CHANGELOG.md` 已更新。
- 所有新增风险已进 `pm/05_RISK_REGISTER.md`。
- 没有把外部门禁项标记为 DONE。

## 3. 五道自动 CI 断言（不可关闭）

| # | 断言 | 脚本 |
|---|---|---|
| 1 | `on_device_only_fields ∩ db_u_whitelist == EMPTY` | `app/core/scripts/validate_contract.py` |
| 2 | DB-U 载荷键集合恰好等于 8 字段白名单 | `tests/test_zero_upload.py` |
| 3 | 禁用词、人格表扬、排名宣称、逐题出端扫描 | `app/core/scripts/scan_forbidden.py` |
| 4 | SBOM 与 NOTICES 与依赖清单一致 | `app/core/scripts/sbom_notice.py` |
| 5 | APK `assets/core/` 契约齐全且 SHA-256 与 manifest 一致 | `tests/test_apk_assets.py` |

## 4. 外部门禁（不可由代码或文档替代）

| 门禁 | 通过条件 | 当前 |
|---|---|---|
| M-1 真机性能 | 中端机内存峰值/P95/电量/离线包容量达标并留档 | OPEN |
| M0 法务复核 | 29 项逐源复核 + 上游署名签字 | OPEN |
| 心理测量 | 信度、效度、DIF 与情绪安全试测报告签字 | OPEN |
| 商店过审 | 隐私政策、PIA、未成年人模式、双标识材料齐全 | OPEN |

## 5. 禁止的"假完成"

- 用静态页面、占位 Text、TODO 注释充当功能实现。
- 把 `LocalBaselineEval` 这类确定性占位评测宣称为"已实现 AI 纠音"。
- 把本地契约测试通过宣称为"真机可用/零上传经抓包证实"。
- 把外部门禁项从清单中删除而不是标记 OPEN。
