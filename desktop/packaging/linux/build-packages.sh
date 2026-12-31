#!/usr/bin/env bash
# Build distributable Linux artifacts: tarball and .deb package.
# Works without dpkg-deb (uses ar + tar) so it can run on non-Debian hosts.
# Usage: packaging/linux/build-packages.sh [--skip-build]
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../../.." && pwd)"
VERSION="1.3.0"
APP_DIR="$REPO_ROOT/desktop/build/compose/binaries/main/app/YumaPlayer"
DIST_DIR="$REPO_ROOT/desktop/build/packages"

if [[ "${1:-}" != "--skip-build" ]]; then
  (cd "$REPO_ROOT" && ./gradlew -p desktop createDistributable --console=plain)
fi

if [[ ! -x "$APP_DIR/bin/YumaPlayer" ]]; then
  echo "App image missing at $APP_DIR" >&2
  exit 1
fi

install -d "$DIST_DIR"
TARBALL="$DIST_DIR/YumaPlayer-${VERSION}-linux-x86_64.tar.gz"
DEB="$DIST_DIR/YumaPlayer_${VERSION}_amd64.deb"

# ── Portable tarball ─────────────────────────────────────────────────────────
tar -C "$(dirname "$APP_DIR")" -czf "$TARBALL" YumaPlayer

# ── Debian package (built manually, no dpkg-deb needed) ──────────────────────
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
STAGE="$WORK/stage"
mkdir -p "$STAGE/DEBIAN" \
  "$STAGE/usr/lib/yumaplayer" \
  "$STAGE/usr/bin" \
  "$STAGE/usr/share/applications" \
  "$STAGE/usr/share/icons/hicolor" \
  "$STAGE/usr/share/doc/yumaplayer"

cp -a "$APP_DIR/." "$STAGE/usr/lib/yumaplayer/"

cat > "$STAGE/usr/bin/yumaplayer" <<'EOF'
#!/bin/sh
exec /usr/lib/yumaplayer/bin/YumaPlayer "$@"
EOF
chmod 755 "$STAGE/usr/bin/yumaplayer"

for size_dir in "$SCRIPT_DIR"/icons/hicolor/*x*/; do
  size="$(basename "$size_dir")"
  install -d "$STAGE/usr/share/icons/hicolor/$size/apps"
  install -m 644 "$size_dir/apps/yumaplayer.png" \
    "$STAGE/usr/share/icons/hicolor/$size/apps/yumaplayer.png"
done

sed "s|@EXEC@|/usr/bin/yumaplayer|g" \
  "$SCRIPT_DIR/yumaplayer.desktop.in" > "$STAGE/usr/share/applications/yumaplayer.desktop"
chmod 644 "$STAGE/usr/share/applications/yumaplayer.desktop"

install -m 644 "$REPO_ROOT/LICENSE" "$STAGE/usr/share/doc/yumaplayer/copyright"

cat > "$STAGE/DEBIAN/control" <<EOF
Package: yumaplayer
Version: ${VERSION}
Section: sound
Priority: optional
Architecture: amd64
Maintainer: proudcat8 <proudcat8@users.noreply.github.com>
Installed-Size: $(du -sk "$STAGE/usr" | cut -f1)
Depends: libc6, libx11-6, libxext6, libxi6, libxrender1, libxtst6, libxrandr2, libxfixes3, libxcomposite1, libxdamage1, libfreetype6, libfontconfig1, libasound2, libgl1, libgtk-3-0, mpv, yt-dlp
Recommends: ffmpeg
Description: YumaPlayer Desktop
 YouTube Music, Spotify import and FLAC playback desktop client with
 Android backup import, library sync and a 10-band equalizer.
Homepage: https://github.com/proudcat8/YumaPlayerDesktop
EOF

cat > "$STAGE/DEBIAN/postinst" <<'EOF'
#!/bin/sh
set -e
if [ "$1" = "configure" ]; then
  if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database -q /usr/share/applications || true
  fi
  if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -q -t -f /usr/share/icons/hicolor || true
  fi
fi
exit 0
EOF

cat > "$STAGE/DEBIAN/postrm" <<'EOF'
#!/bin/sh
set -e
if [ "$1" = "remove" ] || [ "$1" = "purge" ]; then
  if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database -q /usr/share/applications || true
  fi
  if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -q -t -f /usr/share/icons/hicolor || true
  fi
fi
exit 0
EOF
chmod 644 "$STAGE/DEBIAN/control"
chmod 755 "$STAGE/DEBIAN/postinst" "$STAGE/DEBIAN/postrm"

# md5sums
(cd "$STAGE" && find usr -type f -print0 | sort -z | xargs -0 md5sum > DEBIAN/md5sums)

printf '2.0\n' > "$WORK/debian-binary"
mkdir -p "$WORK/control"
cp "$STAGE/DEBIAN/control" "$STAGE/DEBIAN/md5sums" "$STAGE/DEBIAN/postinst" "$STAGE/DEBIAN/postrm" "$WORK/control/"
tar --xz -C "$WORK/control" -cf "$WORK/control.tar.xz" ./control ./md5sums ./postinst ./postrm
tar --xz -C "$STAGE" -cf "$WORK/data.tar.xz" ./usr
rm -f "$DEB"
(cd "$WORK" && ar rcD "$DEB" debian-binary control.tar.xz data.tar.xz)

echo "Built:"
echo "  $TARBALL"
echo "  $DEB"
