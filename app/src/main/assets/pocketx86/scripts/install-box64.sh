
#!/bin/sh

echo "========== POCKETX86 APT DIAGNOSTIC =========="

echo
echo "===== SISTEMA ====="
cat /etc/os-release 2>&1
dpkg --print-architecture 2>&1

echo
echo "===== DNS ====="
cat /etc/resolv.conf 2>&1

echo
echo "===== SOURCES.LIST ====="
cat /etc/apt/sources.list 2>&1

echo
echo "===== SOURCES.D ====="
ls -la /etc/apt/sources.list.d 2>&1

for file in /etc/apt/sources.list.d/*; do
    [ -f "$file" ] || continue
    echo "===== $file ====="
    cat "$file" 2>&1
done

echo
echo "===== APT UPDATE ====="
apt-get update -o Acquire::Retries=1 2>&1
echo "APT_UPDATE_EXIT=$?"

echo
echo "===== PACKAGE POLICY ====="
apt-cache policy ca-certificates wget gnupg 2>&1

echo
echo "========== FIM =========="
