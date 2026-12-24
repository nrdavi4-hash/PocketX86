#!/bin/sh
# Compila e instala o Box64 DENTRO do rootfs (Debian/Ubuntu ARM64).
# Uso: sh install-box64.sh [commit-ou-tag]
set -eu

# Padrao: mesmo commit do submodulo do PocketX86
REF="${1:-37a6acf}"
SRC=/tmp/box64

if [ "$(uname -m)" != "aarch64" ]; then
    echo "ERRO: este script precisa de ARM64 (aarch64)."
    exit 1
fi

if ! command -v apt-get >/dev/null 2>&1; then
    echo "ERRO: rode dentro de um rootfs Debian ou Ubuntu."
    exit 1
fi

export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y git cmake make gcc g++ python3 ca-certificates

rm -rf "$SRC"
git clone https://github.com/ptitSeb/box64.git "$SRC"
cd "$SRC"
git checkout "$REF"

cmake -S . -B build \
    -D ARM_DYNAREC=ON \
    -D CMAKE_BUILD_TYPE=RelWithDebInfo

# 2 tarefas para nao estourar a RAM do celular
cmake --build build -j2
cmake --install build

/usr/local/bin/box64 -v
rm -rf "$SRC"
echo "Box64 instalado em /usr/local/bin/box64"
