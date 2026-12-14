#!/bin/sh
# Downloads cloudflared (Apache-2.0, https://github.com/cloudflare/cloudflared) built for Android by Termux
# (GOOS=android, links only bionic libc/libdl/liblog, so DNS goes through Android's resolver) and puts it in
# app/src/main/jniLibs/<abi>/libcloudflared.so. Android extracts lib*.so to nativeLibraryDir, the one place an
# app may exec a binary from. The binaries are not committed to git; run this before building.
set -e
VER="$CLOUDFLARED_VERSION"; [ -z "$VER" ] && VER=2026.12.0
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="$(mktemp -d)"
for pair in aarch64:arm64-v8a x86_64:x86_64 arm:armeabi-v7a; do
  arch=$(echo "$pair" | cut -d: -f1); abi=$(echo "$pair" | cut -d: -f2)
  url="https://packages.termux.dev/apt/termux-main/pool/main/c/cloudflared/cloudflared_"$VER"_"$arch".deb"
  echo "fetch $url"
  curl -fsSL -o "$TMP/$arch.deb" "$url"
  mkdir -p "$ROOT/app/src/main/jniLibs/$abi"
  python3 - "$TMP/$arch.deb" "$ROOT/app/src/main/jniLibs/$abi/libcloudflared.so" <<'PY'
import sys, io, lzma, tarfile
deb, out = sys.argv[1], sys.argv[2]
data = open(deb, "rb").read()
assert data[:8] == b"!<arch>\n"
pos = 8
while pos < len(data):
    name = data[pos:pos+16].decode().strip().rstrip("/"); size = int(data[pos+48:pos+58].decode().strip())
    body = data[pos+60:pos+60+size]; pos += 60 + size + (size & 1)
    if name.startswith("data.tar"):
        raw = lzma.decompress(body) if name.endswith(".xz") else body
        t = tarfile.open(fileobj=io.BytesIO(raw))
        for m in t.getmembers():
            if m.name.endswith("/bin/cloudflared"):
                open(out, "wb").write(t.extractfile(m).read()); print("  ->", out, m.size); sys.exit(0)
sys.exit("cloudflared not found in " + deb)
PY
done
rm -rf "$TMP"
