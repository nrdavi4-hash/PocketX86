#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="${1:-$ROOT/upstream}"
mkdir -p "$DEST"
source "$ROOT/config/sources.lock"

clone_or_update() {
  local name="$1" url="$2" ref="$3"
  local dir="$DEST/$name"
  if [[ -d "$dir/.git" ]]; then
    git -C "$dir" fetch --depth=1 origin "$ref"
    git -C "$dir" checkout -B pocketx86-source FETCH_HEAD
  else
    git clone --depth=1 --branch "$ref" "$url" "$dir"
  fi
  echo "$name: $(git -C "$dir" rev-parse --short HEAD)"
}

clone_or_update box64 "$BOX64_REPO" "$BOX64_REF"
clone_or_update box86 "$BOX86_REPO" "$BOX86_REF"
clone_or_update wine "$WINE_REPO" "$WINE_REF"

cat > "$DEST/SOURCE-INFO.txt" <<EOF
Sources fetched from official upstream repositories.
Box64: $BOX64_REPO ($BOX64_REF)
Box86: $BOX86_REPO ($BOX86_REF)
Wine:  $WINE_REPO ($WINE_REF)
Review each project's license and build instructions before redistribution.
EOF
echo "Fontes baixadas em: $DEST"
