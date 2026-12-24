
#!/system/bin/sh

# ==========================================
# PocketX86 - Windows EXE Launcher
# PRoot + ARM64 + Box64 + Wine
# DXVK / VKD3D / WineD3D
# ==========================================

set -u

SCRIPT_DIR="$(dirname "$0")"

. "$SCRIPT_DIR/common.sh"

log() {
    echo "[PocketX86] $*"
}

fail() {
    echo "[PocketX86] ERRO: $*" >&2
    exit 1
}

EXE_HOST="${1:?Uso: run-exe.sh /caminho/jogo.exe}"

[ -f "$EXE_HOST" ] || fail "Executável não encontrado."

GAME_DIR="${POCKETX86_GAME_DIR:-$(dirname "$EXE_HOST")}"
GAME_NAME="${POCKETX86_GAME_NAME:-$(basename "$EXE_HOST")}"

PREFIX="${POCKETX86_PREFIX:-$POCKETX86_HOME/prefixes/default}"

BACKEND="${POCKETX86_GRAPHICS:-WINE_D3D}"

[ "${POCKETX86_DXVK:-0}" = "1" ] && BACKEND="DXVK"
[ "${POCKETX86_VKD3D:-0}" = "1" ] && BACKEND="VKD3D"

[ -d "$GAME_DIR" ] || fail "Pasta do jogo não encontrada."

mkdir -p "$PREFIX" || fail "Falha ao criar prefixo."

mkdir -p "$PX_ROOTFS/mnt/game"
mkdir -p "$PX_ROOTFS/mnt/prefix"

# ------------------------------------------
# Verificar arquitetura do executável
# ------------------------------------------

log "Verificando executável..."

if [ "$(dd if="$EXE_HOST" bs=1 count=2 2>/dev/null)" != "MZ" ]; then
    fail "Arquivo não possui assinatura Windows PE."
fi

# ------------------------------------------
# Inicializar prefixo Wine
# ------------------------------------------

if [ ! -f "$PREFIX/system.reg" ]; then

    log "Inicializando prefixo Wine..."

    "$PX_PROOT" \
        -0 \
        -r "$PX_ROOTFS" \
        -b /dev \
        -b /proc \
        -b "$PREFIX:/mnt/prefix" \
        /usr/bin/env \
        HOME=/root \
        WINEPREFIX=/mnt/prefix \
        WINEARCH=win64 \
        "$PX_BOX64_GUEST" \
        "$PX_WINE_GUEST" \
        wineboot -u

    STATUS=$?

    [ "$STATUS" -eq 0 ] || fail "Falha ao inicializar Wine."

fi

# ------------------------------------------
# Instalar backend gráfico
# ------------------------------------------

log "Configurando gráficos: $BACKEND"

if [ -f "$SCRIPT_DIR/install-graphics.sh" ]; then

    "$SCRIPT_DIR/install-graphics.sh" \
        "$PREFIX" \
        "$BACKEND" || fail "Falha ao instalar backend gráfico."

fi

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

# ------------------------------------------
# Preparar execução
# ------------------------------------------

EXE_GUEST="/mnt/game/$GAME_NAME"

log "Preparando ambiente Windows..."
log "Jogo: $GAME_NAME"
log "Backend: $BACKEND"

# ------------------------------------------
# Iniciar PRoot + Box64 + Wine
# ------------------------------------------

log "Iniciando jogo..."

exec "$PX_PROOT" \
    -0 \
    -r "$PX_ROOTFS" \
    -b /dev \
    -b /proc \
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
    "$PX_BOX64_GUEST" \
    "$PX_WINE_GUEST" \
    "$EXE_GUEST"
