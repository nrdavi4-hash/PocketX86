#!/system/bin/sh
# PocketX86 - uso: run-exe.sh /caminho/do/jogo.exe

: "${POCKETX86_PROOT:?POCKETX86_PROOT nao definido}"
: "${POCKETX86_ROOTFS:?POCKETX86_ROOTFS nao definido}"
: "${POCKETX86_GAME_DIR:?POCKETX86_GAME_DIR nao definido}"
: "${POCKETX86_GAME_NAME:?POCKETX86_GAME_NAME nao definido}"
: "${PROOT_TMP_DIR:?PROOT_TMP_DIR nao definido}"

for f in usr/local/bin/box64 opt/wine/bin/wine64; do
    if [ ! -f "$POCKETX86_ROOTFS/$f" ]; then
        echo "ERRO: falta /$f no rootfs"
        exit 1
    fi
done

exec "$POCKETX86_PROOT" \
    --kill-on-exit --link2symlink -0 \
    -r "$POCKETX86_ROOTFS" \
    -b /dev -b /proc -b /sys \
    -b "$PROOT_TMP_DIR:/tmp" \
    -b "$POCKETX86_GAME_DIR:/game" \
    -w /game \
    /usr/bin/env -i \
        HOME=/root \
        PATH=/usr/local/bin:/usr/bin:/bin \
        TMPDIR=/tmp \
        DISPLAY=127.0.0.1:0 \
        WINEPREFIX=/root/.wine \
        BOX64_PATH=/opt/wine/bin \
        BOX64_LD_LIBRARY_PATH=/opt/wine/lib/wine/x86_64-unix \
        BOX64_LOG=1 \
        GAME="/game/$POCKETX86_GAME_NAME" \
    /bin/sh -c '
        BOX=/usr/local/bin/box64
        WINE=/opt/wine/bin/wine64

        # Primeira execucao: cria o prefixo do Wine
        if [ ! -f "$WINEPREFIX/system.reg" ]; then
            echo "Criando prefixo do Wine..."
            "$BOX" "$WINE" wineboot -i || exit 1
            "$BOX" /opt/wine/bin/wineserver -w
        fi

        # Instala o DXVK (64 bits), se estiver em /opt/dxvk/x64
        if [ -d /opt/dxvk/x64 ]; then
            cp -f /opt/dxvk/x64/*.dll "$WINEPREFIX/drive_c/windows/system32/"
            export WINEDLLOVERRIDES="d3d9,d3d10core,d3d11,dxgi=n,b"
        fi

        echo "Abrindo $GAME"
        exec "$BOX" "$WINE" "$GAME"
    '
