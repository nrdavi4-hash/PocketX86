#!/usr/bin/env bash
set -euo pipefail
missing=0
for cmd in git cmake ninja python3; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    echo "FALTA: $cmd"
    missing=1
  else
    echo "OK: $cmd -> $(command -v "$cmd")"
  fi
done
if [[ -n "${ANDROID_NDK_HOME:-}" ]]; then
  echo "ANDROID_NDK_HOME=$ANDROID_NDK_HOME"
elif [[ -n "${ANDROID_NDK_ROOT:-}" ]]; then
  echo "ANDROID_NDK_ROOT=$ANDROID_NDK_ROOT"
else
  echo "AVISO: ANDROID_NDK_HOME/ANDROID_NDK_ROOT não definido."
fi
exit "$missing"
