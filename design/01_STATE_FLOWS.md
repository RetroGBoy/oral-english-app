# 核心状态机与流程图（与 `app/core/spec/state_machine.json` 一致）

## 1. 会话状态机

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> PREPARE: start_task
    PREPARE --> CAPTURE: ready / prep_seconds=0
    CAPTURE --> ON_DEVICE_EVAL: audio_handle_in_memory
    CAPTURE --> ABORTED: incoming_call_or_consent_revoked
    ON_DEVICE_EVAL --> FEEDBACK: eval_ok
    ON_DEVICE_EVAL --> DEGRADED: eval_failed_or_low_battery
    FEEDBACK --> REPAIR_RETRY: user_repair
    REPAIR_RETRY --> FEEDBACK: repaired_eval
    FEEDBACK --> SUMMARY: complete
    DEGRADED --> SUMMARY: self_compare_complete
    ABORTED --> [*]
    SUMMARY --> [*]
```

不变量：每个终态释放 `AudioHandle`；任何跃迁不序列化 `audio_handle/mfcc/asr_transcript/item_level_sequence`；DEGRADED 只做自评 + 原音对比，永不算云回退。

## 2. 同步状态机

```mermaid
stateDiagram-v2
    [*] --> LOCAL_ONLY
    LOCAL_ONLY --> QUEUED: whitelist_validated
    QUEUED --> IN_FLIGHT: network_ok_and_consent
    IN_FLIGHT --> ACKED: server_ack
    IN_FLIGHT --> QUEUED: network_error
    ACKED --> CONFLICT: older_snapshot_received
    LOCAL_ONLY --> REVOKED: consent_revoked
    QUEUED --> REVOKED: consent_revoked
    IN_FLIGHT --> REVOKED: consent_revoked
    ACKED --> REVOKED: account_deleted
```

## 3. 内容版本原子切换

```mermaid
stateDiagram-v2
    [*] --> ACTIVE
    ACTIVE --> VERIFYING: new_manifest
    VERIFYING --> STAGED: sha256_all_ok
    VERIFYING --> ROLLBACK: hash_mismatch
    STAGED --> SWITCHING: atomic_pointer_swap
    SWITCHING --> ACTIVE: swap_ok
    SWITCHING --> ROLLBACK: integrity_failure
    ROLLBACK --> ACTIVE: previous_manifest_restored
```

## 4. 年龄门禁

```mermaid
stateDiagram-v2
    [*] --> UNKNOWN
    UNKNOWN --> ADULT: age>=18
    UNKNOWN --> MINOR: 14<=age<18
    UNKNOWN --> CHILD_SENSITIVE: age<14
    MINOR --> CHILD_SENSITIVE: birthday_update
```

MINOR / CHILD_SENSITIVE 永久关闭原声分享与陌生人社交；MINOR 语气上限 T1。
