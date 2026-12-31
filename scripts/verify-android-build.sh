#!/usr/bin/env bash
set -euo pipefail

MODE="${1:-all}"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"

check_cmd() {
  local name="$1"
  if ! command -v "$name" >/dev/null 2>&1; then
    echo "ERROR: Required command '$name' not found in PATH." >&2
    exit 1
  fi
}

check_prebuild() {
  echo "[verify] Checking toolchain..."
  check_cmd node
  check_cmd npm
  check_cmd java

  echo "  node: $(node --version)"
  echo "  npm:  $(npm --version)"
  echo "  java: $(java -version 2>&1 | head -n 1)"

  echo "[verify] Checking project structure (native Android Kotlin/Compose + Gradle)..."
  test -f "./gradlew" || { echo "ERROR: ./gradlew is missing." >&2; exit 1; }
  test -x "./gradlew" || { echo "ERROR: ./gradlew is not executable (run: chmod +x ./gradlew)." >&2; exit 1; }
  test -f "gradle/wrapper/gradle-wrapper.jar" || { echo "ERROR: gradle/wrapper/gradle-wrapper.jar is missing." >&2; exit 1; }
  test -f "gradle/wrapper/gradle-wrapper.properties" || { echo "ERROR: gradle/wrapper/gradle-wrapper.properties is missing." >&2; exit 1; }
  test -f "app/build.gradle.kts" || { echo "ERROR: app/build.gradle.kts is missing." >&2; exit 1; }
  test -f "app/src/main/AndroidManifest.xml" || { echo "ERROR: app/src/main/AndroidManifest.xml is missing." >&2; exit 1; }

  echo "[verify] Checking debug signing keystore..."
  if [ ! -f "debug.keystore" ]; then
    echo "ERROR: debug.keystore is missing (decode from debug.keystore.base64 first)." >&2
    exit 1
  fi

  echo "[verify] Checking Android SDK..."
  if [ -z "$SDK_DIR" ] || [ ! -d "$SDK_DIR" ]; then
    echo "ERROR: ANDROID_HOME / ANDROID_SDK_ROOT is not set or does not exist: '$SDK_DIR'" >&2
    exit 1
  fi
  test -d "${SDK_DIR}/platforms/android-37.0" || {
    echo "ERROR: Missing SDK platform '${SDK_DIR}/platforms/android-37.0' (install via: sdkmanager \"platforms;android-37.0\")." >&2
    exit 1
  }
  test -d "${SDK_DIR}/platform-tools" || {
    echo "ERROR: Missing SDK component '${SDK_DIR}/platform-tools'." >&2
    exit 1
  }

  echo "[verify] Checking Google Services config..."
  if [ -f "app/google-services.json" ]; then
    echo "  app/google-services.json: present"
  else
    echo "  WARNING: app/google-services.json not found (googleServices.missing.passthrough=true will warn)."
  fi

  echo "[verify] Pre-build checks PASSED."
}

check_postbuild() {
  echo "[verify] Checking debug APK output..."
  if [ ! -f "$APK_PATH" ]; then
    echo "ERROR: APK was not generated at ${APK_PATH}" >&2
    exit 1
  fi
  if [ ! -s "$APK_PATH" ]; then
    echo "ERROR: APK at ${APK_PATH} is empty (0 bytes)." >&2
    exit 1
  fi
  echo "  APK OK: ${APK_PATH} ($(du -h "$APK_PATH" | cut -f1))"
  echo "[verify] Post-build checks PASSED."
}

case "$MODE" in
  prebuild) check_prebuild ;;
  postbuild) check_postbuild ;;
  all)
    check_prebuild
    check_postbuild
    ;;
  *)
    echo "Usage: $0 [prebuild|postbuild|all]" >&2
    exit 1
    ;;
esac
