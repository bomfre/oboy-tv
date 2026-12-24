#!/usr/bin/env bash
# Builds the iPhone app without signing it and packs it as an .ipa for sideloading.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd -P)"
cd "$root"
derived="${IOS_DERIVED_DATA_PATH:-$root/build/ios-derived}"
out="${IOS_IPA_OUTPUT_DIR:-$root/build/ios-ipa}"

export OBOY_IOS_DISTRIBUTION=full
xcodebuild \
    -project iosApp/iosApp.xcodeproj \
    -scheme iosApp \
    -configuration Release \
    -sdk iphoneos \
    -destination 'generic/platform=iOS' \
    -derivedDataPath "$derived" \
    CODE_SIGNING_ALLOWED=NO \
    CODE_SIGNING_REQUIRED=NO \
    CODE_SIGN_IDENTITY= \
    build

app="$derived/Build/Products/Release-iphoneos/Oboy.app"
executable="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$app/Info.plist")"
[[ "$(xcrun lipo -archs "$app/$executable")" == *arm64* ]] || { echo "The app has no arm64 code." >&2; exit 1; }

package="$(mktemp -d)"
trap 'rm -rf "$package"' EXIT
mkdir -p "$package/Payload" "$out"
ditto "$app" "$package/Payload/Oboy.app"
(cd "$package" && /usr/bin/zip -qry "$out/OboyTV-iPhone.ipa" Payload)
unzip -tq "$out/OboyTV-iPhone.ipa"
ls -lh "$out"
