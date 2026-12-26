# SRS-02 · 内容浏览与沉浸式释义（具体需求）

| ID | 输入 | 处理 | 输出 | 异常 | 验收 |
|---|---|---|---|---|---|
| SRS02-1 | DB-K 内容列表 | 按 `domain` 与 `cefr_ref` 过滤；默认视图只绑定 `en`、场景文本/图和 `audio_asset_id` | 内容卡列表 | manifest 校验失败 | 拒绝加载并提示回滚（TC-CT-08） |
| SRS02-2 | 点「查看中文释义」 | `showGloss = !showGloss`；true 时渲染 `zh_tap_only` | 中文释义展开/收起 | — | 默认态无中文文本节点；收起后消失（TC-CT-01/02） |
| SRS02-3 | 点「播放示范音」 | 从 assets 读取 `<asset_id>.wav` 并用 MediaPlayer 播放 | 音频 + 「AI 合成示范音」标签 | 文件缺失/校验失败 | 显示 E-2001，不崩溃 |
| SRS02-4 | 点「溯源详情」 | 展示 `origin/source_id/license/version/review_status/ai_generated_flag`；音频另展示 `model_id/license_id/voice_profile_id` | 溯源面板 | 字段缺失 | 内容不得入库（TC-CT-05/10） |
| SRS02-5 | 导入自产内容包 | 逐条校验 7 项元数据 + 禁用词 + SHA-256 | 写入独立版本目录 | 任一条失败 | 整包拒绝，不覆盖 DB-K（TC-CT-05） |
| SRS02-6 | 内容版本切换 | 双目录 + 原子指针切换 | 新 manifest 生效 | 哈希失败 | 自动回到上一 manifest |

硬约束：`zh_tap_only` 字段名语义即「仅点选可见」；任何默认卡片布局不得绑定该字段。
