#!/system/bin/sh
# Copia DLLs do backend selecionado para um prefixo Wine.
# A instalação das DLLs não garante que o driver Vulkan do aparelho funcione.
set -u

PREFIX="${1:?Uso: install-graphics.sh PREFIX DXVK|VKD3D|WINE_D3D}"
BACKEND="${2:-WINE_D3D}"
HOME_DIR="${POCKETX86_HOME:?POCKETX86_HOME não definido}"

SYS64="$PREFIX/drive_c/windows/system32"
SYS32="$PREFIX/drive_c/windows/syswow64"
mkdir -p "$SYS64" "$SYS32"

copy_one() {
    src="$1"
    dst="$2"
    if [ -f "$src" ]; then
        cp -f "$src" "$dst/"
        echo "[OK] $(basename "$src")"
    else
        echo "[AVISO] DLL não encontrada: $src"
    fi
}

case "$BACKEND" in
    DXVK)
        DXVK="$HOME_DIR/dxvk/x64"
        [ -d "$DXVK" ] || { echo "[ERRO] Pasta DXVK ausente: $DXVK" >&2; exit 1; }
        for dll in d3d8.dll d3d9.dll d3d10core.dll d3d11.dll dxgi.dll; do
            copy_one "$DXVK/$dll" "$SYS64"
        done
        ;;
    VKD3D)
        VKD3D="$HOME_DIR/vkd3d/x64"
        DXVK="$HOME_DIR/dxvk/x64"
        [ -d "$VKD3D" ] || { echo "[ERRO] Pasta VKD3D ausente: $VKD3D" >&2; exit 1; }
        # VKD3D-Proton depende do DXGI do DXVK em sua configuração comum.
        [ ! -d "$DXVK" ] || copy_one "$DXVK/dxgi.dll" "$SYS64"
        copy_one "$VKD3D/d3d12.dll" "$SYS64"
        copy_one "$VKD3D/d3d12core.dll" "$SYS64"
        ;;
    WINE_D3D)
        echo "[PocketX86] Mantendo WineD3D."
        ;;
    *)
        echo "[ERRO] Backend desconhecido: $BACKEND" >&2
        exit 2
        ;;
esac
