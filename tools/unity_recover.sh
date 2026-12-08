#!/usr/bin/env bash
set -euo pipefail
game="$(realpath "$1")"
out="$(realpath -m "$2")"
bin="$(realpath "$3")"
[[ ! -e "$out" ]] || { echo "Output directory must not exist"; exit 1; }
mkdir -p "$out"
port=50123
"$bin" --headless --port "$port" --log-path "$out/assetripper.log" > "$out/assetripper.stdout" 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for i in $(seq 1 60); do
  if curl -fsS "http://127.0.0.1:$port/" >/dev/null; then break; fi
  kill -0 "$pid"
  sleep 1
done
curl -fsS --max-time 1800 -X POST --data-urlencode "Path=$game" "http://127.0.0.1:$port/LoadFolder" -o /dev/null
curl -fsS --max-time 3600 -X POST --data-urlencode "Path=$out/export" "http://127.0.0.1:$port/Export/UnityProject" -o /dev/null
for i in $(seq 1 1800); do
  if grep -qiE 'Finished exporting Unity project|Finished post-export' "$out/assetripper.log" 2>/dev/null; then break; fi
  kill -0 "$pid"
  sleep 2
done
grep -qiE 'Finished exporting Unity project|Finished post-export' "$out/assetripper.log"
find "$out/export" -path '*/ProjectSettings/ProjectVersion.txt' -print -quit | grep -q .
printf '%s\n' 'Experimental AssetRipper export. Scripts, scenes and gameplay require manual verification.' > "$out/RECOVERY-STATUS.txt"
