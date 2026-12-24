
#!/system/bin/sh

set -eu

echo "[PocketX86] Iniciando..."

HOME_DIR="${POCKETX86_HOME:-}"
ROOTFS="$HOME_DIR/runtime/rootfs"
PREFIX="${POCKETX86_PREFIX:-$HOME_DIR/prefixes/default}"
GAME_DIR="${POCKETX86_GAME_DIR:-}"
GAME_NAME="${POCKETX86_GAME_NAME:-}"
PROOT="${POCKETX86_PROOT:-}"

# Verificar diretórios
if [ -z "$HOME_DIR" ] || [ ! -d "$ROOTFS" ]; then
    echo "[PocketX86] ERRO: RootFS não encontrado."
    exit 1
fi

if [ -z "$PROOT" ] || [ ! -f "$PROOT" ]; then
    echo "[PocketX86] ERRO: PRoot não encontrado."
    exit 1
fi

if [ ! -x "$PROOT" ]; then
    echo "[PocketX86] ERRO: PRoot sem permissão."
    exit 1
fi

if [ -z "$GAME_NAME" ] || [ ! -f "$GAME_DIR/$GAME_NAME" ]; then
    echo "[PocketX86] ERRO: Jogo não encontrado."
    exit 1
fi

mkdir -p "$PREFIX"

export PROOT_TMP_DIR="${PROOT_TMP_DIR:-$HOME_DIR/proot-tmp}"
mkdir -p "$PROOT_TMP_DIR"

echo "[PocketX86] PRoot encontrado."
echo "[PocketX86] RootFS encontrado."
echo "[PocketX86] Procurando Box64..."

exec "$PROOT" \
    --kill-on-exit \
    -0 \
    -r "$ROOTFS" \
    -b /dev \
    -b /proc \
    -b /sys \
    -b "$HOME_DIR:/pocketx86" \
    -b "$GAME_DIR:/game" \
    -b "$PREFIX:/prefix" \
    -w /game \
    /usr/bin/env \
    HOME=/root \
    PATH=/usr/local/bin:/usr/bin:/bin:/pocketx86/bin \
    WINEPREFIX=/prefix \
    BOX64_LOG=0 \
    /bin/sh -c '
        echo "[PocketX86] Verificando Box64..."

        BOX64_BIN=""

        for candidate in \
            /usr/bin/box64 \
            /usr/local/bin/box64 \
            /bin/box64 \
            /pocketx86/bin/box64
        do
            if [ -x "$candidate" ] && [ -f "$candidate" ]; then
                BOX64_BIN="$candidate"
                break
            fi
        done

        if [ -z "$BOX64_BIN" ]; then
            echo "[PocketX86] ERRO: Box64 não instalado."
            echo "[PocketX86] Locais verificados:"
            echo "/usr/bin/box64"
            echo "/usr/local/bin/box64"
            echo "/bin/box64"
            echo "/pocketx86/bin/box64"
            exit 1
        fi

        echo "[PocketX86] Box64 encontrado: $BOX64_BIN"

        WINE_BIN="$(command -v wine || true)"

        if [ -z "$WINE_BIN" ]; then
            echo "[PocketX86] ERRO: Wine não encontrado."
            exit 1
        fi

        echo "[PocketX86] Wine encontrado: $WINE_BIN"
        echo "[PocketX86] Iniciando jogo..."

        exec "$BOX64_BIN" "$WINE_BIN" "/game/$1"
    ' pocketx86 "$GAME_NAME"
