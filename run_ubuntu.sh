#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
OUT_DIR="out/production/RoundRobinRacingGame"
mkdir -p "$OUT_DIR"

echo "[Build] Compiling Java source files with javac (UTF-8)..."
find src -name "*.java" > sources.list
javac -encoding UTF-8 -d "$OUT_DIR" @sources.list
rm -f sources.list

echo "[Run] Starting Round-Robin Racing Game..."
java -cp "$OUT_DIR" com.aiu.os.rrrace.Main "$@"
