
#!/system/bin/sh

set -eu

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
. "$SCRIPT_DIR/common.sh"

PREFIX="${POCKETX86_PREFIX:-$POCKETX86_HOME/prefixes/default}"

mkdir -p "$PREFIX"

echo "[PocketX86] Inicializando prefixo Wine..."

"$PX_PROOT" \
    -0 \
    -r "$PX_ROOTFS" \
    -b /dev \
    -b /proc \
    -b /sys \
    -b "$PREFIX:/mnt/prefix" \
    /usr/bin/env \
    HOME=/root \
    WINEPREFIX=/mnt/prefix \
    "$PX_BOX64_GUEST" \
    "$PX_WINE_GUEST" \
    wineboot -u

echo "[PocketX86] Inicialização concluída."
