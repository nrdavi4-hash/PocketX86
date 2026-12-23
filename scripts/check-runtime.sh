#!/system/bin/sh
set -eu
HERE="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
. "$HERE/common.sh"

log "Verificando estrutura..."
[ -d "$ROOTFS" ] || fail "Rootfs glibc não encontrado: $ROOTFS"
require_exec "$BOX64"
require_exec "$WINE"

if [ -x "$BOX86" ]; then
  log "Box86: encontrado"
else
  log "Box86: não instalado (opcional para o caminho 64-bit)"
fi

[ -d "$PREFIX" ] || log "Prefixo ainda não existe; será criado na primeira inicialização."
if command -v getprop >/dev/null 2>&1; then
  log "Android: $(getprop ro.build.version.release 2>/dev/null || echo desconhecido)"
  log "ABI: $(getprop ro.product.cpu.abi 2>/dev/null || echo desconhecida)"
fi

if command -v vulkaninfo >/dev/null 2>&1; then
  vulkaninfo --summary 2>&1 | head -n 80 || true
else
  log "vulkaninfo não encontrado; não foi possível validar Vulkan."
fi
log "Verificação concluída. Isso não garante compatibilidade de jogos."
