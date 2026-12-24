
#!/system/bin/sh

set -eu

SCRIPT_DIR="$(dirname "$0")"
. "$SCRIPT_DIR/common.sh"

ARCHIVE="${1:-}"

if [ -z "$ARCHIVE" ] || [ ! -f "$ARCHIVE" ]; then
    echo "Uso: install-rootfs.sh /caminho/rootfs-arm64.tar.xz"
    exit 1
fi

mkdir -p "$ROOTFS"

echo "Preparando RootFS ARM64..."

tar -xJf "$ARCHIVE" -C "$ROOTFS"

if [ ! -d "$ROOTFS/usr" ] || [ ! -d "$ROOTFS/lib" ]; then
    echo "RootFS inválido ou incompleto."
    exit 1
fi

echo "RootFS extraído."
echo "Ainda é necessário validar glibc, linker e bibliotecas."
