
#!/system/bin/sh

# Diretório privado do PocketX86.
POCKETX86_HOME="${POCKETX86_HOME:-$HOME/pocketx86}"

ROOTFS="$POCKETX86_HOME/rootfs"
PREFIX_DIR="$POCKETX86_HOME/prefix"
RUNTIME_DIR="$POCKETX86_HOME/runtime"
PROOT="$RUNTIME_DIR/bin/proot"

log() {
    echo "[PocketX86] $*"
}

fail() {
    echo "[PocketX86] ERRO: $*" >&2
    exit 1
}

require_file() {
    [ -f "$1" ] || fail "Arquivo não encontrado: $1"
}

require_dir() {
    [ -d "$1" ] || fail "Pasta não encontrada: $1"
}

prepare_dirs() {
    mkdir -p "$ROOTFS" "$PREFIX_DIR" "$RUNTIME_DIR"
}
