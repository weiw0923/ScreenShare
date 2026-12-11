# 发布流程

## 版本号

唯一来源是仓库根 `version.properties`：

```
versionName=1.2.0        # 语义化版本，tag 必须是 v1.2.0
versionCode=10200        # MAJOR*10000 + MINOR*100 + PATCH，由脚本校验
```

`tools/check-version.sh v1.2.0` 会同时校验 tag 与 versionCode 推导值，不一致直接中止发布。

## 签名

正式签名密钥（**不在仓库里**）：

- keystore：`~/.secrets/screenshare-release.jks`（PKCS12 / RSA 2048 / 25 年）
- 口令与别名：`~/.secrets/screenshare-signing.txt`
- 证书 SHA256：`FC:34:9E:F2:A7:7A:AC:F5:28:CF:73:9B:C4:2D:7F:44:65:EF:B8:3B:1A:62:EF:03:A1:83:D7:41:0A:35:69:A9`

> ⚠️ keystore 丢失 = 永久无法覆盖升级。必须保留离线副本。
> 从 debug 签名迁移到正式签名后，已装用户需**卸载重装**。

本地构建：把 `keystore.properties.example` 复制为 `keystore.properties` 填好路径与口令。
CI 构建：四个 GitHub Secrets（`KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD`）由 `release.yml` 注入，构建后用 `apksigner verify --print-certs` 断言**不是** debug 证书。

## 发版

```bash
# 1) 改版本号
$EDITOR version.properties          # 1.1.0 -> 1.2.0, versionCode 10100 -> 10200
# 2) 提交并打 tag
git commit -am "release: v1.2.0"
git tag v1.2.0 && git push origin main --tags
```

`Release` workflow 自动：校验版本 → 编译 sender 与 tv → 校验签名 → 生成 `latest.json`（含 sha256）→ 创建 GitHub Release 并附 3 个文件。

只想验证构建（不发布）：在 Actions 里手动触发 `Release` 并填 `tag`，产物走 artifact，不会创建 Release。

## 更新清单

客户端拉取（**不要用 api.github.com**，未认证 60 次/小时会 403）：

```
https://github.com/weiw0923/ScreenShare/releases/latest/download/latest.json
```

格式：

```json
{
  "version": "1.2.0",
  "versionCode": 10200,
  "channel": "stable",
  "notes": "",
  "assets": [
    { "name": "ScreenShareTV-v1.2.0.apk", "url": "…", "size": 5424957, "sha256": "…" }
  ],
  "sig": ""
}
```

- `sha256` 必校验；`sig` 预留（RSA-2048 + SHA256withRSA，Android/C# 均自带支持，无需第三方库）
- 资产名约定：**手机端** `ScreenShareAndroid-v<ver>.apk`，**TV 端** `ScreenShareTV-v<ver>.apk`。改名会打断更新器的资产匹配。
