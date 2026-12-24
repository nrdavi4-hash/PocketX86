
#!/system/bin/sh

set -eu

echo "[PocketX86] Iniciando..."

# Diretórios
HOME_DIR="${POCKETX86_HOME:-}"
ROOTFS="$HOME_DIR/runtime/rootfs"
PREFIX="${POCKETX86_PREFIX:-$HOME_DIR/prefixes/default}"
GAME_DIR="${POCKETX86_GAME_DIR:-}"
GAME_NAME="${POCKETX86_GAME_NAME:-}"

# Localização do PRoot
PROOT="${POCKETX86_PROOT:-}"

if [ -z "$PROOT" ] || [ ! -f "$PROOT" ]; then
    echo "[PocketX86] ERRO: PRoot não encontrado."
    exit 1
fi

if [ ! -x "$PROOT" ]; then
    echo "[PocketX86] ERRO: PRoot sem permissão de execução."
    exit 1
fi

# Verificar RootFS
if [ ! -x "$ROOTFS/usr/bin/env" ]; then
    echo "[PocketX86] ERRO: Debian RootFS inválido."
    exit 1
fi

# Verificar jogo
EXE="${1:-}"

if [ -z "$EXE" ] || [ ! -f "$EXE" ]; then
    echo "[PocketX86] ERRO: Arquivo EXE não encontrado."
    exit 1
fi

mkdir -p "$PREFIX"

export PROOT_TMP_DIR="${PROOT_TMP_DIR:-$HOME_DIR/proot-tmp}"
mkdir -p "$PROOT_TMP_DIR"

echo "[PocketX86] PRoot encontrado."
echo "[PocketX86] RootFS encontrado."
echo "[PocketX86] Preparando Wine..."

# Executar dentro do Debian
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
    WINEPREFIX=/prefix \
    BOX64_LOG=0 \
    /bin/sh -c '
        if ! command -v box64 >/dev/null 2>&1; then
            echo "[PocketX86] ERRO: Box64 não encontrado."
            exit 1
        fi

        if ! command -v wine >/dev/null 2>&1; then
            echo "[PocketX86] ERRO: Wine não encontrado."
            exit 1
        fi

        exec box64 wine "/game/'"$GAME_NAME"'"
    '
