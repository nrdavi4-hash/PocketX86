#!/bin/sh
# Instala o box64-android em Debian/Ubuntu arm64 (proot/chroot no Android)
set -eu
trap '[ $? -eq 0 ] || echo "FALHOU: veja a mensagem acima"' EXIT
export DEBIAN_FRONTEND=noninteractive

[ "$(id -u)" = 0 ] || { echo "Rode como root"; exit 1; }
[ "$(dpkg --print-architecture)" = arm64 ] || { echo "Precisa ser arm64"; exit 1; }

mkdir -p /var/lib/apt/lists/partial /var/cache/apt/archives/partial /etc/apt/trusted.gpg.d
rm -f /etc/apt/sources.list.d/box64.list
APT="apt-get -o APT::Sandbox::User=root -o APT::Update::Error-Mode=any"

$APT update
$APT install -y ca-certificates wget gnupg

wget -qO /tmp/box64.key https://ryanfortner.github.io/box64-debs/KEY.gpg
gpg --batch --yes --dearmor -o /etc/apt/trusted.gpg.d/box64-debs-archive-keyring.gpg /tmp/box64.key
wget -qO /tmp/box64.list https://ryanfortner.github.io/box64-debs/box64.list
mv /tmp/box64.list /etc/apt/sources.list.d/box64.list

$APT update
$APT install -y box64-android

command -v box64
box64 -v
echo "OK: Box64 instalado"
