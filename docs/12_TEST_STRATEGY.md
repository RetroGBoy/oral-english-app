# 分层测试策略与门禁

## 1. 分层与自动化范围

| 层 | 工具 | 覆盖 | 门禁 |
|---|---|---|---|
| L0 契约断言 | `validate_contract.py`、`scan_forbidden.py`、`sbom_notice.py` | 字段交集、禁用词、SBOM 一致性 | CI 必过，不可跳过 |
| L1 引擎单测 | pytest（10 文件 / W1 24 项） | DSR、反馈、白名单、能力 θ、版本、年龄门禁、零上传 | CI 必过 |
| L2 JVM 单测 | JUnit（`SyncWhitelistContractTest.kt` 等） | 端侧白名单、状态机、特征计算、DB-L 读写 | Gradle `testDebugUnitTest` 必过 |
| L3 E2E 离线闭环 | `test_e2e_offline_loop.py` + APK 资产断言 | 无网完成会话契约路径、assets/core 完整 | CI 必过 |
| L4 真机验收 | 人工 + 抓包 + 性能采样 | 飞行模式、录音、播放、内存/P95/电量/容量 | M-1 外部门禁 |
| L5 合规与测量 | 法务 + 心理测量 | 29 项 M0、信度/效度/DIF、情绪安全 | M0 外部门禁 |

## 2. 命令清单

```bash
python3 app/core/scripts/validate_contract.py
python3 app/core/scripts/sbom_notice.py
python3 app/core/scripts/scan_forbidden.py
python3 pipeline/build_assets.py --dry-run
python3 pipeline/quality_check.py
python3 -m pytest -q
cd app/android && gradle assembleDebug testDebugUnitTest
python3 tests/test_apk_assets.py
```

## 3. 回归红线

任何修改不得使以下项退化：零上传交集为空、DB-U 恰好 8 字段、禁 ASR 裸分、T3 周 ≤2、附带效果层可关、未成年人无分享、manifest SHA-256 全匹配、状态机无非法跃迁。

## 4. 缺陷分级

P0（硬约束破坏或核心旅程不可用，阻断发布）；P1（主要功能降级）；P2（体验与增强）；P3（后续）。P0 必须当日修复并补回归断言。
