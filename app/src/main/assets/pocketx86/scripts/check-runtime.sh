#!/system/bin/sh
set -u
SCRIPT_DIR="$(dirname "$0")"
. "$SCRIPT_DIR/common.sh"

echo "=== PocketX86 Runtime ==="
echo "PRoot:  $PX_PROOT"
echo "RootFS: $PX_ROOTFS"
echo "Box64:  $PX_BOX64_GUEST"
echo "Wine:   $PX_WINE_GUEST"

for path in \
    "$PX_ROOTFS/lib" \
    "$PX_ROOTFS/usr/lib" \
    "$PX_ROOTFS/opt/wine"
do
    if [ -d "$path" ]; then
        echo "[OK] $path"
    else
        echo "[AVISO] Diretório não encontrado: $path"
    fi
done

echo
echo "Verificação estrutural concluída."
echo "Isso não confirma compatibilidade Vulkan nem execução de jogos."
