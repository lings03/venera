#!/bin/bash
# Run from the repository root after :desktopApp:createReleaseDistributable.
set -euo pipefail

version=${1:?Expected the release version}
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Invalid version: $version" >&2; exit 1; }
[[ "$(uname -s)" == Darwin && "$(uname -m)" == arm64 ]] || { echo "Apple Silicon required" >&2; exit 1; }

source_app=desktopApp/build/compose/binaries/main-release/app/Venera.app
work=$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/venera-dmg.XXXXXXXX")
mkdir -p "$work/image" dist
image="$work/image/Venera.app"
dmg="dist/Venera-$version-macos-arm64.dmg"

# Compose signs the bundle before AOT training adds app.aot. Seal the finished copy and
# preserve the JVM entitlements supplied by Compose. This is an ad hoc signature.
ditto "$source_app" "$image"
[[ -s "$image/Contents/app/app.aot" ]] || { echo "Missing AOT cache" >&2; exit 1; }
[[ "$(/usr/libexec/PlistBuddy -c 'Print :CFBundleShortVersionString' "$image/Contents/Info.plist")" == "$version" ]] ||
    { echo "Unexpected application version" >&2; exit 1; }
codesign --force --sign - --options runtime --preserve-metadata=entitlements "$image"
codesign --verify --strict "$image"
ln -s /Applications "$work/image/Applications"
hdiutil create -volname Venera -srcfolder "$work/image" -format UDZO -imagekey zlib-level=9 -fs HFS+ "$dmg"
