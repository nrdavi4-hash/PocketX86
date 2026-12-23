#!/system/bin/sh
set -eu
HERE="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
. "$HERE/common.sh"

[ "$#" -ge 1 ] || fail "Uso: run-exe.sh /caminho/arquivo.exe [argumentos...]"
EXE="$1"
shift
[ -f "$EXE" ] || fail "EXE não encontrado: $EXE"
case "$EXE" in *.exe|*.EXE) ;; *) fail "O arquivo informado não parece ser .exe" ;; esac

require_exec "$BOX64"
require_exec "$WINE"
[ -d "$ROOTFS" ] || fail "Rootfs glibc ausente: $ROOTFS"

mkdir -p "$PREFIX" "$APP_HOME/tmp" "$APP_HOME/home"
export WINEPREFIX="$PREFIX"
export HOME="$APP_HOME/home"
export TMPDIR="$APP_HOME/tmp"
export PATH="$APP_HOME/bin:$APP_HOME/wine/bin:$PATH"
export BOX64_LOG="${BOX64_LOG:-1}"
export BOX64_DYNAREC="${BOX64_DYNAREC:-1}"
export WINEDEBUG="${WINEDEBUG:--all}"

# O launcher do PocketX86 deve iniciar este script dentro do mecanismo
# de rootfs/chroot/proot compatível já configurado pelo app. Não é um chroot
# autônomo: Android não fornece glibc nem loader Linux por padrão.
export LD_LIBRARY_PATH="$APP_HOME/lib:$APP_HOME/wine/lib:${LD_LIBRARY_PATH:-}"

if [ ! -f "$PREFIX/system.reg" ]; then
  log "Criando prefixo Wine 64-bit..."
  WINEARCH=win64 "$BOX64" "$WINE" wineboot --init
fi

log "Iniciando: $EXE"
exec "$BOX64" "$WINE" "$EXE" "$@"
