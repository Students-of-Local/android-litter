#!/bin/bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$1/engine" && cd "$1"
commit=$(sed -n 's/.*local-studio?branch=main#\([0-9a-f]\{40\}\)"/\1/p' "$here/../../kit/Cargo.lock")
system=$(uname -sm)
case "$system" in
"Linux x86_64")
  engine=linux-x64
  zig=zig-x86_64-linux-0.15.2
  hash=02aa270f183da276e5b5920b1dac44a63f1a49e55050ebde3aecc9eb82f93239
  ;;
"Darwin arm64")
  engine=darwin-arm64
  zig=zig-aarch64-macos-0.15.2
  hash=3cc2bab367e185cdfb27501c4b30b1b0653c28d9f73df8dc91488e66ece5fa6b
  ;;
*)
  echo "no host is built on $system" >&2
  exit 2
  ;;
esac

get() {
  curl -fsSL "$1" -o "$2"
  echo "$3  $2" | shasum -a 256 -c -
}

git clone -q https://github.com/Students-of-Local/local-studio studio
git -C studio checkout -q "$commit"
tag=$(sed -n 's/^eukhe-client = .*tag = "\([^"]*\)".*/\1/p' studio/Cargo.toml)
archive=eukhe-${tag#eukhe-v}-$engine.tar.gz
get "https://github.com/gildrb/eukhe/releases/download/$tag/$archive" "$archive" "$(awk -v file="$archive" '$2 == file { print $1 }' studio/eukhe.sha256)"
tar xzf "$archive" -C engine
get "https://ziglang.org/download/0.15.2/$zig.tar.xz" zig.tar.xz $hash
tar xJf zig.tar.xz
export PATH="$PWD/$zig:$PATH" CARGO_PROFILE_DEV_DEBUG=0
cd studio
if [ "$system" = "Darwin arm64" ]; then
  nu=nu-0.117.0-aarch64-apple-darwin
  get "https://github.com/nushell/nushell/releases/download/0.117.0/$nu.tar.gz" nu.tar.gz 1d0e642ef3bff22113a82749a0fa24a0126f4fea0db46a5909e56e94a4b57527
  tar xzf nu.tar.gz
  PATH="$("$nu/nu" macos/zig.nu | tail -1):$PATH"
fi
cargo build -p local-studio-host
cp target/debug/local-studio-host ..
cd ..
rm -rf studio "$zig" zig.tar.xz "$archive"
