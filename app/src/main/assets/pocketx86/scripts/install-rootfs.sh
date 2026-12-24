
#!/system/bin/sh

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
. "$SCRIPT_DIR/common.sh"

ARCHIVE="$1"

[ -n "$ARCHIVE" ] || fail "Uso: install-rootfs.sh /caminho/rootfs.tar.gz"
require_file "$ARCHIVE"

prepare_dirs

if [ -n "$(ls -A "$ROOTFS" 2>/dev/null)" ]; then
    fail "A pasta rootfs nao esta vazia. Faca backup antes de substituir."
fi

log "Extraindo RootFS ARM64..."
tar -xf "$ARCHIVE" -C "$ROOTFS" || fail "Falha ao extrair RootFS"

[ -x "$ROOTFS/usr/bin/env" ] || \
    fail "Arquivo extraido nao parece ser um RootFS Linux valido."

log "RootFS extraido."
log "Agora sera necessario instalar e validar Box64 e Wine."
