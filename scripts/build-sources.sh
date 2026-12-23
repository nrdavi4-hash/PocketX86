#!/usr/bin/env bash
set -euo pipefail

OUT="${1:-sources}"
mkdir -p "$OUT"
clone_or_update() {
  local name="$1" url="$2"
  if [[ -d "$OUT/$name/.git" ]]; then
    git -C "$OUT/$name" fetch --tags --prune
  else
    git clone --filter=blob:none "$url" "$OUT/$name"
  fi
  printf '%-12s %s\n' "$name" "$(git -C "$OUT/$name" rev-parse HEAD)"
}

clone_or_update box64 https://github.com/ptitSeb/box64.git
clone_or_update box86 https://github.com/ptitSeb/box86.git
clone_or_update wine https://github.com/wine-mirror/wine.git
clone_or_update dxvk https://github.com/doitsujin/dxvk.git
clone_or_update vkd3d-proton https://github.com/HansKristian-Work/vkd3d-proton.git

{
  echo "# Source revisions"
  echo "Generated: $(date -u +%FT%TZ)"
  for name in box64 box86 wine dxvk vkd3d-proton; do
    printf '%s %s\n' "$name" "$(git -C "$OUT/$name" rev-parse HEAD)"
  done
} > "$OUT/SOURCE_REVISIONS.txt"

echo "Fontes baixadas. Consulte README antes de tentar compilar para Android."
