#!/bin/bash
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8

log() { echo "[Box64] $*"; }

# 1) DNS (causa do seu erro)
if [ -w /etc/resolv.conf ] || [ ! -e /etc/resolv.conf ]; then
  cat > /etc/resolv.conf << 'EOF'
nameserver 8.8.8.8
nameserver 1.1.1.1
nameserver 9.9.9.9
options timeout:2 attempts:3
EOF
fi
# systemd-resolved / stub às vezes quebra em chroot
[ -L /etc/resolv.conf ] && rm -f /etc/resolv.conf && \
  printf 'nameserver 8.8.8.8\nnameserver 1.1.1.1\n' > /etc/resolv.conf || true

# 2) Espera rede
ok=0
for i in 1 2 3 4 5 6 7 8; do
  getent hosts deb.debian.org >/dev/null 2>&1 && ok=1 && break
  ping -c1 -W2 8.8.8.8 >/dev/null 2>&1 && ok=1 && break
  log "Aguardando rede ($i)..."
  sleep 2
done
[ "$ok" = 1 ] || log "Aviso: DNS ainda instável; tentando mesmo assim."

# 3) Fontes Debian (HTTP + HTTPS; evita um único host)
mkdir -p /etc/apt/sources.list.d
cat > /etc/apt/sources.list << 'EOF'
deb http://deb.debian.org/debian trixie main contrib non-free non-free-firmware
deb http://deb.debian.org/debian trixie-updates main contrib non-free non-free-firmware
deb http://security.debian.org/debian-security trixie-security main contrib non-free non-free-firmware
EOF

# 4) apt com retry
apt_retry() {
  local n=0
  until "$@"; do
    n=$((n+1))
    [ "$n" -ge 5 ] && return 1
    log "apt falhou, retry $n..."
    sleep $((n*2))
  done
}

apt_retry apt-get update -o Acquire::Retries=5 \
  -o Acquire::http::Timeout=30 \
  -o Acquire::ForceIPv4=true

apt_retry apt-get install -y --no-install-recommends \
  ca-certificates curl wget gnupg debian-archive-keyring \
  libc6 libstdc++6 || true

# 5) Box64 (repo de debs ARM64; fallback GitHub)
ARCH="$(dpkg --print-architecture 2>/dev/null || echo arm64)"
if [ "$ARCH" != "arm64" ] && [ "$ARCH" != "aarch64" ]; then
  log "Arquitetura $ARCH — Box64 precisa de ARM64."
fi

install_from_ryan() {
  mkdir -p /etc/apt/keyrings
  wget -qO- https://ryanfortner.github.io/box64-debs/KEY.gpg \
    | gpg --dearmor -o /etc/apt/keyrings/box64-debs.gpg
  echo "deb [signed-by=/etc/apt/keyrings/box64-debs.gpg] https://ryanfortner.github.io/box64-debs/debian ./ " \
    > /etc/apt/sources.list.d/box64.list
  apt_retry apt-get update
  apt_retry apt-get install -y box64-generic-arm || apt-get install -y box64
}

install_from_github() {
  log "Baixando Box64 do GitHub..."
  tmp="$(mktemp -d)"
  cd "$tmp"
  # pega o .deb arm64 mais recente da release (ajuste o nome se a API mudar)
  curl -fsSL "https://api.github.com/repos/ptitSeb/box64/releases/latest" \
    | grep -oE 'https://[^"]+\.deb' | grep -iE 'arm64|aarch64' | head -1 > url.txt || true
  if [ -s url.txt ]; then
    wget -q -O box64.deb "$(cat url.txt)"
    dpkg -i box64.deb || apt-get install -f -y
  else
    log "Sem .deb na release; instale compilando (cmake/make) se precisar."
    return 1
  fi
  cd /
  rm -rf "$tmp"
}

if ! command -v box64 >/dev/null 2>&1; then
  install_from_ryan || install_from_github || {
    log "FALHOU: veja a mensagem acima"
    exit 100
  }
fi

command -v box64 >/dev/null
box64 --version || true
log "Box64 OK"
exit 0
