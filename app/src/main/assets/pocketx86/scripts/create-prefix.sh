#!/system/bin/sh
set -u
SCRIPT_DIR="$(dirname "$0")"
. "$SCRIPT_DIR/common.sh"

PREFIX="${1:-$POCKETX86_HOME/prefixes/default}"
mkdir -p "$PREFIX" || px_fail "Não foi possível criar prefixo: $PREFIX"

# O prefixo do host é montado no RootFS em /mnt/prefix.
mkdir -p "$PX_ROOTFS/mnt"
echo "[PocketX86] Inicializando prefixo: $PREFIX"

"$PX_PROOT" -0 -r "$PX_ROOTFS" \
    -b /dev -b /proc \
    -b "$PREFIX:/mnt/prefix" \
    /usr/bin/env \
    HOME=/root \
    WINEPREFIX=/mnt/prefix \
    WINEARCH=win64 \
    "$PX_BOX64_GUEST" "$PX_WINE_GUEST" \
    wineboot -u

status=$?
[ "$status" -eq 0 ] || px_fail "wineboot falhou (código $status)"
echo "[OK] Prefixo inicializado."
