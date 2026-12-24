
#!/bin/sh

echo "===== DNS ====="
cat /etc/resolv.conf

echo
echo "===== ARQUITETURA ====="
dpkg --print-architecture

echo
echo "===== REPOSITORIOS ====="
cat /etc/apt/sources.list

echo
echo "===== TESTE HTTP DEBIAN ====="
apt-get update \
  -o Debug::Acquire::https=true \
  -o Acquire::Retries=0 \
  2>&1

echo
echo "===== CANDIDATOS ====="
apt-cache policy ca-certificates wget gnupg

echo
echo "===== LISTAS APT ====="
ls -lah /var/lib/apt/lists/

echo
echo "===== FIM ====="
