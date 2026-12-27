#!/usr/bin/env bash
# Fetches llama.cpp at a pinned commit into android-app/android/llama.cpp (kept out of git).
# The on-device AI translation is built from it. Bump LLAMA_REF on purpose, not by accident.
set -euo pipefail

LLAMA_REF=fd36a77cf9f29abaabf0ab43dbd0667110077e15
dest="$(cd "$(dirname "$0")/.." && pwd)/android/llama.cpp"

if [ -f "$dest/include/llama.h" ] && [ "$(cat "$dest/.ref" 2>/dev/null || true)" = "$LLAMA_REF" ]; then
  echo "llama.cpp $LLAMA_REF already present"
  exit 0
fi

rm -rf "$dest"
mkdir -p "$dest"
git -C "$dest" init -q
git -C "$dest" remote add origin https://github.com/ggml-org/llama.cpp
git -C "$dest" fetch -q --depth 1 origin "$LLAMA_REF"
git -C "$dest" checkout -q FETCH_HEAD
echo "$LLAMA_REF" > "$dest/.ref"
echo "llama.cpp $LLAMA_REF fetched"
