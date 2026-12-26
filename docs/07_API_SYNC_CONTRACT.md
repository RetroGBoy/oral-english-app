# 同步接口契约（W5 实现目标，W2 仅本地预览）

## 1. 原则

DB-L 是唯一事实源。同步是**单向最小快照上传 + 显式冲突处理**，绝不是设备全量备份。云端不得以旧快照静默覆盖 DB-L。

## 2. 载荷 schema（`app/core/schema/db_u_sync.json`）

```json
{
  "snapshot_seq": 1,
  "account_id_hash": "sha256(signed_pairing_token)",
  "level_band": "A2",
  "level_uncertainty": 0.28,
  "dimension_vector": {"fluency": 0.4, "intelligibility": 0.5, "transfer": 0.3},
  "mastery_progress": {"reviewed_items": 12, "due_items": 3},
  "engagement_summary": {"active_days": 4, "voluntary_extra": 2},
  "created_at_bucket": "2026-12-26T15"
}
```

服务端校验：`additionalProperties: false`，键集合必须**恰好**等于上述 8 字段；任何含 `audio_*`/`asr_*`/`voiceprint`/逐题字段的请求一律 400 拒绝并记录审计。

## 3. 状态机与冲突

`LOCAL_ONLY → QUEUED → IN_FLIGHT → ACKED`；网络失败回 `QUEUED`；收到更旧快照进 `CONFLICT`（按 `snapshot_seq` + 设备优先级 + 用户显式确认处理）；同意撤回或账号删除进 `REVOKED` 并级联删除该 `account_id_hash` 的全部云快照。

## 4. 错误码

| 码 | 含义 | 端侧处置 |
|---|---|---|
| 40001 | 非白名单字段 | 阻断同步并告警；不重试 |
| 40101 | 配对令牌失效 | 暂停同步，提示重新配对；本地训练不受影响 |
| 40901 | 快照冲突 | 进入 CONFLICT，向用户展示差异，不覆盖 DB-L |
| 41001 | 同意已撤回 | 进入 REVOKED，清队列本地快照 |

## 5. 身份与时间戳

- `account_id_hash` 由签名配对令牌派生，禁止传输明文设备标识。
- 时间戳粗化到小时桶；禁止毫秒级逐题时间戳出端。
- 未登录时 `sync_queue` 为空，客户端不发起任何同步请求。
