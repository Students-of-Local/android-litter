#!/bin/bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$1; host=$2; export EUKHE_BIN=$3; device=$4
port=18777
mkdir -p "$root/out"
python3 "$here/stub.py" $port > "$root/out/stub.log" 2>&1 &
stub=$!
serving=
trap 'kill $stub $serving 2>/dev/null || true' EXIT

serve() {
  bash "$here/host.sh" "$root" $port "$host" --project "$root/demo" "$@" >> "$root/out/host.log" 2>&1 &
  serving=$!
}

run() {
  xcodebuild -project "$here/../../apps/ios/Litter.xcodeproj" -scheme Litter -destination "id=$device" \
    -derivedDataPath "$here/../../apps/ios/build" -resultBundlePath "$root/out/$1.xcresult" \
    -only-testing:"LitterUITests/HostFlowTests/$1" test-without-building | tee "$root/out/$1.log" | grep -E "Test Case|error:" || true
  grep -q "Test Case.*$1.*passed" "$root/out/$1.log"
}

serve --pair
for _ in $(seq 120); do
  link=$(grep -o '^localstudio://pair[^ ]*' "$root/out/host.log" || true)
  [ -n "$link" ] && grep -q 'connected to the Eukhe daemon' "$root/out/host.log" && break
  sleep 0.5
done
export TEST_RUNNER_LITTER_PAIRING_LINK=$link TEST_RUNNER_LITTER_THREAD_TITLE='Phone check'
run testPairStartContinueAndOpenChanges
kill $serving; wait $serving || true
run testTheSavedThreadReadsWithoutTheComputer
serve
run testTheThreadContinuesOnceTheComputerIsBack
echo "the iPhone flow passed"
