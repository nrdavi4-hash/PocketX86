#!/system/bin/sh
set -eu

APP_HOME="${POCKETX86_HOME:-$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)}"
ROOTFS="${POCKETX86_ROOTFS:-$APP_HOME/rootfs}"
PREFIX="${WINEPREFIX:-$APP_HOME/prefixes/default}"
BOX64="${BOX64:-$APP_HOME/bin/box64}"
BOX86="${BOX86:-$APP_HOME/bin/box86}"
WINE="${WINE:-$APP_HOME/wine/bin/wine}"

log() { printf '[PocketX86] %s\n' "$*"; }
fail() { printf '[PocketX86] ERRO: %s\n' "$*" >&2; exit 1; }

require_file() {
  [ -f "$1" ] || fail "Arquivo não encontrado: $1"
}
require_exec() {
  [ -x "$1" ] || fail "Binário ausente ou sem permissão de execução: $1"
}
