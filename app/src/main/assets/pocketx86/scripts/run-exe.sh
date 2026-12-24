#!/system/bin/sh
# Inicia um EXE x86_64 com PRoot + Box64 + Wine.
set -u
SCRIPT_DIR="$(dirname "$0")"
. "$SCRIPT_DIR/common.sh"

EXE_HOST="${1:?Uso: run-exe.sh /caminho/absoluto/jogo.exe}"
[ -f "$EXE_HOST" ] || px_fail "EXE não encontrado: $EXE_HOST"

GAME_DIR="${POCKETX86_GAME_DIR:-$(dirname "$EXE_HOST")}"
GAME_NAME="${POCKETX86_GAME_NAME:-$(basename "$EXE_HOST")}"
PREFIX="${POCKETX86_PREFIX:-$POCKETX86_HOME/prefixes/default}"
BACKEND="${POCKETX86_GRAPHICS:-WINE_D3D}"

# Compatibilidade com as variáveis atualmente exportadas pelo GameLauncher.java.
[ "${POCKETX86_DXVK:-0}" = "1" ] && BACKEND="DXVK"
[ "${POCKETX86_VKD3D:-0}" = "1" ] && BACKEND="VKD3D"

[ -d "$GAME_DIR" ] || px_fail "Pasta do jogo não encontrada: $GAME_DIR"
mkdir -p "$PREFIX" || px_fail "Não foi possível criar prefixo"

# Bind mount usa caminhos do host. O caminho dentro do RootFS é fixo.
mkdir -p "$PX_ROOTFS/mnt/game" "$PX_ROOTFS/mnt/prefix"

if [ ! -f "$PREFIX/system.reg" ]; then
    echo "[PocketX86] Criando prefixo Wine..."
    "$PX_PROOT" -0 -r "$PX_ROOTFS" \
        -b /dev -b /proc \
        -b "$PREFIX:/mnt/prefix" \
        /usr/bin/env HOME=/root WINEPREFIX=/mnt/prefix WINEARCH=win64 \
        "$PX_BOX64_GUEST" "$PX_WINE_GUEST" wineboot -u
    status=$?
    [ "$status" -eq 0 ] || px_fail "Não foi possível inicializar o prefixo (código $status)"
fi

# Instalação opcional das DLLs do backend selecionado.
if [ -f "$SCRIPT_DIR/install-graphics.sh" ]; then
    POCKETX86_HOME="$POCKETX86_HOME" \
        "$SCRIPT_DIR/install-graphics.sh" "$PREFIX" "$BACKEND" || exit $?
fi

# Caminho do EXE relativo à pasta do jogo, para não depender do caminho host no guest.
EXE_GUEST="/mnt/game/$GAME_NAME"

case "$BACKEND" in
    DXVK)
        OVERRIDES="d3d8,d3d9,d3d10core,d3d11,dxgi=n,b"
        ;;
    VKD3D)
        OVERRIDES="dxgi,d3d12,d3d12core=n,b"
        ;;
    *)
        OVERRIDES=""
        ;;
esac

echo "[PocketX86] Backend: $BACKEND"
echo "[PocketX86] Executável: $GAME_NAME"

exec "$PX_PROOT" -0 -r "$PX_ROOTFS" \
    -b /dev -b /proc \
    -b "$GAME_DIR:/mnt/game" \
    -b "$PREFIX:/mnt/prefix" \
    -w /mnt/game \
    /usr/bin/env \
    HOME=/root \
    WINEPREFIX=/mnt/prefix \
    WINEARCH=win64 \
    WINEDEBUG="${WINEDEBUG:--all}" \
    BOX64_LOG="${BOX64_LOG:-0}" \
    BOX64_DYNAREC="${BOX64_DYNAREC:-1}" \
    WINEDLLOVERRIDES="$OVERRIDES" \
    "$PX_BOX64_GUEST" "$PX_WINE_GUEST" "$EXE_GUEST"
