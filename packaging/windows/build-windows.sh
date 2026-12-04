#!/usr/bin/env bash
# Builds the Windows x64 bundle from Linux: a jlink runtime made from a Windows JDK 21,
# the app jars, and a launcher. Needs: JDK 21, unzip, zip, and a Windows JDK 21 unzipped at $WINJDK.
# Optional: makensis (NSIS) to turn the bundle into a setup .exe.
set -euo pipefail
WINJDK=${WINJDK:?path to the unzipped Windows JDK 21 (contains jmods/)}
ROOT=$(cd "$(dirname "$0")/../.." && pwd); OUT=$ROOT/dist; B=$ROOT/packaging/windows/bundle/MultiMonitor
rm -rf "$ROOT/packaging/windows/bundle"; mkdir -p "$B" "$OUT"
(cd "$ROOT" && ./gradlew --no-configuration-cache :desktopApp:collectLibs)
cp -r "$ROOT/desktopApp/build/win/lib" "$B/lib"
zip -qd "$B"/lib/*skiko-awt-runtime-all*.jar 'libskiko-linux*' 'libskiko-macos*' 'skiko-windows-arm64*' || true
jlink --module-path "$WINJDK/jmods" --add-modules java.base,java.desktop,java.logging,java.management,java.naming,java.net.http,java.prefs,java.sql,java.xml,jdk.unsupported,jdk.crypto.ec,jdk.zipfs --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output "$B/runtime"
cp "$ROOT/packaging/windows/MultiMonitor.vbs" "$ROOT/packaging/windows/multimonitor.ico" "$B/"; cp "$ROOT/LICENSE" "$B/LICENSE.txt"
(cd "$ROOT/packaging/windows/bundle" && zip -qr "$OUT/MultiMonitor-0.3.0-windows-x64-portable.zip" MultiMonitor)
if command -v makensis >/dev/null; then (cd "$ROOT/packaging/windows" && makensis installer.nsi && mv MultiMonitor-*-setup.exe "$OUT/"); else echo "makensis not found: portable ZIP only"; fi
