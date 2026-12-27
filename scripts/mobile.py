#!/usr/bin/env python3
"""Install the optional Bedrock bridge while Paper is stopped."""
import argparse
import hashlib
import json
import re
import uuid
from setup import ROOT, download_plugins


def config(host):
    if not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9.-]{0,251}[A-Za-z0-9]', host):
        raise ValueError('Expected an IPv4 address or public DNS name without port')
    return f"""bedrock:
  port: 19132
  transport: both
  webrtc-port: 19133
  clone-remote-port: false
  signaling:
    mode: builtin
    advertise-addresses: ["{host}:19133"]
    stun-discovery: false
java:
  auth-type: floodgate
gameplay:
  server-name: DuckCatMine
log-player-ip-addresses: false
config-version: 12
"""


def install(host):
    plugins = ROOT / 'data/plugins'
    geyser = plugins / 'Geyser-Spigot/config.yml'
    floodgate = plugins / 'floodgate/config.yml'
    settings = config(host)
    if not (ROOT / 'data/server.properties').is_file():
        raise RuntimeError('Start DuckCatMine once, then stop Paper first')
    properties = (ROOT / "data/server.properties").read_text().splitlines()
    if not {"online-mode=true", "white-list=true"}.issubset(properties):
        raise RuntimeError("Enable online mode and the whitelist first")
    pins = {item["filename"]: item["sha512"] for item in json.loads((ROOT / "mobile.lock.json").read_text())}
    for jar in plugins.glob('*.jar'):
        if jar.name in pins and hashlib.sha512(jar.read_bytes()).hexdigest() == pins[jar.name]:
            continue
        if jar.name.lower().startswith(('geyser', 'floodgate', 'viaversion')):
            raise RuntimeError(f'Check existing plugin before installation: {jar.name}')
    if geyser.exists() or floodgate.exists():
        raise RuntimeError('Existing mobile configuration, refusing to overwrite')
    download_plugins('mobile.lock.json')
    for path, content in [(geyser, settings), (floodgate, """key-file-name: key.pem
username-prefix: "."
replace-spaces: true
disconnect:
  invalid-key: Please connect through the official Geyser
  invalid-arguments-length: Expected {} arguments, got {}. Is Geyser up-to-date?
player-link:
  enabled: false
  require-link: false
  enable-own-linking: false
  allowed: false
  type: sqlite
  link-code-timeout: 300
  enable-global-linking: false
metrics:
  enabled: false
  uuid: {metrics_id}
config-version: 3
""".replace("{metrics_id}", str(uuid.uuid4())))]:
        path.parent.mkdir(mode=0o700, exist_ok=True)
        path.write_text(content, encoding='utf-8')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('host')
    install(parser.parse_args().host)
