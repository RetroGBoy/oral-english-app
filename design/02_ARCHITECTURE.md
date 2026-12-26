# 系统分层架构与数据边界

```mermaid
flowchart TB
    subgraph Device["用户设备（Android，离线可完整运行）"]
        UI["Compose UI\nToday / Learn / Session / Assessment / Progress / Settings"]
        VM["SessionViewModel · 状态机驱动"]
        AUDIO["AudioCapture 16kHz mono\nAudioHandle（仅内存，不可序列化）"]
        FEAT["SignalFeatures · 本机特征比对\n（W3: sherpa-onnx + ORT Mobile）"]
        FB["FeedbackComposer · E0–E4 / T1–T3\nT3 周预算 ≤2 · 证据绑定"]
        DBL[("DB-L 加密 SQLite\n唯一事实源")]
        ASSETS[("DB-K 随包内容与双标识音频\nasset_manifest SHA-256")]
        SYNC["SyncWhitelist · 恰好 8 字段\n本地队列 / 白名单预览"]
    end
    subgraph Cloud["云端（W5 实现，默认关闭）"]
        DBU[("DB-U 8 字段最小快照\naccount_id_hash · 小时桶")]
    end

    UI --> VM --> AUDIO --> FEAT --> FB
    FEAT -->|仅分档与证据 ID| DBL
    FB --> DBL
    ASSETS --> UI
    ASSETS --> FEAT
    DBL --> SYNC
    SYNC -.->|仅主动开启同步| DBU
    AUDIO -.->|X 禁止上传| DBU
    FEAT -.->|X 禁止上传 mfcc/转写/逐题| DBU
```

## 边界断言

- `on_device_only_fields ∩ db_u_whitelist = ∅`（CI 断言 1）。
- DB-U 载荷键集合恰好 8 字段（CI 断言 2）。
- `AudioHandle` 无 Parcelable/Serializable、无文件写入、无网络客户端（CI 断言 3 + JVM 单测）。
- 规格与资产层 `app/core`、`content`、`pipeline`、`models`、`compliance` 双端共用；`app/android` 与后续 `app/ios` 原生工程不共用。
