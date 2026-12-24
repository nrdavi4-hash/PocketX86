
#!/system/bin/sh

set -u

ROOT="${1:-}"

if [ -z "$ROOT" ]; then
    echo "ERRO: informe o caminho do RootFS."
    exit 1
fi

echo "================================"
echo " PocketX86 - ROOTFS FIX"
echo "================================"

if [ ! -d "$ROOT" ]; then
    echo "ERRO: RootFS não encontrado:"
    echo "$ROOT"
    exit 1
fi

echo "[1/6] Verificando estrutura..."

if [ ! -e "$ROOT/usr/bin/env" ]; then
    echo "ERRO: /usr/bin/env não existe."
    echo "O RootFS pode estar incompleto ou no caminho errado."
    exit 2
fi

if [ ! -e "$ROOT/bin/sh" ]; then
    echo "ERRO: /bin/sh não existe."
    exit 3
fi

echo "[2/6] Verificando links..."

if [ -L "$ROOT/usr/bin/env" ]; then
    echo "env é um link simbólico."
    ls -l "$ROOT/usr/bin/env"
fi

echo "[3/6] Corrigindo permissões..."

chmod 755 "$ROOT/usr"
chmod 755 "$ROOT/usr/bin"
chmod 755 "$ROOT/bin"

chmod 755 "$ROOT/usr/bin/env"
chmod 755 "$ROOT/bin/sh"

echo "[4/6] Verificando carregador ARM64..."

if [ -e "$ROOT/lib/ld-linux-aarch64.so.1" ]; then
    echo "Carregador ARM64 encontrado."
elif [ -e "$ROOT/lib64/ld-linux-aarch64.so.1" ]; then
    echo "Carregador ARM64 encontrado em lib64."
else
    echo "AVISO: carregador ARM64 não encontrado."
fi

echo "[5/6] Verificando bibliotecas..."

if [ -d "$ROOT/lib" ]; then
    chmod 755 "$ROOT/lib"
fi

if [ -d "$ROOT/usr/lib" ]; then
    chmod 755 "$ROOT/usr/lib"
fi

echo "[6/6] Verificação final..."

ls -l "$ROOT/usr/bin/env"
ls -l "$ROOT/bin/sh"

echo "================================"
echo " VERIFICACAO CONCLUIDA"
echo "================================"
echo "Tente iniciar o PocketX86 novamente."
