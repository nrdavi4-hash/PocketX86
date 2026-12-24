
#!/system/bin/sh

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
. "$SCRIPT_DIR/common.sh"

require_file "$PROOT"
require_file "$ROOTFS/usr/bin/env"
require_file "$ROOTFS/usr/bin/box64"
require_file "$ROOTFS/opt/wine/bin/wine"

mkdir -p "$PREFIX_DIR"

log "Inicializando prefixo Wine..."

"$PROOT" \
    -0 \
    -r "$ROOTFS" \
    -b /dev \
    -b /proc \
    -b /sys \
    -b "$PREFIX_DIR:/prefix" \
    /usr/bin/env \
    HOME=/root \
    WINEPREFIX=/prefix \
    BOX64_LOG=0 \
    /usr/bin/box64 \
    /opt/wine/bin/wineboot -u

STATUS=$?

[ "$STATUS" -eq 0 ] || fail "Falha ao inicializar prefixo Wine."

log "Inicializacao do prefixo concluida."
