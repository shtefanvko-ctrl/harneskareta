#!/usr/bin/env bash
# Install only the pinned Linux SDK components in a fresh CI directory.
set -euo pipefail
sdk=${1:?new SDK directory required}
mkdir -- "$sdk"
mkdir -- "$sdk/platforms" "$sdk/build-tools" "$sdk/ndk"
scratch="$(mktemp -d)"
trap 'rm -rf -- "$scratch"' EXIT
archive() {
    local name="$1" checksum="$2" out="$3"
    local file="$scratch/$name"
    curl --fail --silent --show-error --location --retry 2 --max-time 240 \
        "https://dl.google.com/android/repository/$name" -o "$file"
    printf '%s  %s\n' "$checksum" "$file" | sha1sum --check
    unzip -oq "$file" -d "$out"
    rm -- "$file"
}
# Package checksums from Google's Android SDK XML repository.
archive platform-35_r02.zip 0bb560a90a7a2cbd0dd8348224d518b638fe7949 "$sdk/platforms"
archive build-tools_r35_linux.zip 2cfaa0bbb2336e9ec18ed3ecea84fa2e2af607bc "$sdk/build-tools"
mv -- "$sdk/build-tools/android-15" "$sdk/build-tools/35.0.0"
archive android-ndk-r29-linux.zip 87e2bb7e9be5d6a1c6cdf5ec40dd4e0c6d07c30b "$sdk/ndk"
mv -- "$sdk/ndk/android-ndk-r29" "$sdk/ndk/29.0.14206865"
