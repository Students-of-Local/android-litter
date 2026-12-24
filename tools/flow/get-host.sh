#!/bin/bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$1/engine" && cd "$1"
commit=$(sed -n 's/.*local-studio?branch=main#\([0-9a-f]\{40\}\)"/\1/p' "$here/../../kit/Cargo.lock")
zig=zig-x86_64-linux-0.15.2

get() {
  curl -fsSL "$1" -o "$2"
  echo "$3  $2" | sha256sum -c -
}

git clone -q https://github.com/Students-of-Local/local-studio studio
git -C studio checkout -q "$commit"
tag=$(sed -n 's/^eukhe-client = .*tag = "\([^"]*\)".*/\1/p' studio/Cargo.toml)
archive=eukhe-${tag#eukhe-v}-linux-x64.tar.gz
get "https://github.com/gildrb/eukhe/releases/download/$tag/$archive" "$archive" "$(awk -v file="$archive" '$2 == file { print $1 }' studio/eukhe.sha256)"
tar xzf "$archive" -C engine
get "https://ziglang.org/download/0.15.2/$zig.tar.xz" zig.tar.xz 02aa270f183da276e5b5920b1dac44a63f1a49e55050ebde3aecc9eb82f93239
tar xJf zig.tar.xz
export PATH="$PWD/$zig:$PATH" CARGO_PROFILE_DEV_DEBUG=0
cd studio
cargo build -p local-studio-host
cp target/debug/local-studio-host ..
cd ..
rm -rf studio "$zig" zig.tar.xz "$archive"
