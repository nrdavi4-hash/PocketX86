#!/system/bin/sh
set -eu
HERE="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
. "$HERE/common.sh"

VKD3D_DIR="${VKD3D_DIR:-$APP_HOME/vkd3d}"
[ -d "$VKD3D_DIR/x64" ] || fail "VKD3D x64 não encontrado em $VKD3D_DIR/x64"
mkdir -p "$PREFIX/drive_c/windows/system32"
cp "$VKD3D_DIR/x64/"*.dll "$PREFIX/drive_c/windows/system32/"
log "DLLs VKD3D copiadas para o prefixo."
log "VKD3D-Proton requer Vulkan e extensões compatíveis; valide o driver antes de ativar."
