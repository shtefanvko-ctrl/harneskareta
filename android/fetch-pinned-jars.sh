#!/usr/bin/env bash
# CI build dependency cache only. Every hit/download must match the existing pinned hash.
set -euo pipefail
cache="$(realpath -m "${1:?usage: fetch-pinned-jars.sh CACHE_DIR [--offline]}")"
mode="${2:-}"
[[ -z "$mode" || "$mode" == --offline ]] || exit 2
mkdir -p "$cache"
download(){
    local name="$1" sha="$2" url="$3" dest="$cache/$1" tmp
    if [[ -f "$dest" && ! -L "$dest" ]] &&
       printf '%s  %s\n' "$sha" "$dest" | sha256sum --check --status;then
        printf 'Verified cache hit: %s\n' "$name";return 0
    fi
    if [[ "$mode" == --offline ]];then
        printf 'No verified cache for %s\n' "$name" >&2;return 1
    fi
    tmp="$(mktemp "$cache/.download.XXXXXXXX")"
    # Respect HTTP 429 / Retry-After with bounded standard curl retries.
    if ! curl --fail --silent --show-error --location --retry 4 --retry-max-time 180 --max-time 60 "$url" -o "$tmp"; then
        rm -- "$tmp";return 1
    fi
    if ! printf '%s  %s\n' "$sha" "$tmp" | sha256sum --check --status;then
        rm -- "$tmp";printf 'Pinned checksum mismatch: %s\n' "$name" >&2;return 1
    fi
    mv -T -- "$tmp" "$dest"
    printf 'Downloaded verified jar: %s\n' "$name"
}
download zxing-core-3.5.3.jar 8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82 https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar
download obd-java-api-1.0.jar ece638747d9b7594e777cceabd5890b9dbf18da25e57cc61218d55b96477a96a https://repo.maven.apache.org/maven2/com/github/pires/obd-java-api/1.0/obd-java-api-1.0.jar
download json-20250517.jar 3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796 https://repo.maven.apache.org/maven2/org/json/json/20250517/json-20250517.jar
