#!/usr/bin/env bash
# Puts a packed engine straight onto a debug phone, to try native or model changes without publishing a release.
#
#   ANDROID_SERIAL=<phone> tools/automix-engine/push.sh <engine version> [package]
#
# Run pack.sh first. Installs the phone's own ABI from build/automix-engine/<version>/ into the app's store, the same
# place the download unpacks to, and the app then sees the engine as installed. Needs a debug build (run-as).
set -euo pipefail
version="${1:?engine version}"
pkg="${2:-dev.auden.app.dev}"
root="$(cd "$(dirname "$0")/../.." && pwd)"
src="$root/build/automix-engine/$version"
abi="$(adb shell getprop ro.product.cpu.abi | tr -d '\r')"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
unzip -q "$src/automix-native-$abi.zip" -d "$tmp"
cp "$src"/*.onnx "$tmp"/
python3 - "$src/automix-engine.json" "$abi" "$tmp" "$pkg" <<'PY'
import json, subprocess, sys, os
manifest, abi, tmp, pkg = sys.argv[1:5]
m = json.load(open(manifest))
def push(name, sha):
    dest = f"files/automix/store/{sha[:16]}"
    subprocess.run(["adb", "push", os.path.join(tmp, name), f"/data/local/tmp/{name}"], check=True, stdout=subprocess.DEVNULL)
    subprocess.run(["adb", "shell", "run-as", pkg, "sh", "-c", f"mkdir -p {dest} && cp /data/local/tmp/{name} {dest}/{name}"], check=True)
    subprocess.run(["adb", "shell", "rm", f"/data/local/tmp/{name}"], check=True)
for model in m["models"]: push(model["name"], model["sha256"])
for lib in m["natives"][abi]["libs"]: push(lib["name"], lib["sha256"])
print("pushed", abi)
PY
echo "Restart the app: Automix now finds its engine."
