#!/bin/bash
set -u
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export LC_ALL=C

log() { echo "[Box64] $*"; }

# Garante diretórios base e TMPDIR válido no chroot
mkdir -p /usr/local/bin /usr/local/lib /usr/local/share /usr/local/sbin /tmp /var/tmp
chmod 1777 /tmp /var/tmp
export TMPDIR=/tmp

# DNS no chroot
if [ -L /etc/resolv.conf ]; then rm -f /etc/resolv.conf; fi
cat > /etc/resolv.conf << 'EOF'
nameserver 8.8.8.8
nameserver 1.1.1.1
nameserver 9.9.9.9
options timeout:2 attempts:3
EOF

mkdir -p /etc/apt/apt.conf.d
cat > /etc/apt/apt.conf.d/99pocketx86 << 'EOF'
Acquire::Retries "8";
Acquire::http::Timeout "40";
Acquire::https::Timeout "40";
Acquire::ForceIPv4 "true";
Acquire::Check-Valid-Until "false";
Acquire::http::Pipeline-Depth "0";
EOF

# Tira o sources.list que duplica o debian.sources
rm -f /etc/apt/sources.list
rm -f /etc/apt/sources.list.save
find /etc/apt/sources.list.d -name '*.list' ! -name 'box64*.list' -delete 2>/dev/null || true

# Um único conjunto de fontes (HTTP estável + security oficial)
mkdir -p /etc/apt/sources.list.d
cat > /etc/apt/sources.list.d/debian.sources << 'EOF'
Types: deb
URIs: http://ftp.br.debian.org/debian
Suites: trixie trixie-updates
Components: main contrib non-free non-free-firmware
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg

Types: deb
URIs: http://security.debian.org/debian-security
Suites: trixie-security
Components: main contrib non-free non-free-firmware
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg
EOF

# Limpa índices corrompidos / dessincronizados
apt-get clean || true
rm -rf /var/lib/apt/lists/*
mkdir -p /var/lib/apt/lists/partial

apt_update() {
  apt-get update -o Acquire::Retries=8 -o Acquire::ForceIPv4=true
}

if ! apt_update; then
  log "Espelho BR falhou; tentando deb.debian.org..."
  cat > /etc/apt/sources.list.d/debian.sources << 'EOF'
Types: deb
URIs: http://deb.debian.org/debian
Suites: trixie trixie-updates
Components: main contrib non-free non-free-firmware
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg

Types: deb
URIs: http://security.debian.org/debian-security
Suites: trixie-security
Components: main contrib non-free non-free-firmware
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg
EOF
  apt-get clean || true
  rm -rf /var/lib/apt/lists/*
  mkdir -p /var/lib/apt/lists/partial
  apt_update || true
fi

# Se security ainda estiver dessincronizado, segue sem ele (Box64 não precisa)
if ! apt-get update -o Acquire::ForceIPv4=true >/tmp/apt-up.log 2>&1; then
  if grep -q "unexpected size\|Hash Sum mismatch\|Failed to fetch" /tmp/apt-up.log; then
    log "Security/espelho inconsistente — desativando security e repetindo..."
    cat > /etc/apt/sources.list.d/debian.sources << 'EOF'
Types: deb
URIs: http://ftp.br.debian.org/debian
Suites: trixie
Components: main contrib non-free non-free-firmware
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg
EOF
    apt-get clean || true
    rm -rf /var/lib/apt/lists/*
    mkdir -p /var/lib/apt/lists/partial
    apt-get update -o Acquire::ForceIPv4=true || apt-get update --fix-missing || true
  fi
fi
cat /tmp/apt-up.log 2>/dev/null || true

apt-get install -y --no-install-recommends ca-certificates curl wget gnupg debian-archive-keyring || \
  apt-get install -y ca-certificates wget gnupg || true

# Contorno caso ca-certificates falhe no postinst dentro do chroot
if dpkg -l 2>/dev/null | grep -q "^iF  ca-certificates"; then
  log "ca-certificates pendente no chroot — aplicando contorno para destravar dpkg..."
  if [ -f /var/lib/dpkg/info/ca-certificates.postinst ] && [ ! -f /var/lib/dpkg/info/ca-certificates.postinst.bak ]; then
    mv /var/lib/dpkg/info/ca-certificates.postinst /var/lib/dpkg/info/ca-certificates.postinst.bak || true
  fi
  dpkg --configure ca-certificates || true
  apt-get install -f -y || true
fi

# Box64 (repo ARM64)
mkdir -p /etc/apt/keyrings
rm -f /etc/apt/keyrings/box64-debs.gpg
if wget -qO- https://ryanfortner.github.io/box64-debs/KEY.gpg | gpg --dearmor -o /etc/apt/keyrings/box64-debs.gpg; then
  echo "deb [signed-by=/etc/apt/keyrings/box64-debs.gpg] https://ryanfortner.github.io/box64-debs/debian ./" \
    > /etc/apt/sources.list.d/box64.list
  apt-get update -o Acquire::ForceIPv4=true || true
  apt-get install -y box64-generic-arm || apt-get install -y box64 || true
fi

if ! command -v box64 >/dev/null 2>&1; then
  log "Repo falhou; tentando .deb direto..."
  tmp="$(mktemp -d)"
  cd "$tmp"
  wget -q "https://github.com/ryanfortner/box64-debs/raw/master/debian/box64-generic-arm_latest_arm64.deb" -O box64.deb \
    || wget -q "https://ryanfortner.github.io/box64-debs/debian/box64-generic-arm_latest_arm64.deb" -O box64.deb || true
  if [ ! -s box64.deb ]; then
    deburl="$(wget -qO- https://api.github.com/repos/ptitSeb/box64/releases/latest \
      | grep -oE 'https://[^"]+\.deb' | grep -iE 'arm64|aarch64' | head -1 || true)"
    [ -n "${deburl:-}" ] && wget -q -O box64.deb "$deburl" || true
  fi
  if [ -s box64.deb ]; then
    dpkg -i box64.deb || apt-get install -f -y
  fi
  cd /
  rm -rf "$tmp"
fi

if command -v box64 >/dev/null 2>&1; then
  box64 --version || true
  log "Box64 OK"
  exit 0
fi

log "FALHOU: veja a mensagem acima"
exit 100
