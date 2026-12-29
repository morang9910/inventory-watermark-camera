#!/usr/bin/env bash
set -e

# 若本机存在轻量本地工具链（~/.local/android-dev）则自动优先加入 PATH，否则沿用系统环境
if [ -d "$HOME/.local/android-dev" ]; then
  export JAVA_HOME="${JAVA_HOME:-$HOME/.local/android-dev/jdk-17/Contents/Home}"
  export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/android-dev/android-sdk}"
  export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"
  export PATH="$JAVA_HOME/bin:$HOME/.local/android-dev/gradle-8.11.1/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
fi

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$PROJECT_DIR"

# 自动适配本机代理（使用 HTTP/HTTPS 代理并排除 localhost，避免影响 Gradle Daemon 通信）
GRADLE_PROXY_OPTS=()
RAW_PROXY="${HTTPS_PROXY:-${https_proxy:-${HTTP_PROXY:-${http_proxy:-${ALL_PROXY:-${all_proxy:-}}}}}}"
if [ -n "$RAW_PROXY" ]; then
  HOSTPORT="${RAW_PROXY#*://}"
  HOSTPORT="${HOSTPORT%%/*}"
  PHOST="${HOSTPORT%:*}"
  PPORT="${HOSTPORT#*:}"
  if [ -n "$PHOST" ] && [ -n "$PPORT" ] && [ "$PHOST" != "$PPORT" ]; then
    GRADLE_PROXY_OPTS+=(
      "-Dhttp.proxyHost=$PHOST"
      "-Dhttp.proxyPort=$PPORT"
      "-Dhttps.proxyHost=$PHOST"
      "-Dhttps.proxyPort=$PPORT"
      "-Dhttp.nonProxyHosts=localhost|127.0.0.1|::1"
      "-Dhttps.nonProxyHosts=localhost|127.0.0.1|::1"
    )
  fi
fi

echo "==> 1/3 正在本地运行单元测试并编译 R8 瘦身终版 APK..."
env -u HTTP_PROXY -u HTTPS_PROXY -u http_proxy -u https_proxy -u ALL_PROXY -u all_proxy \
  gradle "${GRADLE_PROXY_OPTS[@]}" testDebugUnitTest testReleaseUnitTest assembleRelease

APK_PATH="$PROJECT_DIR/app/build/outputs/apk/release/app-release.apk"
echo "==> APK 编译成功：$APK_PATH"

echo "==> 2/3 检查已连接的 Android 设备..."
SERIAL=$(adb devices | awk 'NR>1 && $2=="device" {print $1; exit}')
if [ -z "$SERIAL" ]; then
  echo "⚠️  暂未检测到已连接的 Android 设备。"
  echo "   连接方式 A（数据线）：手机开启【开发人员选项 -> USB 调试】后插上数据线并允许授权。"
  echo "   连接方式 B（无线调试）：开启【无线调试】，在电脑执行 adb pair / adb connect 后再运行本脚本。"
  exit 0
fi

echo "==> 3/3 正在覆盖安装到设备 ($SERIAL) 并启动 App..."
adb -s "$SERIAL" install -r "$APK_PATH"
adb -s "$SERIAL" shell am start -n com.inventory.watermarkcamera/.MainActivity >/dev/null 2>&1 || true
echo "✅ 安装完成，已启动「盘点水印相机」！"
