
#!/system/bin/sh

POCKETX86_HOME="${POCKETX86_HOME:-$HOME/pocketx86}"

ROOTFS="$POCKETX86_HOME/runtime/rootfs"
BIN="$POCKETX86_HOME/runtime/bin"
WINE="$ROOTFS/opt/wine/bin/wine"
BOX64="$ROOTFS/usr/bin/box64"
PROOT="$BIN/proot"

export POCKETX86_HOME ROOTFS BIN WINE BOX64 PROOT

GAME_DIR="$POCKETX86_HOME/games"
PREFIX_DIR="$POCKETX86_HOME/prefixes/default"

mkdir -p "$GAME_DIR" "$PREFIX_DIR"
