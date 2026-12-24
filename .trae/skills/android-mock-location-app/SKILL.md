---
name: "android-mock-location-app"
description: "Scaffolds and builds an Android mock-location APK (Gradle+Kotlin, TestProvider injection) and compiles it here or on-phone via AndroidIDE/Termux/GitHub Actions. Invoke when user asks for a fake-GPS app or phone-side/CI APK build."
---

# Android 模拟定位 APP 生成与编译

生成一个可手动输入经纬度的 Android 模拟定位 APP，并能在电脑、CI 或手机端编译出可直接安装的 APK。

## 一、工程结构

```
MockLocationApp/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradlew + gradle/wrapper/{gradle-wrapper.jar, gradle-wrapper.properties}   # 缺 jar 无法在 Android Studio 打开
├── app/build.gradle.kts            # AGP 8.5.2 + Kotlin 1.9.24, compileSdk 34, minSdk 24
├── app/src/main/AndroidManifest.xml
├── app/src/main/java/.../
│   ├── MainActivity.kt             # 输入经纬度/坐标系/快捷城市，AppOps 校验模拟位置授权
│   ├── MockLocationService.kt      # 前台 Service，双 provider 注入模拟位置
│   └── CoordTransform.kt           # BD09/GCJ02 -> WGS84
├── scripts/build-termux.sh         # 手机 Termux 一键编译
└── .github/workflows/build-apk.yml # GitHub Actions 云端编译，手机浏览器下载 APK
```

## 二、核心实现要点（踩过的坑）

1. **`addTestProvider` 只能传 7 个 boolean**（SDK 34）：
   `addTestProvider(provider, false, false, false, false, true, true, true, 1, 1)`
   多传一个 boolean 会编译失败（10 参数签名）。
2. **GPS 与 NETWORK 两个 provider 都要注册**，否则部分 APP 读到的还是真实位置。
3. **前台 Service + HandlerThread 每秒推送**：`setTestProviderLocation` 需持续调用；`Location` 必须设置 `time`、`elapsedRealtimeNanos`，并伪造 `extras.putInt("satellites", 7)`。
4. **坐标转换**：系统 LocationManager 用 WGS84；把 BD09(百度)/GCJ02(高德) 转 WGS84 再注入，否则地图显示偏移几百米。
5. **Android 14+**：Manifest 声明 `FOREGROUND_SERVICE_LOCATION`，service 加 `android:foregroundServiceType="location"`；`startForegroundService` 仅 API 26+ 可用，低版本用 `startService`。
6. **授权校验**：用 `AppOpsManager.OPSTR_MOCK_LOCATION` 检查是否已设为模拟位置应用，未授权时引导打开 `Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS`。
7. **Manifest 主题**用 `@style/Theme.Material3.DayNight.NoActionBar`（需 material 依赖）。

## 三、编译方案

### 1) 开发机 / CI 命令行（本技能已验证）
```bash
# 需要 JDK 17、Gradle、Android SDK
export JAVA_HOME=<jdk17>
export ANDROID_HOME=$HOME/android-sdk   # 没有则下载 cmdline-tools 后：
# sdkmanager "platforms;android-34" "build-tools;34.0.0" "platform-tools"
cd MockLocationApp && ./gradlew assembleDebug --no-daemon
# 产物：app/build/outputs/apk/debug/app-debug.apk
```
- 沙箱有 HTTP 代理时，Gradle 需显式传 JVM 代理参数：
  `GRADLE_OPTS="-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=<port> -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=<port>"`
- 验收：`aapt2 dump badging app-debug.apk`、`apksigner verify --verbose app-debug.apk`（v2 签名即可安装）。

### 2) 手机端 AndroidIDE（推荐，无需电脑）
1. 安装 AndroidIDE（androidide.app / GitHub Releases），Android 8+ arm64。
2. 把 `MockLocationApp.zip` 解压到手机存储。
3. AndroidIDE 打开目录 → 首次会自动下载 JDK/SDK/Gradle → 点 Build → 生成 APK 并安装。

### 3) 手机端 Termux
```bash
pkg install -y openjdk-17 gradle aapt2 apksigner curl unzip
# 下载 Android SDK cmdline-tools + platforms;android-34 + build-tools;34.0.0
# 关键：AGP 自带 aapt2 是 x86_64，在 gradle.properties 加：
# android.aapt2FromMavenOverride=$PREFIX/bin/aapt2
bash scripts/build-termux.sh
```

### 4) GitHub Actions 云端编译（手机只用浏览器）
- 把工程推到 GitHub，`.github/workflows/build-apk.yml` 自动 `assembleDebug`。
- 在 GitHub App / 网页的 Actions 页面下载 artifact `MockLocationApp-debug-apk`。

> Android Studio 是 PC 端 IDE（Windows/macOS/Linux），**不能安装在安卓手机上**；官网下载：https://developer.android.com/studio 。手机端请用 AndroidIDE / Termux / 云编译方案。

## 四、APK 使用步骤
1. 安装 APK，打开「设置 → 关于手机」连点版本号开启开发者选项。
2. 「开发者选项 → 选择模拟位置信息应用」→ 选「模拟定位」。
3. 打开 APP 授予定位权限，选择坐标系（BD09/GCJ02/WGS84），输入经纬度或点快捷城市。
4. 点「开启模拟定位」，状态栏出现前台通知即生效；点「关闭模拟定位」恢复正常。

## 五、交付检查清单
- [ ] `app-debug.apk` 存在且 `apksigner verify` 通过
- [ ] zip 包含 `gradlew` 与 `gradle-wrapper.jar`，不含 `.gradle/`、`build/`、`local.properties`
- [ ] 向用户说明：仅用于测试等合法场景，且必须先在开发者选项中授权
