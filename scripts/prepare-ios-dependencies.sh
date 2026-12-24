#!/usr/bin/env bash
# Fetches the prebuilt iPhone engines (mpv, torrents, Usenet), each pinned by commit or checksum.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd -P)"

mpvkit_commit=8069ee2b99f57ecaea06e14b1e0884ed0dc70275
if [[ ! -f "$root/MPVKit/Package.swift" ]]; then
    mkdir -p "$root/MPVKit"
    git -C "$root/MPVKit" init -q
    git -C "$root/MPVKit" fetch -q --depth 1 https://github.com/NuvioMedia/MPVKit.git "$mpvkit_commit"
    git -C "$root/MPVKit" checkout -q FETCH_HEAD
fi

# fetch <url> <sha256> <framework name> <library inside ios-arm64> <destination>
fetch() {
    local url="$1" sum="$2" name="$3" library="$4" destination="$5" tmp found
    [[ -f "$destination/Info.plist" ]] && return 0
    tmp="$(mktemp -d)"
    curl --fail --location --retry 5 --retry-all-errors --silent --show-error --output "$tmp/engine.zip" "$url"
    if [[ "$(shasum -a 256 "$tmp/engine.zip" | awk '{print $1}')" != "$sum" ]]; then
        echo "Checksum mismatch for $url" >&2
        return 1
    fi
    unzip -q "$tmp/engine.zip" -d "$tmp/extracted"
    found="$(find "$tmp/extracted" -type d -name "$name" | head -n 1)"
    if [[ -z "$found" || ! -f "$found/ios-arm64/$library" ]]; then
        echo "$url does not contain $name/ios-arm64/$library" >&2
        return 1
    fi
    mkdir -p "$(dirname "$destination")"
    cp -R "$found" "$destination"
    rm -rf "$tmp"
}

fetch "https://github.com/NuvioMedia/nuvio-engine/releases/download/v0.1.9/nuvio-engine-apple-0.1.9.zip" \
    6162664b17c04c427324c6a7e8bc988b1394f2bc6d0e65218f2f04d69877bb26 \
    NuvioEngine.xcframework libCNuvioEngine.a \
    "$root/../nuvio-engine/platform/apple/NuvioEngine.xcframework"

fetch "https://github.com/NuvioMedia/nuvio-usenet-engine/releases/download/usenet-ios-cbd2eff07c6471de/NuvioUsenet.xcframework.zip" \
    95110b24042b505b1a6fd5c3d228c584d5755eccffdf5a8ca4726358a4e78ad7 \
    NuvioUsenet.xcframework libnuvio_usenet.a \
    "$root/../nuvio-usenet-engine/build/ios/NuvioUsenet.xcframework"
