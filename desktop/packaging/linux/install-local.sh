#!/usr/bin/env bash
# Install YumaPlayer Desktop for the current user (no root required).
# Usage:
#   packaging/linux/install-local.sh [--uninstall] [APP_DIR]
# Environment:
#   PREFIX  installation prefix (default: ~/.local)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../../.." && pwd)"
PREFIX="${PREFIX:-$HOME/.local}"

UNINSTALL=0
if [[ "${1:-}" == "--uninstall" ]]; then
  UNINSTALL=1
  shift
fi

APP_DIR="${1:-$REPO_ROOT/desktop/build/compose/binaries/main/app/YumaPlayer}"
LIB_DIR="$PREFIX/lib/yumaplayer"
BIN_DIR="$PREFIX/bin"
APP_DIR_DEST="$PREFIX/share/applications"
ICON_ROOT="$PREFIX/share/icons/hicolor"

if [[ "$UNINSTALL" == 1 ]]; then
  rm -rf "$LIB_DIR"
  rm -f "$BIN_DIR/yumaplayer"
  rm -f "$APP_DIR_DEST/yumaplayer.desktop"
  find "$ICON_ROOT" -type f -path "*/apps/yumaplayer.png" -delete 2>/dev/null || true
  if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database "$APP_DIR_DEST" >/dev/null 2>&1 || true
  fi
  if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -f -t "$ICON_ROOT" >/dev/null 2>&1 || true
  fi
  echo "Uninstalled YumaPlayer from $PREFIX"
  exit 0
fi

if [[ ! -x "$APP_DIR/bin/YumaPlayer" ]]; then
  echo "YumaPlayer app image not found at: $APP_DIR" >&2
  echo "Build it first with: ./gradlew -p desktop createDistributable" >&2
  exit 1
fi

install -d "$PREFIX/lib" "$BIN_DIR" "$APP_DIR_DEST" "$ICON_ROOT"

rm -rf "$LIB_DIR"
cp -a "$APP_DIR" "$LIB_DIR"

cat > "$BIN_DIR/yumaplayer" <<EOF
#!/bin/sh
exec "$LIB_DIR/bin/YumaPlayer" "\$@"
EOF
chmod 755 "$BIN_DIR/yumaplayer"

for size_dir in "$SCRIPT_DIR"/icons/hicolor/*x*/; do
  size="$(basename "$size_dir")"
  install -d "$ICON_ROOT/$size/apps"
  install -m 644 "$size_dir/apps/yumaplayer.png" "$ICON_ROOT/$size/apps/yumaplayer.png"
done

sed "s|@EXEC@|$BIN_DIR/yumaplayer|g" \
  "$SCRIPT_DIR/yumaplayer.desktop.in" > "$APP_DIR_DEST/yumaplayer.desktop"
chmod 644 "$APP_DIR_DEST/yumaplayer.desktop"

if command -v desktop-file-validate >/dev/null 2>&1; then
  desktop-file-validate "$APP_DIR_DEST/yumaplayer.desktop"
fi
if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "$APP_DIR_DEST" >/dev/null 2>&1 || true
fi
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
  gtk-update-icon-cache -f -t "$ICON_ROOT" >/dev/null 2>&1 || true
fi
if command -v kbuildsycoca6 >/dev/null 2>&1; then
  kbuildsycoca6 >/dev/null 2>&1 || true
elif command -v kbuildsycoca5 >/dev/null 2>&1; then
  kbuildsycoca5 >/dev/null 2>&1 || true
fi

echo "Installed YumaPlayer to $PREFIX"
echo "  Launcher:    $BIN_DIR/yumaplayer"
echo "  Menu entry:  $APP_DIR_DEST/yumaplayer.desktop"
echo "  Icons:       $ICON_ROOT/*/apps/yumaplayer.png"
echo "If your desktop menu was already open, it should refresh automatically."
