
#!/system/bin/sh

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
. "$SCRIPT_DIR/common.sh"

echo "===== POCKETX86 DIAGNOSTICO ====="

echo "Diretorio: $POCKETX86_HOME"

[ -x "$PROOT" ] \
    && echo "[OK] PRoot encontrado" \
    || echo "[FALTA] PRoot: $PROOT"

[ -x "$ROOTFS/usr/bin/env" ] \
    && echo "[OK] RootFS ARM64 encontrado" \
    || echo "[FALTA] RootFS ARM64"

[ -x "$ROOTFS/usr/bin/box64" ] \
    && echo "[OK] Box64 encontrado" \
    || echo "[FALTA] Box64"

[ -x "$ROOTFS/opt/wine/bin/wine" ] \
    && echo "[OK] Wine encontrado" \
    || echo "[FALTA] Wine"

[ -d "$PREFIX_DIR" ] \
    && echo "[OK] Pasta de prefixo encontrada" \
    || echo "[FALTA] Pasta de prefixo"

echo "===== FIM DO DIAGNOSTICO ====="
