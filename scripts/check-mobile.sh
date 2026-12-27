#!/usr/bin/env bash
# Read-only. A healthy Java server can still have a broken Xbox bridge.
set -euo pipefail
mc() { docker compose exec -T minecraft "$@"; }
mc test -s /data/plugins/floodgate/key.pem
mc grep -Fxq 'online-mode=true' /data/server.properties
mc grep -Fxq 'white-list=true' /data/server.properties
mc grep -Eq '^ +auth-type: floodgate' /data/plugins/Geyser-Spigot/config.yml
logs=$(mc grep -Ei 'Geyser-Spigot|floodgate' /data/logs/latest.log)
if grep -Eq 'ERROR|Disabling (floodgate|Geyser-Spigot)' <<<"$logs"; then
    echo 'Check Floodgate and Geyser in data/logs/latest.log' >&2
    exit 1
fi
grep -F 'Enabling floodgate' <<<"$logs"
grep -F 'Started Geyser on UDP port 19132' <<<"$logs"
grep -F 'Built-in signaling started' <<<"$logs" | grep -F 'NetherNet on UDP port 19133'
mc rcon-cli geyser version
