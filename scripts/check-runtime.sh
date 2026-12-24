
#!/system/bin/sh

SCRIPT_DIR="$(dirname "$0")"
. "$SCRIPT_DIR/common.sh"

echo "===== POCKETX86 DIAGNOSTIC ====="

check() {
    if [ -e "$1" ]; then
        echo "[OK] $2"
    else
        echo "[MISSING] $2"
    fi
}

check "$PROOT" "PRoot"
check "$ROOTFS/lib" "RootFS"
check "$BOX64" "Box64"
check "$WINE" "Wine"
check "$ROOTFS/usr/lib" "Bibliotecas Linux"

echo "===== END DIAGNOSTIC ====="
