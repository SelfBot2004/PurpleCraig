#!/usr/bin/env bash
set -euo pipefail
p="${RUNNER_TEMP:?}/purple-fixture"
python3 scripts/owned-hls-qa.py serve > "$p/server.log" 2>&1 &
pid=$!
trap 'echo "Local synthetic server activity:"; grep -E "synthetic\.m3u8|unavailable\.m3u8|frame[0-9]{3}\.ts" "$p/server.log" | tail -40 || true; kill "$pid" 2>/dev/null || true' EXIT
sleep 1
kill -0 "$pid"
apk="$(find build/outputs/apk/debug -name '*.apk' -type f -print -quit)"
test -f "$apk"
python3 scripts/owned-hls-qa.py smoke "$apk"

grep -Eq '"GET /unavailable\.m3u8 HTTP/[^ ]+" 404 ' "$p/server.log"
