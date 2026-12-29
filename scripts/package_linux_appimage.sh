#!/usr/bin/env bash
#
# Packages the jpackage Linux release distributable as a portable AppImage.
#
# Usage: scripts/package_linux_appimage.sh [version] [output_dir]

set -euo pipefail

if [[ "$(uname -s)" != "Linux" ]]; then
  echo "AppImage packaging must be run on Linux." >&2
  exit 1
fi

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="${1:-${VERSION_NAME:-${ORG_GRADLE_PROJECT_VERSION_NAME:-1.0.0}}}"
VERSION="${VERSION#v}"
OUTPUT_DIR="${2:-$ROOT_DIR/desktopApp/build/compose/binaries/main-release/appimage}"
APP_IMAGE_DIR="${APP_IMAGE_DIR:-$ROOT_DIR/desktopApp/build/compose/binaries/main-release/app/Twine}"
ICON_FILE="$ROOT_DIR/desktopApp/src/jvmMain/resources/icon.png"
TOOLS_DIR="${APPIMAGE_TOOLS_DIR:-$ROOT_DIR/desktopApp/build/tmp/appimage-tools}"

if [[ ! -x "$APP_IMAGE_DIR/bin/Twine" ]]; then
  echo "Missing Linux distributable at $APP_IMAGE_DIR/bin/Twine." >&2
  echo "Run ./gradlew :desktopApp:createReleaseDistributable first." >&2
  exit 1
fi

if [[ ! -f "$ICON_FILE" ]]; then
  echo "Missing application icon at $ICON_FILE." >&2
  exit 1
fi

APPIMAGETOOL_VERSION="1.9.1"
RUNTIME_VERSION="20251108"

case "$(uname -m)" in
  x86_64|amd64)
    ARCH="x86_64"
    APPIMAGETOOL_SHA256="ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0"
    RUNTIME_SHA256="2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d"
    ;;
  aarch64|arm64)
    ARCH="aarch64"
    APPIMAGETOOL_SHA256="f0837e7448a0c1e4e650a93bb3e85802546e60654ef287576f46c71c126a9158"
    RUNTIME_SHA256="00cbdfcf917cc6c0ff6d3347d59e0ca1f7f45a6df1a428a0d6d8a78664d87444"
    ;;
  *)
    echo "Unsupported architecture for AppImage packaging: $(uname -m)" >&2
    exit 1
    ;;
esac

download_and_verify() {
  local url="$1"
  local dest="$2"
  local expected_sha256="$3"

  if [[ -f "$dest" ]] && echo "$expected_sha256  $dest" | sha256sum -c - >/dev/null 2>&1; then
    return 0
  fi

  local tmp="${dest}.tmp.$$"
  curl -fsSL --retry 3 "$url" -o "$tmp"
  if ! echo "$expected_sha256  $tmp" | sha256sum -c - >/dev/null; then
    rm -f "$tmp"
    echo "SHA-256 verification failed for $url" >&2
    exit 1
  fi
  mv "$tmp" "$dest"
}

mkdir -p "$TOOLS_DIR"
APPIMAGETOOL="$TOOLS_DIR/appimagetool-${APPIMAGETOOL_VERSION}-${ARCH}.AppImage"
RUNTIME_FILE="$TOOLS_DIR/runtime-${RUNTIME_VERSION}-${ARCH}"

download_and_verify \
  "https://github.com/AppImage/appimagetool/releases/download/${APPIMAGETOOL_VERSION}/appimagetool-${ARCH}.AppImage" \
  "$APPIMAGETOOL" \
  "$APPIMAGETOOL_SHA256"
chmod 0755 "$APPIMAGETOOL"

download_and_verify \
  "https://github.com/AppImage/type2-runtime/releases/download/${RUNTIME_VERSION}/runtime-${ARCH}" \
  "$RUNTIME_FILE" \
  "$RUNTIME_SHA256"

WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

APP_DIR="$WORK_DIR/Twine.AppDir"
mkdir -p \
  "$APP_DIR/opt/twine" \
  "$APP_DIR/usr/share/applications" \
  "$APP_DIR/usr/share/icons/hicolor/512x512/apps"

cp -a "$APP_IMAGE_DIR/." "$APP_DIR/opt/twine/"

cat >"$APP_DIR/AppRun" <<'EOF'
#!/bin/sh
set -e
HERE="${APPDIR:-$(dirname "$(readlink -f "$0")")}"
exec "$HERE/opt/twine/bin/Twine" "$@"
EOF
chmod 0755 "$APP_DIR/AppRun"

cat >"$APP_DIR/dev.sasikanth.rss.reader.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=Twine
Comment=Modern RSS reader
Exec=Twine
Icon=dev.sasikanth.rss.reader
Categories=Network;News;Feed;
Terminal=false
StartupNotify=true
StartupWMClass=dev-sasikanth-rss-reader-MainKt
EOF
chmod 0644 "$APP_DIR/dev.sasikanth.rss.reader.desktop"
install -Dm644 \
  "$APP_DIR/dev.sasikanth.rss.reader.desktop" \
  "$APP_DIR/usr/share/applications/dev.sasikanth.rss.reader.desktop"

install -Dm644 "$ICON_FILE" "$APP_DIR/dev.sasikanth.rss.reader.png"
install -Dm644 \
  "$ICON_FILE" \
  "$APP_DIR/usr/share/icons/hicolor/512x512/apps/dev.sasikanth.rss.reader.png"

mkdir -p "$OUTPUT_DIR"
OUTPUT_FILE="$OUTPUT_DIR/Twine-${VERSION}-${ARCH}.AppImage"
rm -f "$OUTPUT_FILE"

APPIMAGE_EXTRACT_AND_RUN=1 ARCH="$ARCH" VERSION="$VERSION" \
  "$APPIMAGETOOL" \
  --no-appstream \
  --runtime-file "$RUNTIME_FILE" \
  "$APP_DIR" \
  "$OUTPUT_FILE"

chmod 0755 "$OUTPUT_FILE"
echo "Created $OUTPUT_FILE"
