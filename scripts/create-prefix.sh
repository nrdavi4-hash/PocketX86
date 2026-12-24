
#!/system/bin/sh

set -eu

SCRIPT_DIR="$(dirname "$0")"
. "$SCRIPT_DIR/common.sh"

if [ ! -x "$PROOT" ] || [ ! -x "$BOX64" ] || [ ! -x "$WINE" ]; then
    echo "PRoot, Box64 ou Wine ausente."
    exit 1
fi

mkdir -p "$PREFIX_DIR"

"$PROOT" \
    -r "$ROOTFS" \
    -b /dev -b /proc -b /sys \
    /usr/bin/env \
    WINEPREFIX="/prefix" \
    WINEARCH=win64 \
    /usr/bin/box64 /opt/wine/bin/wine wineboot -u

echo "Solicitação de criação do prefixo concluída."
