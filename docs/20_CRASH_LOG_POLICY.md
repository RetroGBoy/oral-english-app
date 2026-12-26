# 崩溃与日志脱敏规范

## 1. 允许记录

- 错误码（`docs/17_ERROR_CODES.md`）、模块名、异常类型名、调用栈哈希、耗时区间、应用版本、系统大版本、是否飞行模式。
- 聚合计数（如某错误码 24 小时出现次数）。

## 2. 禁止记录（硬红线）

`audio_bytes`、`audio_path`、`AudioHandle` 内容、`mfcc/log_mel/pitch_track`、`asr_transcript`、`user_utterance`、`voiceprint`、逐题序列、中文释义点选明细、`local_user_id` 明文、`account_id_hash` 与设备标识关联日志、完整堆栈中的用户文件路径。

## 3. 实现约束（W2/W5）

- `AudioHandle` 无 `toString()` 内容输出；日志中只出现 `AudioHandle@<hashCode>` 或 `released=true`。
- 日志上报默认关闭；仅在用户明确同意且进入发布阶段（W5）后启用脱敏异常上报，不含音频与逐题字段。
- CI 静态扫描 `Log.d/Log.e/printStackTrace` 调用参数不得引用禁出端字段名。

## 4. 留存与删除

本机日志滚动 7 天自动清理；云端崩溃聚合按错误码留存 90 天，不含可识别个人字段；用户撤回同意后停止上报并删除关联聚合。
