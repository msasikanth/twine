#!/usr/bin/env bash
#
# Renders the iOS Icon Composer documents (iosApp/AppIcon*.icon) as macOS app icons for the
# desktop app's alternate icon picker, and rebuilds desktopApp/icon.icns from the default icon.
# Requires Xcode (for ictool) and Pillow.
#
# Usage: scripts/generate_macos_app_icons.sh

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
ICTOOL="$(xcode-select -p)/../Applications/Icon Composer.app/Contents/Executables/ictool"
OUTPUT_DIR="$ROOT_DIR/shared/src/jvmMain/resources/app_icons/macos"
ICNS_FILE="$ROOT_DIR/desktopApp/icon.icns"
CANVAS_SIZE=1024
# Body size on the macOS icon grid; the rest of the canvas is margin and drop shadow.
BODY_SIZE=824
OUTPUT_SIZE=512

if [[ ! -x "$ICTOOL" ]]; then
  echo "ictool not found at $ICTOOL" >&2
  exit 1
fi

WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

mkdir -p "$OUTPUT_DIR"

for document in "$ROOT_DIR"/iosApp/AppIcon*.icon; do
  name="$(basename "$document" .icon)"
  name="${name#AppIcon}"
  body="$WORK_DIR/$name-body.png"

  "$ICTOOL" "$document" \
    --export-image \
    --output-file "$body" \
    --platform macOS \
    --rendition Default \
    --width "$BODY_SIZE" \
    --height "$BODY_SIZE" \
    --scale 1 >/dev/null

  # ictool renders 16-bit Display P3. AWT ignores embedded color profiles, so convert to sRGB to
  # keep colors consistent between the Dock tile and the bundle icon.
  sips -m "/System/Library/ColorSync/Profiles/sRGB Profile.icc" "$body" >/dev/null

  python3 - "$body" "$WORK_DIR/$name.png" "$OUTPUT_DIR/$name.png" \
    "$CANVAS_SIZE" "$OUTPUT_SIZE" <<'PY'
import sys
from PIL import Image, ImageFilter

body_path, master_path, output_path = sys.argv[1:4]
canvas_size, output_size = int(sys.argv[4]), int(sys.argv[5])

body = Image.open(body_path).convert("RGBA")
offset = (canvas_size - body.width) // 2

# Matches the drop shadow macOS draws under system app icons.
shadow_alpha = Image.new("L", (canvas_size, canvas_size), 0)
shadow_alpha.paste(body.getchannel("A"), (offset, offset + canvas_size * 6 // 1024))
shadow_alpha = shadow_alpha.filter(ImageFilter.GaussianBlur(canvas_size * 12 / 1024))
shadow_alpha = shadow_alpha.point(lambda value: value * 30 // 100)

icon = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
icon.putalpha(shadow_alpha)
icon.alpha_composite(body, (offset, offset))

icon.save(master_path)
icon.resize((output_size, output_size), Image.LANCZOS).save(output_path, optimize=True)
PY

  echo "Generated $name.png"
done

iconset="$WORK_DIR/icon.iconset"
mkdir -p "$iconset"
for size in 16 32 128 256 512; do
  sips -z "$size" "$size" "$WORK_DIR/Default.png" --out "$iconset/icon_${size}x${size}.png" >/dev/null
  double=$((size * 2))
  sips -z "$double" "$double" "$WORK_DIR/Default.png" \
    --out "$iconset/icon_${size}x${size}@2x.png" >/dev/null
done
iconutil -c icns "$iconset" -o "$ICNS_FILE"
echo "Generated $(basename "$ICNS_FILE")"
