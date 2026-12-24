
#!/system/bin/sh

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
. "$SCRIPT_DIR/common.sh"

EXE="$1"

[ -n "$EXE" ] || fail "Uso: run-exe.sh /caminho/jogo.exe"
require_file "$EXE"
require_file "$PROOT"
require_file "$ROOTFS/usr/bin/env"
require_file "$ROOTFS/usr/bin/box64"
require_file "$ROOTFS/opt/wine/bin/wine"

GAME_DIR="$(dirname "$EXE")"
GAME_NAME="$(basename "$EXE")"

mkdir -p "$PREFIX_DIR"

log "Preparando ambiente Windows..."
log "Executavel: $GAME_NAME"

"$PROOT" \
    -0 \
    -r "$ROOTFS" \
    -b /dev \
    -b /proc \
    -b /sys \
    -b "$PREFIX_DIR:/prefix" \
    -b "$GAME_DIR:/mnt/game" \
    /usr/bin/env \
    HOME=/root \
    WINEPREFIX=/prefix \
    BOX64_LOG=0 \
    /usr/bin/box64 \
    /opt/wine/bin/wine "/mnt/game/$GAME_NAME"

STATUS=$?

if [ "$STATUS" -eq 0 ]; then
    log "Processo Wine encerrado."
else
    log "Wine terminou com codigo: $STATUS"
fi

exit "$STATUS"
