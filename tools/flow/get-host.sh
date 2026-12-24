#!/bin/bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$1" && cd "$1"
commit=$(sed -n 's/.*local-studio?branch=main#\([0-9a-f]\{40\}\)"/\1/p' "$here/../../kit/Cargo.lock")
zig=0.15.2
case "$(uname -sm)" in
"Linux x86_64")
  eukhe=linux-x64
  compiler=zig-x86_64-linux-$zig
  hash=02aa270f183da276e5b5920b1dac44a63f1a49e55050ebde3aecc9eb82f93239
  ;;
*)
  echo "no host is built on $(uname -sm)" >&2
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
archive=eukhe-${tag#eukhe-v}-$eukhe.tar.gz
get "https://github.com/gildrb/eukhe/releases/download/$tag/$archive" "$archive" "$(awk -v file="$archive" '$2 == file { print $1 }' studio/eukhe.sha256)"
get "https://ziglang.org/download/$zig/$compiler.tar.xz" zig.tar.xz $hash
mkdir -p eukhe && tar xzf "$archive" -C eukhe && tar xJf zig.tar.xz
(cd studio && PATH="$1/$compiler:$PATH" CARGO_PROFILE_DEV_DEBUG=0 cargo build -p local-studio-host)
mv studio/target/debug/local-studio-host .
mv "$(find eukhe -name eukhe -type f | head -1)" eukhe.bin
rm -rf studio eukhe zig.tar.xz "$archive" "$compiler"
