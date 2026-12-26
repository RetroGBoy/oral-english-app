# 内容审核、抽检与下架 SOP

## 1. 入库准入（自动）

- 逐件校验 7 项溯源元数据：`origin/source_id/license/version/review_status/ai_generated_flag` + `id`。
- `origin` 必须为 `self_authored` 或白名单开放许可；缺失任一字段整包拒绝。
- 禁用词与宣称扫描覆盖英文题面之外的所有展示文案与中文释义。
- 生成 SHA-256 写入 `asset_manifest.vX.json`；音频 sidecar 检查 `ai_generated_flag=true` 与 `explicit_label`。

## 2. 教研抽检（人工，v0.2 起执行）

| 抽检项 | 比例 | 判定 |
|---|---|---|
| 英文自然度与场景真实性 | 20% 随机 + 全部新增题型 | 不符合母语者自然表达则退回重写 |
| 中文释义是否场景义、≤20 字 | 20% | 直译腔或超长退回 |
| CEFR 分级合理性 | 20% | 跨级明显退回 |
| 最小对立对音素区分有效性 | 100% | 区分不清退回 |
| AI 合成音发音与双标识 | 20% 听检 | 错读、漏标退回 |

## 3. 抽检记录

记录在 `content/ORIGINALITY.md` 的审核表（日期、版本、抽检人、样本量、退回数、结论）。当前 v0.1 为 `draft` 状态，**不得作为已人工复核内容对外宣称**。

## 4. 下架与回滚

1. 发现争议内容 → 标记 `review_status=withdrawn`，指针切回上一 manifest（`content_version.ROLLBACK`）。
2. 若已打包进 APK → 紧急版本下架并按 `docs/14_RELEASE_OPS.md` 重发。
3. 记录到 `pm/08_ISSUE_LOG.md` 与 `compliance/pending_checklist.md`。

## 5. 手动扩容规范

用户导入本地自产内容包时：逐条校验元数据与禁用词 → 计算新 manifest → 任一失败整包拒绝且不覆盖 DB-K → 成功则写入独立版本目录，支持一键回退。
