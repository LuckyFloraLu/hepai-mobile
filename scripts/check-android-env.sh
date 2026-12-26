#!/usr/bin/env bash
# Check the local macOS environment before creating/building the Android app.
# This script only inspects the host; it does not install anything.

set -u

if [[ -t 1 ]]; then
  GREEN=$'\033[32m'
  YELLOW=$'\033[33m'
  RED=$'\033[31m'
  DIM=$'\033[2m'
  RESET=$'\033[0m'
else
  GREEN=""
  YELLOW=""
  RED=""
  DIM=""
  RESET=""
fi

PASS=0
WARN=0
FAIL=0

ok()   { PASS=$((PASS + 1)); printf '%sPASS%s  %s\n' "$GREEN" "$RESET" "$1"; }
warn() { WARN=$((WARN + 1)); printf '%sWARN%s  %s\n' "$YELLOW" "$RESET" "$1"; }
fail() { FAIL=$((FAIL + 1)); printf '%sFAIL%s  %s\n' "$RED" "$RESET" "$1"; }

ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
SDK_MANAGER="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
ADB="$ANDROID_HOME/platform-tools/adb"
STUDIO="/Applications/Android Studio.app"
JBR="$STUDIO/Contents/jbr/Contents/Home"

printf '%shepai-mobile Android environment check%s\n' "$DIM" "$RESET"
printf 'macOS: %s %s\n' "$(sw_vers -productVersion 2>/dev/null || echo unknown)" "$(uname -m)"
printf 'ANDROID_HOME: %s\n\n' "$ANDROID_HOME"

# --- Host ---------------------------------------------------------------
if [[ "$(uname -s)" == "Darwin" && "$(uname -m)" == "arm64" ]]; then
  ok "Host is Apple Silicon macOS"
else
  warn "Host is not Apple Silicon macOS; the documented versions target arm64"
fi

if xcode-select -p >/dev/null 2>&1; then
  ok "Xcode Command Line Tools found ($(xcode-select -p))"
else
  warn "Xcode Command Line Tools not found (not required for pure Kotlin/Compose, needed for some native workflows)"
fi

# --- Android Studio -----------------------------------------------------
if [[ -d "$STUDIO" ]]; then
  STUDIO_VERSION="$(defaults read "$STUDIO/Contents/Info.plist" CFBundleShortVersionString 2>/dev/null || echo unknown)"
  ok "Android Studio found (version $STUDIO_VERSION)"
  if [[ -x "$JBR/bin/java" ]]; then
    JBR_VERSION="$("$JBR/bin/java" -version 2>&1 | awk -F '"' '/version/ {print $2; exit}')"
    ok "Android Studio bundled JDK found (JBR $JBR_VERSION)"
  else
    warn "Android Studio bundled JDK not found at $JBR"
  fi
else
  fail "Android Studio not installed. Install with: brew install --cask android-studio"
fi

# --- Java on PATH -------------------------------------------------------
JAVA_MAJOR=""
if command -v java >/dev/null 2>&1; then
  JAVA_VERSION="$(java -version 2>&1 | awk -F '"' '/version/ {print $2; exit}')"
  if [[ "$JAVA_VERSION" == 1.* ]]; then
    JAVA_MAJOR="${JAVA_VERSION#1.}"
    JAVA_MAJOR="${JAVA_MAJOR%%.*}"
  else
    JAVA_MAJOR="${JAVA_VERSION%%.*}"
  fi
  if [[ "$JAVA_MAJOR" =~ ^[0-9]+$ && "$JAVA_MAJOR" -ge 17 ]]; then
    ok "Terminal java is JDK $JAVA_VERSION (AGP 9.5 requires 17+)"
  else
    fail "Terminal java is JDK ${JAVA_VERSION:-unknown}; use JDK 21. Install with: brew install --cask temurin@21"
  fi
else
  fail "java is not on PATH; install JDK 21 with: brew install --cask temurin@21"
fi

if [[ -n "${JAVA_HOME:-}" ]]; then
  printf '       JAVA_HOME=%s\n' "$JAVA_HOME"
else
  warn "JAVA_HOME is not set. See docs/environment.md for the shell snippet."
fi

# --- Android SDK --------------------------------------------------------
if [[ -d "$ANDROID_HOME" ]]; then
  ok "Android SDK directory found"
else
  fail "Android SDK directory not found at $ANDROID_HOME"
fi

check_dir() {
  local label="$1"
  local path="$2"
  if [[ -e "$path" ]]; then
    ok "$label"
  else
    fail "$label not found at $path"
  fi
}

check_dir "SDK Platform 37.1 (compileSdk)" "$ANDROID_HOME/platforms/android-37.1"
check_dir "Build-Tools 36.0.0" "$ANDROID_HOME/build-tools/36.0.0"
check_dir "NDK r30 (30.0.16248370)" "$ANDROID_HOME/ndk/30.0.16248370"
check_dir "SDK CMake 3.31.6" "$ANDROID_HOME/cmake/3.31.6"
check_dir "Android SDK Command-line Tools (latest)" "$SDK_MANAGER"
check_dir "Platform-Tools / adb" "$ADB"

if command -v sdkmanager >/dev/null 2>&1; then
  ok "sdkmanager is on PATH"
else
  warn "sdkmanager is not on PATH; add $ANDROID_HOME/cmdline-tools/latest/bin to PATH"
fi

if command -v adb >/dev/null 2>&1; then
  ok "adb is on PATH"
elif [[ -x "$ADB" ]]; then
  warn "adb is not on PATH; add $ANDROID_HOME/platform-tools to PATH"
fi

# --- Device -------------------------------------------------------------
if [[ -x "$ADB" ]]; then
  DEVICES="$("$ADB" devices 2>/dev/null | awk 'NR > 1 && $2 == "device" {print $1}')"
  if [[ -n "$DEVICES" ]]; then
    ok "Connected Android device(s): $(printf '%s ' $DEVICES)"
  else
    warn "adb is available but no authorized device is connected (enable USB debugging)"
  fi
fi

# --- AVD (optional) -----------------------------------------------------
if [[ -x "$ANDROID_HOME/emulator/emulator" ]]; then
  ok "Android Emulator is installed"
else
  warn "Android Emulator is not installed (optional; a physical device is preferred)"
fi

printf '\n%sSummary%s: %d passed, %d warnings, %d failed\n' "$DIM" "$RESET" "$PASS" "$WARN" "$FAIL"
if [[ "$FAIL" -gt 0 ]]; then
  printf 'Some prerequisites are missing. See docs/environment.md for install commands.\n'
  exit 1
fi

printf 'Environment looks ready for the Android project skeleton.\n'
