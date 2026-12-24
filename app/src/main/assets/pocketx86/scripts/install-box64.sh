
#!/bin/sh

set -eu

echo "[PocketX86] Preparando repositórios Debian..."

export DEBIAN_FRONTEND=noninteractive

# Verificar arquitetura
ARCH="$(dpkg --print-architecture)"

if [ "$ARCH" != "arm64" ]; then
    echo "[PocketX86] ERRO: arquitetura incompatível: $ARCH"
    exit 1
fi

# Configurar DNS caso esteja ausente
if [ ! -s /etc/resolv.conf ] ||
   ! grep -q "nameserver" /etc/resolv.conf; then

    echo "[PocketX86] Configurando DNS..."

    cat > /etc/resolv.conf <<'EOF'
nameserver 1.1.1.1
nameserver 8.8.8.8
EOF
fi

# Configurar repositórios oficiais Debian Trixie
mkdir -p /etc/apt/sources.list.d

cat > /etc/apt/sources.list <<'EOF'
deb https://deb.debian.org/debian trixie main
deb https://deb.debian.org/debian trixie-updates main
deb https://security.debian.org/debian-security trixie-security main
EOF

echo "[PocketX86] Atualizando índices Debian..."

if ! apt-get update; then
    echo "[PocketX86] ERRO: falha ao atualizar Debian."
    echo "[PocketX86] Verifique internet e DNS."
    exit 2
fi

echo "[PocketX86] Instalando dependências..."

apt-get install -y \
    ca-certificates \
    wget \
    gnupg

echo "[PocketX86] Configurando repositório Box64..."

mkdir -p /usr/share/keyrings

wget -qO /tmp/box64-key.gpg \
    https://Pi-Apps-Coders.github.io/box64-debs/KEY.gpg

gpg --dearmor --yes \
    -o /usr/share/keyrings/box64-archive-keyring.gpg \
    /tmp/box64-key.gpg

rm -f /tmp/box64-key.gpg

cat > /etc/apt/sources.list.d/box64.sources <<'EOF'
Types: deb
URIs: https://Pi-Apps-Coders.github.io/box64-debs/debian
Suites: ./
Signed-By: /usr/share/keyrings/box64-archive-keyring.gpg
EOF

echo "[PocketX86] Atualizando repositório Box64..."

if ! apt-get update; then
    echo "[PocketX86] ERRO: repositório Box64 indisponível."
    exit 3
fi

echo "[PocketX86] Instalando Box64..."

apt-get install -y box64-android

echo "[PocketX86] Verificando instalação..."

if ! command -v box64 >/dev/null 2>&1; then
    echo "[PocketX86] ERRO: executável Box64 não encontrado."
    exit 4
fi

box64 --version

echo "[PocketX86] Box64 instalado com sucesso!"
