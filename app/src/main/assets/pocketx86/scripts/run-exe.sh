
#!/system/bin/sh

set -eu

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
. "$SCRIPT_DIR/common.sh"

EXE="${1:-}"

[ -n "$EXE" ] || {
    echo "Uso: run-exe.sh /caminho/jogo.exe"
    exit 1
}

[ -f "$EXE" ] || {
    echo "Executável não encontrado: $EXE"
    exit 1
}

GAME_DIR="$(dirname "$EXE")"
GAME_NAME="$(basename "$EXE")"

PREFIX="${POCKETX86_PREFIX:-$POCKETX86_HOME/prefixes/default}"

mkdir -p "$PREFIX"

export PROOT_NO_SECCOMP=1

echo "[PocketX86] Preparando jogo..."
echo "[PocketX86] Executável: $GAME_NAME"

"$PX_PROOT" \
    -0 \
    -r "$PX_ROOTFS" \
    -b /dev \
    -b /proc \
    -b /sys \
    -b "$GAME_DIR:/mnt/game" \
    -b "$PREFIX:/mnt/prefix" \
    /usr/bin/env \
    HOME=/root \
    WINEPREFIX=/mnt/prefix \
    BOX64_LOG=0 \
    WINEDEBUG=-all \
    "$PX_BOX64_GUEST" \
    "$PX_WINE_GUEST" \
    "/mnt/game/$GAME_NAME"
