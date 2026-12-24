
#!/system/bin/sh

set -eu

SCRIPT_DIR="$(dirname "$0")"
. "$SCRIPT_DIR/common.sh"

EXE="${1:-}"

if [ -z "$EXE" ]; then
    echo "Uso: run-exe.sh /caminho/jogo.exe"
    exit 1
fi

if [ ! -f "$EXE" ]; then
    echo "Executável não encontrado."
    exit 1
fi

if [ ! -x "$PROOT" ] || [ ! -x "$BOX64" ] || [ ! -x "$WINE" ]; then
    echo "Runtime incompleto. Execute check-runtime.sh."
    exit 1
fi

mkdir -p "$PREFIX_DIR"

exec "$PROOT" \
    -r "$ROOTFS" \
    -b /dev -b /proc -b /sys \
    -b "$POCKETX86_HOME:/pocketx86" \
    /usr/bin/env \
    WINEPREFIX="/pocketx86/prefixes/default" \
    WINEDEBUG=-all \
    /usr/bin/box64 /opt/wine/bin/wine "$EXE"
