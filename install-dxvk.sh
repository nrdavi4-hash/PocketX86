#!/system/bin/sh
set -eu
HERE="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
. "$HERE/common.sh"

DXVK_DIR="${DXVK_DIR:-$APP_HOME/dxvk}"
[ -d "$DXVK_DIR/x64" ] || fail "DXVK x64 não encontrado em $DXVK_DIR/x64"
mkdir -p "$PREFIX/drive_c/windows/system32"
cp "$DXVK_DIR/x64/"*.dll "$PREFIX/drive_c/windows/system32/"
mkdir -p "$PREFIX"
cat > "$PREFIX/dxvk-registry.txt" <<'EOF'
[Software\\Wine\\DllOverrides]
"d3d9"="native"
"d3d10core"="native"
"d3d11"="native"
"dxgi"="native"
EOF
log "DLLs DXVK copiadas. Configure os overrides nativos no prefixo Wine."
log "Só use DXVK se o driver Vulkan Mali funcionar corretamente."
