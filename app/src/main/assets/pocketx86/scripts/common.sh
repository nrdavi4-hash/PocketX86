#!/system/bin/sh
# Shared PocketX86 runtime paths. This script is sourced by the other scripts.

px_fail() {
    echo "[PocketX86] ERRO: $*" >&2
    exit 1
}

: "${POCKETX86_HOME:?POCKETX86_HOME não definido pelo aplicativo}"

PX_RUNTIME="$POCKETX86_HOME/runtime"
PX_ROOTFS="$PX_RUNTIME/rootfs"
PX_PROOT="$PX_RUNTIME/bin/proot"

[ -x "$PX_PROOT" ] || px_fail "PRoot ausente ou sem permissão: $PX_PROOT"
[ -d "$PX_ROOTFS" ] || px_fail "RootFS ausente: $PX_ROOTFS"
[ -x "$PX_ROOTFS/usr/bin/env" ] || px_fail "RootFS inválido: /usr/bin/env não encontrado"

# Box64 é um executável ARM64 nativo dentro do RootFS.
if [ -x "$PX_ROOTFS/usr/bin/box64" ]; then
    PX_BOX64_GUEST="/usr/bin/box64"
elif [ -x "$PX_ROOTFS/usr/local/bin/box64" ]; then
    PX_BOX64_GUEST="/usr/local/bin/box64"
else
    px_fail "Box64 não encontrado em usr/bin nem usr/local/bin"
fi

PX_WINE_GUEST="/opt/wine/bin/wine"
[ -f "$PX_ROOTFS$PX_WINE_GUEST" ] || px_fail "Wine ausente: $PX_WINE_GUEST"

export PX_RUNTIME PX_ROOTFS PX_PROOT PX_BOX64_GUEST PX_WINE_GUEST
