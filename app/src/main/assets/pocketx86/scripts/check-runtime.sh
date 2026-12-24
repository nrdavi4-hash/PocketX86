
#!/system/bin/sh

set -u

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
. "$SCRIPT_DIR/common.sh"

echo "=== POCKETX86 ==="
echo "Arquitetura do Android: ARM64"
echo "RootFS: $PX_ROOTFS"
echo "PRoot: $PX_PROOT"
echo "Box64: $PX_BOX64_GUEST"
echo "Wine: $PX_WINE_GUEST"

echo
echo "=== BIBLIOTECAS ==="

for DIR in lib usr/lib opt/wine; do
    if [ -d "$PX_ROOTFS/$DIR" ]; then
        echo "[OK] $DIR"
    else
        echo "[FALTA] $DIR"
    fi
done

echo
echo "Verificação estrutural concluída."
