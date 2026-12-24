#!/bin/sh
# Instala Box64 no rootfs ARM64 (PRoot / PocketX86).
# Uso: sh /scripts/install-box64.sh [commit]
# Nao usa "set -e": aviso de apt nao pode matar o script se o binario existir.

REF="${1:-37a6acf}"
export DEBIAN_FRONTEND=noninteractive
export LANG=C.UTF-8
export LC_ALL=C
export PATH="/usr/local/bin:/usr/bin:/bin:$PATH"

log() { echo "$*"; }

ok_bin() {
    [ -f "$1" ] && [ -r "$1" ] && [ -s "$1" ]
}

place_box64() {
    src="$1"
    if ! ok_bin "$src"; then
        return 1
    fi
    mkdir -p /usr/local/bin /usr/bin
    if [ "$src" != /usr/local/bin/box64 ]; then
        cp -f "$src" /usr/local/bin/box64
    fi
    if [ "$src" != /usr/bin/box64 ]; then
        cp -f "$src" /usr/bin/box64
    fi
    chmod 755 /usr/local/bin/box64 /usr/bin/box64 2>/dev/null || true
    return 0
}

find_box64() {
    for p in /usr/local/bin/box64 /usr/bin/box64 "$(command -v box64 2>/dev/null)"; do
        if ok_bin "$p"; then
            echo "$p"
            return 0
        fi
    done
    return 1
}

finish_ok() {
    bin="$(find_box64)" || bin=""
    if [ -z "$bin" ]; then
        return 1
    fi
    place_box64 "$bin" || true
    /usr/local/bin/box64 -v 2>/dev/null || /usr/bin/box64 -v 2>/dev/null || true
    echo "Box64 OK"
    echo "Box64 instalado em /usr/local/bin/box64 e /usr/bin/box64"
    exit 0
}

# Ja instalado
if find_box64 >/dev/null 2>&1; then
    log "Box64 ja presente."
    finish_ok
fi

# 0) Binario vendido (third_party bindado no PRoot)
for p in \
    /pocketx86/third_party/box64 \
    /pocketx86/third_party/box64/box64 \
    /third_party/box64 \
    /third_party/box64/box64 \
    /opt/box64
do
    if ok_bin "$p"; then
        log "Usando binario precompilado: $p"
        place_box64 "$p"
        finish_ok
    fi
done

if [ "$(uname -m)" != "aarch64" ]; then
    echo "ERRO: este script precisa de ARM64 (aarch64)."
    exit 1
fi

# 1) DNS no chroot
if [ -L /etc/resolv.conf ]; then
    rm -f /etc/resolv.conf
fi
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

# 2) Uma fonte so (evita "configured multiple times")
rm -f /etc/apt/sources.list /etc/apt/sources.list.save
mkdir -p /etc/apt/sources.list.d
# nao apaga box64.list
find /etc/apt/sources.list.d -type f ! -name '*box64*' -delete 2>/dev/null || true

cat > /etc/apt/sources.list.d/debian.sources << 'EOF'
Types: deb
URIs: http://ftp.br.debian.org/debian
Suites: trixie
Components: main contrib non-free non-free-firmware
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg
EOF

apt_update_clean() {
    apt-get clean >/dev/null 2>&1 || true
    rm -rf /var/lib/apt/lists/*
    mkdir -p /var/lib/apt/lists/partial
    apt-get update -o Acquire::ForceIPv4=true -o Acquire::Retries=5
}

if ! apt_update_clean; then
    log "Espelho BR falhou; tentando deb.debian.org..."
    cat > /etc/apt/sources.list.d/debian.sources << 'EOF'
Types: deb
URIs: http://deb.debian.org/debian
Suites: trixie
Components: main contrib non-free non-free-firmware
Signed-By: /usr/share/keyrings/debian-archive-keyring.gpg
EOF
    apt_update_clean || apt-get update --fix-missing || true
fi

apt-get install -y --no-install-recommends ca-certificates curl wget gnupg debian-archive-keyring \
    || apt-get install -y ca-certificates wget gnupg || true

# 3) Repo .deb ARM64
mkdir -p /etc/apt/keyrings
if command -v wget >/dev/null 2>&1; then
    wget -qO- https://ryanfortner.github.io/box64-debs/KEY.gpg 2>/dev/null \
        | gpg --dearmor -o /etc/apt/keyrings/box64-debs.gpg 2>/dev/null || true
fi
if [ -s /etc/apt/keyrings/box64-debs.gpg ]; then
    echo "deb [signed-by=/etc/apt/keyrings/box64-debs.gpg] https://ryanfortner.github.io/box64-debs/debian ./" \
        > /etc/apt/sources.list.d/box64.list
    apt-get update -o Acquire::ForceIPv4=true || true
    apt-get install -y box64-generic-arm || apt-get install -y box64 || true
fi

if find_box64 >/dev/null 2>&1; then
    finish_ok
fi

# 4) .deb direto
tmp="$(mktemp -d 2>/dev/null || echo /tmp/box64deb)"
mkdir -p "$tmp"
cd "$tmp" || true
wget -q -O box64.deb "https://github.com/ryanfortner/box64-debs/raw/master/debian/box64-generic-arm_latest_arm64.deb" \
    || wget -q -O box64.deb "https://ryanfortner.github.io/box64-debs/debian/box64-generic-arm_latest_arm64.deb" \
    || true
if [ -s box64.deb ]; then
    dpkg -i box64.deb || apt-get install -f -y || true
fi
cd / || true
rm -rf "$tmp"

if find_box64 >/dev/null 2>&1; then
    finish_ok
fi

# 5) Compilar (ultimo recurso — lento no celular)
if ! command -v apt-get >/dev/null 2>&1; then
    echo "ERRO: rode dentro de um rootfs Debian ou Ubuntu."
    echo "ERRO: executável Box64 não localizado"
    exit 1
fi

apt-get install -y git cmake make gcc g++ python3 ca-certificates || true

if ! command -v cmake >/dev/null 2>&1 || ! command -v git >/dev/null 2>&1; then
    echo "ERRO: sem cmake/git e sem binario Box64."
    echo "ERRO: executável Box64 não localizado"
    exit 1
fi

SRC=/tmp/box64
rm -rf "$SRC"
if ! git clone --depth 1 https://github.com/ptitSeb/box64.git "$SRC"; then
    git clone https://github.com/ptitSeb/box64.git "$SRC" || {
        echo "ERRO: git clone box64 falhou"
        echo "ERRO: executável Box64 não localizado"
        exit 1
    }
fi
cd "$SRC" || exit 1
git fetch --depth 1 origin "$REF" 2>/dev/null || git fetch origin "$REF" 2>/dev/null || true
git checkout "$REF" 2>/dev/null || true

cmake -S . -B build \
    -D ARM_DYNAREC=ON \
    -D CMAKE_BUILD_TYPE=RelWithDebInfo \
    -D CMAKE_INSTALL_PREFIX=/usr/local

cmake --build build -j2
cmake --install build || true

if [ -x "$SRC/build/box64" ]; then
    place_box64 "$SRC/build/box64"
fi
cd / || true
rm -rf "$SRC"

if find_box64 >/dev/null 2>&1; then
    finish_ok
fi

echo "FALHOU: veja a mensagem acima"
echo "ERRO: executável Box64 não localizado"
exit 100
