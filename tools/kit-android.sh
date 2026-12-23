#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
out="${KIT_OUT:-$root/apps/android/app/build/kit}"
ndk="${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME to an installed NDK}"
host="$ndk/toolchains/llvm/prebuilt/$(uname -s | tr A-Z a-z)-x86_64/bin"
cd "$root/kit"
for abi in ${ANDROID_ABIS:-arm64-v8a x86_64}; do
  case "$abi" in
  arm64-v8a) triple=aarch64-linux-android ;;
  x86_64) triple=x86_64-linux-android ;;
  *) echo "unknown ABI $abi" >&2; exit 2 ;;
  esac
  upper=$(echo "$triple" | tr a-z- A-Z_)
  env "CARGO_TARGET_${upper}_LINKER=$host/${triple}26-clang" \
    "CARGO_TARGET_${upper}_RUSTFLAGS=-Clink-arg=-Wl,-z,max-page-size=16384" \
    "CC_$(echo "$triple" | tr - _)=$host/${triple}26-clang" \
    "AR_$(echo "$triple" | tr - _)=$host/llvm-ar" \
    cargo ${KIT_CARGO_CONFIG:+--config "$KIT_CARGO_CONFIG"} build --release --lib --target "$triple"
  library="${CARGO_TARGET_DIR:-$root/kit/target}/$triple/release/liblitter_kit.so"
  mkdir -p "$out/jni/$abi"
  cp "$library" "$out/jni/$abi/liblitter_kit.so"
done
cargo ${KIT_CARGO_CONFIG:+--config "$KIT_CARGO_CONFIG"} run --quiet -p litter-bindgen -- generate --metadata-no-deps "$library" --language kotlin --no-format --config "$root/apps/android/app/uniffi.toml" --out-dir "$out/kotlin"
