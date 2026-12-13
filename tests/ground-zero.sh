#!/usr/bin/env bash
# Run in a disposable local installation. The plugin self-test edits blocks and containers.
set -euo pipefail
cd "$(dirname "$0")/.."
if ! docker compose config --format json | python3 -c '
import json,sys,pathlib
c=json.load(sys.stdin)
mc=c["services"]["minecraft"]
assert c["name"]=="duckcatmine-stage"
assert c["services"]["panel"]["environment"]["PUBLIC_ORIGIN"]=="http://127.0.0.1:18080"
assert mc["ports"] and all(p["host_ip"]=="127.0.0.1" for p in mc["ports"])
assert next(p["source"] for p in mc["volumes"] if p["target"]=="/data")==str(pathlib.Path.cwd()/"data")
'; then
  echo 'Ground Zero checks require the isolated local stack.' >&2
  exit 1
fi

run_gz() {
  local text
  text=$(docker compose exec -T minecraft rcon-cli "apocalypse admin $*")
  printf '%s\n' "$text"
  if [[ "$text" == *DCAPO_ERROR* ]]; then exit 1; fi
}
for _ in {1..90}; do
  if docker compose exec -T minecraft rcon-cli list 2>/dev/null | grep -q "players online"; then break; fi
  sleep 2
done
if [[ ! -d data/world/dimensions/minecraft/ground_zero ]]; then
  run_gz world create
  run_gz enable
fi
run_gz status
result=$(run_gz selftest) || { echo "$result"; exit 1; }
echo "$result"
[[ "$result" == *"Autotest réussi"* ]]
