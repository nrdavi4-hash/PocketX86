
#!/bin/sh
set -eu

echo "[PocketX86] Corrigindo repositórios Debian..."

export DEBIAN_FRONTEND=noninteractive

# Remove a fonte duplicada antiga.
if [ -f /etc/apt/sources.list.d/debian.sources ]; then
    mv /etc/apt/sources.list.d/debian.sources \
       /etc/apt/sources.list.d/debian.sources.bak
fi

# Configura os repositórios oficiais.
cat > /etc/apt/sources.list <<'EOF'
deb https://deb.debian.org/debian trixie main
deb https://deb.debian.org/debian trixie-updates main
deb https://security.debian.org/debian-security trixie-security main
EOF

echo "[PocketX86] Atualizando listas..."

apt-get update -o Acquire::Retries=3

echo "[PocketX86] Verificando pacotes..."

apt-cache policy ca-certificates wget gnupg

apt-get install -y ca-certificates wget gnupg

echo "[PocketX86] Instalando chave do Box64..."

mkdir -p /usr/share/keyrings

wget -qO /tmp/box64-key.gpg \
    https://Pi-Apps-Coders.github.io/box64-debs/KEY.gpg

gpg --dearmor --yes \
    -o /usr/share/keyrings/box64-archive-keyring.gpg \
    /tmp/box64-key.gpg

cat > /etc/apt/sources.list.d/box64.sources <<'EOF'
Types: deb
URIs: https://Pi-Apps-Coders.github.io/box64-debs/debian
Suites: ./
Signed-By: /usr/share/keyrings/box64-archive-keyring.gpg
EOF

echo "[PocketX86] Atualizando repositório Box64..."

apt-get update -o Acquire::Retries=3

echo "[PocketX86] Instalando Box64..."

apt-get install -y box64-android

echo "[PocketX86] Verificando instalação..."

box64 --version

echo "[PocketX86] Box64 instalado!"
