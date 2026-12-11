#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK_DIR="${ANDROID_HOME:-/home/abhishek/Android/Sdk}"
ADB="$SDK_DIR/platform-tools/adb"
APKSIGNER="$(ls -1d "$SDK_DIR"/build-tools/*/apksigner | sort -V | tail -n 1)"
APK="$ROOT_DIR/app/app/build/outputs/apk/default/release/app-default-release.apk"
PKG="de.mm20.launcher2.release"

if [[ ! -f "$APK" ]]; then
  echo "ERROR: APK not found at $APK. Build first with ./gradlew :app:app:assembleDefaultRelease" >&2
  exit 1
fi

# 1. Verify pinned signing certificate so an accidental keystore change never forces an uninstall/wipe
EXPECTED_SHA256="$(grep -E '^signing\.expectedSha256=' "$ROOT_DIR/local.properties" 2>/dev/null | cut -d= -f2- || true)"
ACTUAL_SHA256="$("$APKSIGNER" verify --print-certs "$APK" | awk '/certificate SHA-256 digest:/{print $NF; exit}')"
echo "APK SHA-256: $ACTUAL_SHA256"
if [[ -n "$EXPECTED_SHA256" && "$ACTUAL_SHA256" != "$EXPECTED_SHA256" ]]; then
  echo "ABORT: APK signing certificate mismatch!" >&2
  echo "  Expected: $EXPECTED_SHA256" >&2
  echo "  Actual:   $ACTUAL_SHA256" >&2
  echo "Refusing to install to protect your launcher setup and widgets." >&2
  exit 1
fi

# 2. Find an online ADB device (never uninstall; always in-place upgrade on User 0 only)
DEV="${1:-$("$ADB" devices | awk '/\tdevice$/{print $1; exit}')}"
if [[ -z "$DEV" ]]; then
  ADDR="$("$ADB" mdns services 2>/dev/null | awk '/_adb-tls-connect\._tcp/{print $NF; exit}')"
  if [[ -n "$ADDR" ]]; then
    "$ADB" connect "$ADDR" >/dev/null || true
    DEV="$("$ADB" devices | awk '/\tdevice$/{print $1; exit}')"
  fi
fi

if [[ -z "$DEV" ]]; then
  echo "ERROR: No online ADB device found." >&2
  exit 1
fi

# 3. Verify versionCode is non-decreasing (prevents downgrade errors)
INSTALLED_VC="$("$ADB" -s "$DEV" shell dumpsys package "$PKG" 2>/dev/null | awk -F= '/versionCode=/{print $2; exit}' | awk '{print $1}')"
APK_VC="$(python3 -c "import json; d=json.load(open('$ROOT_DIR/app/app/build/outputs/apk/default/release/output-metadata.json')); print(d['elements'][0]['versionCode'])")"
echo "Installed versionCode: ${INSTALLED_VC:-none} -> New versionCode: $APK_VC"
if [[ -n "$INSTALLED_VC" && "$APK_VC" -lt "$INSTALLED_VC" ]]; then
  echo "ABORT: New versionCode ($APK_VC) < installed versionCode ($INSTALLED_VC)." >&2
  echo "Bump versionCode in app/app/build.gradle.kts before installing." >&2
  exit 1
fi

# 4. In-place install on User 0 ONLY (preserves all data, widgets, and avoids Samsung DUAL_APP clone)
echo "Installing in-place to $DEV (--user 0)..."
"$ADB" -s "$DEV" install -r --user 0 "$APK"

# 5. Confirm User 0 installed and no DUAL_APP clone
"$ADB" -s "$DEV" shell dumpsys package "$PKG" | grep -E "versionName=|versionCode=|User [0-9]+:" | head -n 6
