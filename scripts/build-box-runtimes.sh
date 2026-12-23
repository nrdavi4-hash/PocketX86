#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC="${POCKETX86_UPSTREAM:-$ROOT/upstream}"
OUT="${POCKETX86_OUT:-$ROOT/out}"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
ABI="${ANDROID_ABI:-arm64-v8a}"
API="${ANDROID_API:-26}"

if [[ -z "$NDK" || ! -d "$NDK" ]]; then
  echo "ERRO: defina ANDROID_NDK_HOME para um NDK instalado." >&2
  exit 2
fi
if [[ "$ABI" != "arm64-v8a" && "$ABI" != "armeabi-v7a" ]]; then
  echo "ABI não suportada neste script: $ABI" >&2
  exit 2
fi
if [[ ! -d "$SRC/box64" || ! -d "$SRC/box86" ]]; then
  echo "ERRO: fontes ausentes. Rode scripts/fetch-sources.sh primeiro." >&2
  exit 2
fi

HOST_TAG="linux-x86_64"
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG"
if [[ ! -d "$TOOLCHAIN" ]]; then
  echo "ERRO: toolchain NDK não encontrada em $TOOLCHAIN" >&2
  exit 2
fi
mkdir -p "$OUT"

# O NDK usa clang com sufixo da API. A configuração final depende do CMake
# e das opções suportadas pela revisão upstream baixada.
export CC="$TOOLCHAIN/bin/clang"
export CXX="$TOOLCHAIN/bin/clang++"
export AR="$TOOLCHAIN/bin/llvm-ar"
export RANLIB="$TOOLCHAIN/bin/llvm-ranlib"
export STRIP="$TOOLCHAIN/bin/llvm-strip"
export ANDROID_NDK="$NDK"

build_one() {
  local name="$1"
  local src="$SRC/$name"
  local build="$OUT/build-$name"
  echo "==== Configurando $name ($ABI / API $API) ===="
  cmake -S "$src" -B "$build" -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$ABI" \
    -DANDROID_PLATFORM="android-$API" \
    -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_INSTALL_PREFIX="$OUT/install-$name" \
    -DBUILD_TESTING=OFF
  cmake --build "$build" --parallel 2
  cmake --install "$build" || true
}

build_one box64
# Box86 é para ARM32; só tente compilar se o NDK e o host tiverem ABI de 32 bits.
if [[ "$ABI" == "armeabi-v7a" ]]; then
  build_one box86
else
  echo "Box86 ignorado: este job está configurado para ARM64. Use ABI=armeabi-v7a em ambiente apropriado."
fi

echo "Build concluído (verifique os logs e os artefatos em $OUT)."
echo "A compilação não instala nem integra Wine e não garante execução de jogos."
