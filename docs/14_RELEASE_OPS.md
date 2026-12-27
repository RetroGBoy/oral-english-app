# 构建、签名、回滚与发布 SOP

## 1. 构建

```bash
cd /workspace/oral-english-app
# 首次构建（WAV 不入库，按构建期合成策略生成）
python3 pipeline/synthesize_kokoro.py --lexicon content/lexicon/chunk_seed_v0.1.json --limit 8 --out content/audio
python3 pipeline/synthesize_kokoro.py --lexicon content/lexicon/chunk_seed_v0.2.json --limit 24 --out content/audio/v0.2
python3 pipeline/build_assets.py --version 0.1 --dry-run
python3 pipeline/build_assets.py --version 0.2 --dry-run   # 生成 manifest 与 SHA-256
python3 pipeline/quality_check.py         # 内容质检
python3 -m pytest -q                      # 契约/引擎/零上传/E2E
cd app/android && gradle assembleDebug testDebugUnitTest
python3 ../../tests/test_apk_assets.py    # APK 资产核验
```

关键机制：`syncCoreContracts` 在 `doFirst` 清空 `generated/assets/core` 再复制 `app/core` 5 份契约，防止 `core/core` 双路径残留。

## 2. 版本与签名（Release 阶段）

- 版本编号融合更新日期与当日迭代序号：`versionName = <base>-yyyyMMdd.<seq>`（如 `1.0.0-20261227.1`），`versionCode = yyyyMMdd * 100 + seq`，按日期与同日迭代严格单调递增。可用 `-PversionBase` / `-PbuildDate` / `-PversionSeq` 固定参数做可复现构建；`BuildConfig.VERSION_DATE` 提供 `yyyy-MM-dd` 展示日期。
- Release 签名密钥放 AndroidKeyStore/受控 keystore，禁止入库；Debug 签名仅内部验证。
- R8/ProGuard 规则必须保留 `AudioHandle` 释放路径与契约解析类；禁止把契约文件打进可写外部目录。

### OTA 发布

1. 构建并签名新 APK，文件名保留版本号（如 `OralEnglish_1.0.0-20261227.1.apk`）。
2. 将 APK 上传到 HTTPS 静态托管目录，并在设置页或构建参数 `-PupdateManifestUrl` / 环境变量 `ORAL_ENGLISH_UPDATE_URL` 配置更新地址。
3. 生成静态清单并随 APK 同目录发布为 `update.json`：

```bash
python3 pipeline/release_update_manifest.py \
  --apk <签名APK路径> --base-url https://<更新域名>/releases/ \
  --notes "本次更新说明" --out update.json
```

4. 清单含 `version_name`、`version_code`、`release_date`、`apk_url`、`sha256`、`size_bytes`、`notes`、`min_version_code`。客户端仅在发现严格更高 `version_code` 时提示升级，下载后依次校验文件大小、SHA-256、包名与签名证书链，校验通过才通过 FileProvider 调起系统安装。
5. 未配置更新地址时应用不发起任何更新网络请求；配置后启动节流检查（24 小时一次），也可在设置页手动检查、取消下载或关闭自动检查。

## 3. 内容版本原子切换与回滚

1. 新版资产写入 `staging/<version>/`，校验全部 SHA-256（`VERIFYING → STAGED`）。
2. 原子替换指针文件（`SWITCHING`）；失败则自动 `ROLLBACK` 到上一 manifest。
3. 用户侧提供「一键回退内容版本」入口；不得静默覆盖 DB-L。

## 4. 发布门禁

详见 `pm/11_RELEASE_PLAN.md` 与 `pm/06_DEFINITION_OF_DONE.md`。任何外部门禁 OPEN 时只能标「内部测试版」，不得标正式版或对外分发。

## 5. 回滚流程

客户端严重缺陷：暂停灰度 → 上一已签名包重发 → 024 小时内复盘并写入 `pm/08_ISSUE_LOG.md`。内容缺陷：指针回退上一 manifest，无需重装 APK。后端缺陷（W5）：关闭同步开关，端侧继续 `LOCAL_ONLY` 完整训练。
