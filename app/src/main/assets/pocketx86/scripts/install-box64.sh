#!/bin/bash
set -u
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export LC_ALL=C

log() { echo "[Box64] $*"; }

# 1. Diretórios base e TMPDIR válido no chroot
mkdir -p /usr/local/bin /usr/local/lib /usr/local/share /usr/local/sbin /tmp /var/tmp
chmod 1777 /tmp /var/tmp
export TMPDIR=/tmp

# Shim de systemctl para ambientes chroot sem systemd
if ! command -v systemctl >/dev/null 2>&1; then
  cat > /usr/local/bin/systemctl << 'EOF'
#!/bin/sh
exit 0
EOF
  chmod +x /usr/local/bin/systemctl
fi

# 2. DNS no chroot
if [ -L /etc/resolv.conf ]; then rm -f /etc/resolv.conf; fi
cat > /etc/resolv.conf << 'EOF'
nameserver 8.8.8.8
nameserver 1.1.1.1
nameserver 9.9.9.9
options timeout:2 attempts:3
EOF

# 3. Configura APT estável
mkdir -p /etc/apt/apt.conf.d
cat > /etc/apt/apt.conf.d/99pocketx86 << 'EOF'
Acquire::Retries "8";
Acquire::http::Timeout "40";
Acquire::https::Timeout "40";
Acquire::ForceIPv4 "true";
Acquire::Check-Valid-Until "false";
Acquire::http::Pipeline-Depth "0";
EOF

rm -f /etc/apt/sources.list /etc/apt/sources.list.save
find /etc/apt/sources.list.d -name '*.list' ! -name 'box64*.list' -delete 2>/dev/null || true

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

apt-get clean || true
rm -rf /var/lib/apt/lists/*
mkdir -p /var/lib/apt/lists/partial

if ! apt-get update -o Acquire::Retries=8 -o Acquire::ForceIPv4=true; then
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
  apt-get update -o Acquire::Retries=8 -o Acquire::ForceIPv4=true || true
fi

if ! apt-get update -o Acquire::ForceIPv4=true >/tmp/apt-up.log 2>&1; then
  if grep -q "unexpected size\|Hash Sum mismatch\|Failed to fetch" /tmp/apt-up.log; then
    log "Repositório inconsistente; usando apenas trixie principal..."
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

# 4. Destrava ca-certificates se estiver quebrado no chroot e instala ferramentas básicas
if dpkg -l 2>/dev/null | grep -q "^iF  ca-certificates"; then
  if [ -f /var/lib/dpkg/info/ca-certificates.postinst ] && [ ! -f /var/lib/dpkg/info/ca-certificates.postinst.bak ]; then
    mv /var/lib/dpkg/info/ca-certificates.postinst /var/lib/dpkg/info/ca-certificates.postinst.bak || true
  fi
  dpkg --configure ca-certificates || true
fi

apt-get install -y --no-install-recommends ca-certificates curl wget gnupg debian-archive-keyring || \
  apt-get install -y ca-certificates wget gnupg || true

if dpkg -l 2>/dev/null | grep -q "^iF  ca-certificates"; then
  if [ -f /var/lib/dpkg/info/ca-certificates.postinst ] && [ ! -f /var/lib/dpkg/info/ca-certificates.postinst.bak ]; then
    mv /var/lib/dpkg/info/ca-certificates.postinst /var/lib/dpkg/info/ca-certificates.postinst.bak || true
  fi
  dpkg --configure --pending || true
fi

# 5. Procura binário box64 local (incluindo pastas third_party/box64) ou .deb dentro da pasta
BOX64_BIN=""
for cand in \
  /third_party/box64/build/box64 \
  /third_party/box64/box64 \
  /root/PocketX86/third_party/box64/build/box64 \
  /root/PocketX86/third_party/box64/box64 \
  /sdcard/PocketX86/third_party/box64/build/box64 \
  /sdcard/PocketX86/third_party/box64/box64 \
  /usr/local/bin/box64 \
  /usr/bin/box64 \
  /bin/box64; do
  if [ -x "$cand" ]; then
    BOX64_BIN="$cand"
    break
  fi
done

# Se existir algum .deb local em third_party/box64, instala ele
if [ -z "$BOX64_BIN" ]; then
  local_deb="$(find / -path "*third_party/box64*" -name "*.deb" 2>/dev/null | head -n 1 || true)"
  if [ -n "${local_deb:-}" ] && [ -s "$local_deb" ]; then
    log "Instalando .deb local: $local_deb"
    dpkg -i "$local_deb" || apt-get install -f -y || true
  fi
fi

# 6. Se ainda não há binário, instala via repo ou baixa .deb oficial
if ! command -v box64 >/dev/null 2>&1 && [ -z "$BOX64_BIN" ]; then
  mkdir -p /etc/apt/keyrings
  rm -f /etc/apt/keyrings/box64-debs.gpg
  if wget -qO- https://ryanfortner.github.io/box64-debs/KEY.gpg | gpg --dearmor -o /etc/apt/keyrings/box64-debs.gpg 2>/dev/null; then
    echo "deb [signed-by=/etc/apt/keyrings/box64-debs.gpg] https://ryanfortner.github.io/box64-debs/debian ./" \
      > /etc/apt/sources.list.d/box64.list
    apt-get update -o Acquire::ForceIPv4=true || true
    apt-get install -y box64-generic-arm || apt-get install -y box64 || true
  fi
fi

if ! command -v box64 >/dev/null 2>&1 && [ -z "$BOX64_BIN" ]; then
  log "Baixando .deb direto do Box64..."
  tmp="$(mktemp -d)"
  cd "$tmp" || exit 100
  wget -q "https://github.com/ryanfortner/box64-debs/raw/master/debian/box64-generic-arm_latest_arm64.deb" -O box64.deb \
    || wget -q "https://ryanfortner.github.io/box64-debs/debian/box64-generic-arm_latest_arm64.deb" -O box64.deb || true
  if [ ! -s box64.deb ]; then
    deburl="$(wget -qO- https://api.github.com/repos/ptitSeb/box64/releases/latest 2>/dev/null \
      | grep -oE 'https://[^"]+\.deb' | grep -iE 'arm64|aarch64' | head -1 || true)"
    [ -n "${deburl:-}" ] && wget -q -O box64.deb "$deburl" || true
  fi
  if [ -s box64.deb ]; then
    dpkg -i box64.deb || apt-get install -f -y || true
  fi
  cd /
  rm -rf "$tmp"
fi

# 7. Localiza o executável final e garante presença em /usr/local/bin e /usr/bin
if [ -z "$BOX64_BIN" ]; then
  if command -v box64 >/dev/null 2>&1; then
    BOX64_BIN="$(command -v box64)"
  else
    BOX64_BIN="$(find / -name "box64" -type f -executable 2>/dev/null | grep -E '/box64$' | head -n 1 || true)"
  fi
fi

if [ -n "${BOX64_BIN:-}" ] && [ -x "$BOX64_BIN" ]; then
  chmod +x "$BOX64_BIN" || true
  [ "$BOX64_BIN" != "/usr/local/bin/box64" ] && ln -sf "$BOX64_BIN" /usr/local/bin/box64 || true
  [ "$BOX64_BIN" != "/usr/bin/box64" ] && ln -sf "$BOX64_BIN" /usr/bin/box64 || true
  log "Executável pronto em: $BOX64_BIN"
  "$BOX64_BIN" --version || true
  log "Box64 OK"
  exit 0
fi

log "FALHOU: executável box64 não encontrado"
exit 100
