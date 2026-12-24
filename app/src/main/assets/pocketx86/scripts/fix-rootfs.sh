
#!/system/bin/sh

set -u

echo "[PocketX86] Corrigindo RootFS..."

HOME_DIR="${POCKETX86_HOME:-}"
ROOTFS="$HOME_DIR/runtime/rootfs"

if [ -z "$HOME_DIR" ]; then
    echo "ERRO: POCKETX86_HOME não definido."
    exit 1
fi

if [ ! -d "$ROOTFS" ]; then
    echo "ERRO: RootFS não encontrado: $ROOTFS"
    exit 1
fi

ENV_FILE="$ROOTFS/usr/bin/env"

if [ ! -e "$ENV_FILE" ]; then
    echo "ERRO: /usr/bin/env não existe."
    exit 1
fi

echo "[1/4] Verificando permissões..."

chmod 755 "$ENV_FILE" 2>/dev/null || {
    echo "ERRO: Não foi possível alterar as permissões."
    exit 1
}

echo "[2/4] Verificando diretórios..."

for DIR in \
    "$ROOTFS/usr" \
    "$ROOTFS/usr/bin" \
    "$ROOTFS/bin" \
    "$ROOTFS/lib" \
    "$ROOTFS/lib64"
do
    if [ -d "$DIR" ]; then
        chmod 755 "$DIR" 2>/dev/null || true
    fi
done

echo "[3/4] Verificando arquivos..."

ls -l "$ENV_FILE"

echo "[4/4] Testando execução..."

if [ -x "$ENV_FILE" ]; then
    echo "Permissão de execução encontrada."
else
    echo "ERRO: /usr/bin/env continua sem execução."
    exit 1
fi

echo "[PocketX86] Verificação concluída."
