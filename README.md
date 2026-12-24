# 移点（PinShift）

<p align="center">
  <img src="./docs/pinshift-logo.svg" height="112" alt="移点图标" />
</p>

<p align="center">
  Android 8.0+ 无需 Root 的模拟位置与定位诊断工具
</p>

<p align="center">
  中文 ·
  <a href="./README_EN.md">English</a>
</p>

<p align="center">
  <a href="https://github.com/HawkonS/PinShift/actions/workflows/build.yml"><img src="https://github.com/HawkonS/PinShift/actions/workflows/build.yml/badge.svg" alt="Build Check" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-1F8DD6.svg" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.1.20-1F8DD6.svg" alt="Kotlin" />
  <img src="https://img.shields.io/badge/license-AGPL--3.0--only-1F8DD6.svg" alt="License: AGPL-3.0-only" />
</p>

## 简介

移点（PinShift）是一款原生 Android 模拟位置工具，面向开发、测试、学习和获得授权的场景。应用使用 Kotlin 与 Jetpack Compose 实现，无需 Root，不提供公共地图密钥，也不运营业务服务器。本仓库是为移点 2.0 全新建立的仓库；1.0 版本已下架，如需获取旧版，请通过 [pinshift@mail.hawkon.tech](mailto:pinshift@mail.hawkon.tech) 联系维护者。

## 功能

- 地图选点、地点搜索、逆地理编码及 BD09 / WGS-84 坐标输入；可在百度地图与离线坐标模式间切换。
- 通过 GPS、NETWORK 与 Android 12+ FUSED 测试 Provider 模拟定位；前台服务保持运行，通知栏可停止。
- 悬浮摇杆支持速度档位与方向锁定，开始模拟前提供 3-2-1 倒计时。
- 位置历史只记录实际开始模拟过的位置，搜索历史记录搜索关键词；均仅保存在本机，支持收藏置顶、保留策略、单条删除与随机偏移。
- 定位诊断、权限检查、应用内使用说明，以及速度、海拔、偏移、主题和浮窗透明度设置。
- 设置内可检查 GitHub 最新正式版，查看更新说明，下载并校验签名后调用系统安装器。

## 快速开始

1. 安装 Android 8.0+ 的 APK（可由工程构建，或在 Releases 发布后下载）。首次启动时阅读并同意《用户协议》。
2. 在系统开发者选项中将“选择模拟位置信息应用”设为“移点”，并授予精确位置、悬浮窗（按需）和通知权限。
3. 选择位置：在百度地图页填写自己的 AK 后搜索或点选，或切换到「坐标模式」输入坐标、从历史选择。
4. 选中地点后点击蓝色播放按钮开始模拟；可在主界面、悬浮面板或通知栏停止。

百度地图 AK 需在[百度地图开放平台](https://lbsyun.baidu.com/)创建 Android SDK 应用后自行申请；包名与签名 SHA1 可在应用的地图设置中查看。应用不附带 AK，未配置时仍可使用坐标模式。

## 开发

需要 JDK 17、Android SDK Platform 35 与 Build Tools 35。通过 `ANDROID_HOME` 或未纳入版本控制的 `local.properties` 指定 Android SDK。

```bash
export JAVA_HOME=/path/to/jdk17
./gradlew --no-daemon --no-configuration-cache :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

Debug APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。模块与实现见[架构说明](./docs/ARCHITECTURE.md)，签名与发布步骤见[发布指南](./docs/RELEASING.md)。

## 安全说明

- 位置、搜索与设置仅保存在应用私有目录，系统备份已关闭。
- 模拟位置来自 Android 测试 Provider，不依赖 Root、无障碍服务或 Shizuku。
- 百度地图 SDK 仅在同意协议并填写 AK 后初始化；地图相关请求受百度地图开放平台条款与隐私政策约束。
- 第三方应用仍可能识别或拒绝模拟位置；请仅在拥有或获授权的设备与环境中使用。

## 参与贡献

欢迎通过 Issue 和 Pull Request 参与；开发、提交与校验约定见 [CONTRIBUTING.md](./CONTRIBUTING.md)。请勿提交 `keystore.properties`、签名文件、`local.properties`、APK 或地图 AK。

## 许可

本项目依据 [GNU Affero General Public License v3.0 only](./LICENSE)（`AGPL-3.0-only`）发布。

百度地图 Android SDK 等第三方组件适用各自许可或服务条款；详见[第三方组件声明](./docs/THIRD_PARTY_NOTICES.md)。
