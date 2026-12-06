#!/usr/bin/env bash
# Builds the native library for this machine, compiles the engine, and cross-checks
# random charts against the official Python Swiss Ephemeris binding.
# Needs: JDK 17+, a C compiler, python3, and kotlinc on PATH (or KOTLINC=/path/to/kotlinc).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$ROOT/build/verify"; mkdir -p "$OUT"
N="${1:-25}"
KOTLINC="${KOTLINC:-kotlinc}"
if ! command -v "$KOTLINC" >/dev/null; then
  curl -sSL -o "$OUT/kotlinc.zip" https://github.com/JetBrains/kotlin/releases/download/v2.1.21/kotlin-compiler-2.1.21.zip
  unzip -qo "$OUT/kotlinc.zip" -d "$OUT" && KOTLINC="$OUT/kotlinc/bin/kotlinc"
fi
JH="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
cc -O2 -w -shared -fPIC -I"$JH/include" -I"$JH/include/linux" -I"$ROOT/native" \
   "$ROOT/native/swe_jni.c" "$ROOT"/native/swisseph/{swedate,swehouse,swejpl,swemmoon,swemplan,sweph,swephlib,swecl,swehel}.c \
   -o "$OUT/libswe.so" -lm
"$KOTLINC" "$ROOT/engine/src/main/kotlin" "$ROOT/engine/verify/Dump.kt" -include-runtime -d "$OUT/verify.jar" 2>/dev/null
pip install -q pyswisseph
python3 "$ROOT/engine/verify/verify.py" "$OUT/verify.jar" "$OUT" "$ROOT/app/src/main/assets/ephe" "$N"
