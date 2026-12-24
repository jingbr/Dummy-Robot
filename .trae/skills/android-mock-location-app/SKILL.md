---
name: "android-mock-location-app"
description: "Scaffolds and builds an Android mock-location APK (Gradle+Kotlin, TestProvider injection) and compiles it here or on-phone via AndroidIDE/Termux/GitHub Actions. Invoke when user asks for a fake-GPS app or phone-side/CI APK build."
---

# Android 模拟定位 APP 生成与编译

生成可手动输入经纬度的 Android 模拟定位 APP，并能在电脑、CI 或手机端编译出可安装的 APK。

## 工程结构与要点
- `MockLocationService.kt`：前台 Service + HandlerThread 每秒注入 gps/network 两个 TestProvider
- `MainActivity.kt`：输入经纬度/坐标系/快捷城市，AppOpsManager 校验模拟位置授权
- `CoordTransform.kt`：BD09/GCJ02 -> WGS84
- `scripts/build-termux.sh`、`.github/workflows/build-apk.yml`：手机端/云端编译

关键坑：
1. `addTestProvider` 在 SDK 34 只有 10 参数签名（provider + 7 个 boolean + 2 个 int）。
2. Android 14+ Manifest 加 `FOREGROUND_SERVICE_LOCATION`，service 加 `foregroundServiceType="location"`。
3. `startForegroundService` 仅 API 26+，低版本用 `startService`。
4. zip 必须包含 `gradlew` 与 `gradle-wrapper.jar`，排除 `.gradle/`、`build/`、`local.properties`。
5. 沙箱代理下 Gradle 需 `GRADLE_OPTS="-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=<port> ..."`。
6. 编译产物 `app-debug.apk` 需 `apksigner verify` 确认 v2 签名。

## 编译与交付
- 服务端编译：`./gradlew assembleDebug --no-daemon`，复制到 `/workspace/MockLocationApp-debug.apk`
- 手机端：AndroidIDE 打开工程 / Termux 跑 `scripts/build-termux.sh` / GitHub Actions artifact
- 交付：APK 直接安装；使用前需在开发者选项把 APP 设为模拟位置应用；仅用于测试等合法用途
