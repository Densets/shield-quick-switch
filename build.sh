#!/usr/bin/env bash
set -euo pipefail

# Build & sign Quick Switch (com.netflix.ninja) without Android Studio.
# Requires: javac, apktool, keytool, jarsigner, curl, unzip, zip

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
TOOLS_DIR="${ANDROID_TOOLS_DIR:-/tmp/android-build-tools}"
BUILD_DIR="${SCRIPT_DIR}/build"
KEYSTORE="${KEYSTORE_PATH:-${SCRIPT_DIR}/quick-switch.keystore}"
VERSION_NAME="${VERSION_NAME:-99.1.0-remap}"
OUT_APK="${BUILD_DIR}/QuickSwitch.apk"

mkdir -p "${TOOLS_DIR}" "${BUILD_DIR}/classes" "${BUILD_DIR}/dex" "${BUILD_DIR}/apk-src"

if [[ ! -f "${TOOLS_DIR}/r8.jar" ]]; then
  echo "Downloading Google R8 (D8)..."
  curl -fsSL "https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar" -o "${TOOLS_DIR}/r8.jar"
fi

if [[ ! -f "${TOOLS_DIR}/android.jar" ]]; then
  echo "Downloading Android API 30 android.jar..."
  curl -fsSL "https://dl.google.com/android/repository/platform-30_r03.zip" -o "${TOOLS_DIR}/platform-30.zip"
  unzip -jo "${TOOLS_DIR}/platform-30.zip" "*/android.jar" -d "${TOOLS_DIR}/"
  rm -f "${TOOLS_DIR}/platform-30.zip"
fi

echo "1) Compiling Java sources..."
rm -rf "${BUILD_DIR}/classes"/* "${BUILD_DIR}/dex"/* "${BUILD_DIR}/apk-src"/*
javac --release 8 \
  -cp "${TOOLS_DIR}/android.jar" \
  -d "${BUILD_DIR}/classes" \
  "${SCRIPT_DIR}"/src/com/netflix/ninja/*.java

echo "2) Converting bytecode to DEX via D8..."
java -cp "${TOOLS_DIR}/r8.jar" com.android.tools.r8.D8 \
  --min-api 26 \
  --lib "${TOOLS_DIR}/android.jar" \
  --output "${BUILD_DIR}/dex" \
  "${BUILD_DIR}"/classes/com/netflix/ninja/*.class

echo "3) Preparing apktool project..."
cp "${SCRIPT_DIR}/AndroidManifest.xml" "${BUILD_DIR}/apk-src/AndroidManifest.xml"
cp -R "${SCRIPT_DIR}/res" "${BUILD_DIR}/apk-src/res"
cat > "${BUILD_DIR}/apk-src/apktool.yml" <<EOF
version: 3.0.3
apkFileName: quick-switch-unsigned.apk
usesFramework:
  ids:
  - 1
sdkInfo:
  minSdkVersion: 26
  targetSdkVersion: 28
versionInfo:
  versionCode: 999999999
  versionName: ${VERSION_NAME}
resourcesInfo:
  packageId: 127
doNotCompress:
- arsc
- dex
- png
EOF

echo "4) Building resource APK via apktool..."
apktool b "${BUILD_DIR}/apk-src" -o "${BUILD_DIR}/quick-switch-unsigned.apk"

echo "5) Injecting classes.dex into APK (uncompressed)..."
(cd "${BUILD_DIR}/dex" && zip -q -0 "${BUILD_DIR}/quick-switch-unsigned.apk" classes.dex)

if [[ ! -f "${KEYSTORE}" ]]; then
  echo "Generating signing keystore (${KEYSTORE})..."
  keytool -genkeypair -v \
    -keystore "${KEYSTORE}" \
    -storepass quickswitch \
    -keypass quickswitch \
    -alias remap \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Quick Switch, O=ShieldQuickSwitch, C=SE"
fi

echo "6) Signing APK..."
cp "${BUILD_DIR}/quick-switch-unsigned.apk" "${OUT_APK}"
jarsigner -sigalg SHA256withRSA -digestalg SHA-256 \
  -keystore "${KEYSTORE}" \
  -storepass quickswitch \
  -keypass quickswitch \
  "${OUT_APK}" remap

echo "Built and signed: ${OUT_APK}"
ls -lh "${OUT_APK}"
