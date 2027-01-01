#!/bin/bash
# Fetch the pinned mGBA 0.10.5 source archive used by Lantern & Loom.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
DEST="${1:-$ROOT/.local}"
mkdir -p "$DEST"
ARCHIVE="$DEST/mgba-0.10.5.tar.gz"
SRC="$DEST/mgba-0.10.5"
SHA="91d6fbd32abcbdf030d58d3f562de25ebbc9d56040d513ff8e5c19bee9dacf14"
if [[ ! -d "$SRC" ]]; then
  if [[ ! -f "$ARCHIVE" ]]; then
    curl -fsSL -o "$ARCHIVE" https://codeload.github.com/mgba-emu/mgba/tar.gz/refs/tags/0.10.5
  fi
  echo "$SHA  $ARCHIVE" | sha256sum -c - >&2
  tar -C "$DEST" -xf "$ARCHIVE"
fi
test -f "$SRC/CMakeLists.txt"
printf '%s\n' "$SRC"
