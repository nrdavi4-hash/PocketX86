
#!/bin/sh

set -eu

echo "[PocketX86] Instalando Box64..."

export DEBIAN_FRONTEND=noninteractive

apt-get update

apt-get install -y \
    ca-certificates \
    wget \
    gnupg

mkdir -p /usr/share/keyrings

wget -qO- \
    https://Pi-Apps-Coders.github.io/box64-debs/KEY.gpg \
    | gpg --dearmor \
    -o /usr/share/keyrings/box64-archive-keyring.gpg

cat > /etc/apt/sources.list.d/box64.sources <<'EOF'
Types: deb
URIs: https://Pi-Apps-Coders.github.io/box64-debs/debian
Suites: ./
Signed-By: /usr/share/keyrings/box64-archive-keyring.gpg
EOF

echo "[PocketX86] Atualizando repositórios..."

apt-get update

echo "[PocketX86] Instalando Box64 Android..."

apt-get install -y box64-android

echo "[PocketX86] Verificando instalação..."

if ! command -v box64 >/dev/null 2>&1; then
    echo "[PocketX86] ERRO: Box64 não foi instalado."
    exit 1
fi

box64 --version

echo "[PocketX86] Box64 instalado com sucesso!"
