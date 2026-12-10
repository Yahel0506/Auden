#!/usr/bin/env bash
# Packs Automix's engine for a GitHub release and writes app/src/main/assets/automix-engine.json, which pins every
# file's size and SHA-256 so the app keeps only what it expects (see AutomixEngine).
#
#   tools/automix-engine/pack.sh <engine version>
#
# Builds the native libraries (the CMake targets of app/src/main/cpp), strips them, takes ONNX Runtime's library from its
# AAR and writes to build/automix-engine/<version>/: the two models, one `automix-native-<abi>.zip` per ABI holding
# libonnxruntime.so + libbitchord_analysis.so + libbitchord_loopmix.so, and the manifest. Upload those files (not the
# manifest) to a pre-release tagged automix-engine-<version>, never edited afterwards: an installed app knows only the
# URLs it was built with. Then ship the app with the new manifest.
#
# Bump the version whenever a model, ONNX Runtime or anything under native/ or app/src/main/cpp changes. A file that is
# the same in the new version is not downloaded again by phones that have it (see AutomixEngine: files are kept by hash).
set -euo pipefail
version="${1:?engine version, e.g. 2}"
repo="${REPO:-Yahel0506/Auden}"
root="$(cd "$(dirname "$0")/../.." && pwd)"
out="$root/build/automix-engine/$version"
cd "$root"

echo "Building the native libraries..."
./gradlew :app:buildCMakeRelWithDebInfo --console=plain -q

sdk="$(sed -n 's/^sdk.dir=//p' local.properties)"
strip="$(ls "$sdk"/ndk/*/toolchains/llvm/prebuilt/*/bin/llvm-strip | sort -V | tail -1)"
aar="$(find ~/.gradle/caches/modules-2 -name 'onnxruntime-android-*.aar' | sort -V | tail -1)"
[ -n "$aar" ] || { echo "ONNX Runtime's AAR is not in the Gradle cache; build the app once" >&2; exit 1; }
cxx="$(ls -dt app/build/intermediates/cxx/RelWithDebInfo/*/obj | head -1)"

work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
rm -rf "$out"; mkdir -p "$out"
unzip -q "$aar" 'jni/*/libonnxruntime.so' -d "$work"
for abi in arm64-v8a armeabi-v7a x86_64; do
  mkdir -p "$work/lib/$abi"
  cp "$work/jni/$abi/libonnxruntime.so" "$work/lib/$abi/"
  for lib in libbitchord_analysis.so libbitchord_loopmix.so; do
    "$strip" --strip-unneeded -o "$work/lib/$abi/$lib" "$cxx/$abi/$lib"
  done
done
cp app/src/main/assets/beat_this_final0_q8.onnx app/src/main/assets/vocals_umxhq_int8.onnx "$out"/

python3 - "$work" "$out" "$version" "$repo" "$root/app/src/main/assets/automix-engine.json" <<'PY'
import hashlib, json, os, sys, zipfile
work, out, version, repo, manifest = sys.argv[1:6]
def sha(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()
def info(path):
    return {"name": os.path.basename(path), "bytes": os.path.getsize(path), "sha256": sha(path)}
models = [info(os.path.join(out, n)) for n in ("beat_this_final0_q8.onnx", "vocals_umxhq_int8.onnx")]
libs = ["libonnxruntime.so", "libbitchord_analysis.so", "libbitchord_loopmix.so"]
natives = {}
for abi in ("arm64-v8a", "armeabi-v7a", "x86_64"):
    d = os.path.join(work, 'lib', abi)
    archive = os.path.join(out, f"automix-native-{abi}.zip")
    # Fixed timestamps, so the same libraries always make the same archive.
    with zipfile.ZipFile(archive, 'w') as z:
        for lib in libs:
            zi = zipfile.ZipInfo(lib, (2026, 1, 1, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            with open(os.path.join(d, lib), 'rb') as f:
                z.writestr(zi, f.read(), compresslevel=9)
    natives[abi] = {"archive": info(archive), "libs": [dict(info(os.path.join(d, l)), name=l) for l in libs]}
    for entry in natives[abi]["libs"]:
        entry.pop("sha256", None); entry["sha256"] = sha(os.path.join(d, entry["name"]))
doc = {"version": int(version), "repo": repo, "tag": f"automix-engine-{version}", "models": models, "natives": natives}
for path in (manifest, os.path.join(out, "automix-engine.json")):
    with open(path, 'w') as f:
        json.dump(doc, f, indent=2); f.write("\n")
print("engine", version, {a: n["archive"]["bytes"] for a, n in natives.items()})
PY
echo "Upload everything in $out except automix-engine.json to the pre-release automix-engine-$version of $repo."
