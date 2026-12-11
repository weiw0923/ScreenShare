# Changelog

## [1.1.2] — 2026-12-11

### Fixed
- TV 端补上启动器宽幅横幅图（`android:banner` + `ss_banner.png`），之前在 Android TV
  启动器里横幅位缺失，只能回退显示方形图标

### Assets
- `ScreenShareAndroid-v1.1.2.apk`
- `ScreenShareTV-v1.1.2.apk`
- `latest.json`

## [1.1.1] — 2026-12-11

**破坏性变更（安装层面）**：改用正式签名密钥发布。debug 签名的旧版本无法覆盖升级，
必须**先卸载再安装**。此后所有版本使用同一把正式密钥，可正常覆盖升级。

### Changed
- 发布链路工程化：GitHub Actions 自动出包、校验签名、生成 `latest.json`（含 sha256）
- `version.properties` 成为唯一版本源，tag 与 `versionCode` 由 `tools/check-version.sh` 强制校验

### Fixed
- TV 端更新器改为读取静态清单
  `https://github.com/weiw0923/ScreenShare/releases/latest/download/latest.json`，
  不再调用 `api.github.com`（未认证 60 次/小时限流会 403）
- 更新器改用 JSON 解析（原为正则抠字符串，资产名一改就静默失效）
- 下载后校验 manifest 中的 sha256，不匹配即丢弃本次更新

### Assets
- `ScreenShareAndroid-v1.1.1.apk`
- `ScreenShareTV-v1.1.1.apk`
- `latest.json`

## [1.1.0] — 2026-11-01

首个正式 Release（debug 签名）：DLNA 推送、屏幕镜像（带声音）、URL 直推、±30s、直播断连恢复。
