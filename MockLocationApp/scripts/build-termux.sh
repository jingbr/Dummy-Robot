#!/data/data/com.termux/files/usr/bin/bash
# 在手机 Termux 中直接编译本工程（无需电脑）
# 用法：把工程目录放到手机后，在 Termux 里执行：
#   bash scripts/build-termux.sh
# 首次运行会下载 JDK、Gradle、Android SDK，需要较长时间和约 1GB 空间。

set -e

echo "== 1/5 安装依赖 =="
pkg update -y >/dev/null 2>&1 || true
pkg install -y openjdk-17 gradle aapt2 apksigner curl unzip

export JAVA_HOME="$PREFIX"
export ANDROID_HOME="$HOME/android-sdk"
export PATH="$PREFIX/bin:$PATH"

echo "== 2/5 安装 Android SDK 命令行工具 =="
if [ ! -d "$ANDROID_HOME/cmdline-tools/latest" ]; then
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  cd /tmp
  curl -LO https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
  unzip -q -o commandlinetools-linux-11076708_latest.zip -d "$ANDROID_HOME/cmdline-tools"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi

echo "== 3/5 安装 platform android-34 与 build-tools 34.0.0 =="
yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$ANDROID_HOME" --licenses >/dev/null 2>&1 || true
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$ANDROID_HOME" \
  "platforms;android-34" "build-tools;34.0.0"

echo "== 4/5 配置 SDK 与 arm64 aapt2 =="
cd "$(dirname "$0")/.."
echo "sdk.dir=$ANDROID_HOME" > local.properties
# AGP 默认从 Maven 下载 x86_64 的 aapt2，手机是 arm64，改用 Termux 原生 aapt2
if ! grep -q "android.aapt2FromMavenOverride" gradle.properties; then
  echo "android.aapt2FromMavenOverride=$PREFIX/bin/aapt2" >> gradle.properties
fi

echo "== 5/5 开始编译 =="
chmod +x gradlew
./gradlew assembleDebug --no-daemon

APK="$PWD/app/build/outputs/apk/debug/app-debug.apk"
echo ""
echo "编译完成! APK 路径: $APK"
echo "安装到本机: adb install -r \"$APK\" （或直接用文件管理器打开安装）"
