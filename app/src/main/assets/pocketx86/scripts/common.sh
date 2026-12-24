
#!/system/bin/sh

px_fail() {
    echo "[PocketX86] ERRO: $*" >&2
    exit 1
}

: "${POCKETX86_HOME:?POCKETX86_HOME não definido}"

PX_RUNTIME="$POCKETX86_HOME/runtime"
PX_ROOTFS="$PX_RUNTIME/rootfs"
PX_PROOT="$PX_RUNTIME/bin/proot"

[ -x "$PX_PROOT" ] || px_fail "PRoot não encontrado"
[ -d "$PX_ROOTFS" ] || px_fail "RootFS não encontrado"

if [ -x "$PX_ROOTFS/usr/bin/box64" ]; then
    PX_BOX64_GUEST="/usr/bin/box64"
elif [ -x "$PX_ROOTFS/usr/local/bin/box64" ]; then
    PX_BOX64_GUEST="/usr/local/bin/box64"
else
    px_fail "Box64 não encontrado"
fi

PX_WINE_GUEST="/opt/wine/bin/wine"

[ -x "$PX_ROOTFS$PX_WINE_GUEST" ] ||
    px_fail "Wine não encontrado"

export PX_RUNTIME PX_ROOTFS PX_PROOT
export PX_BOX64_GUEST PX_WINE_GUEST
