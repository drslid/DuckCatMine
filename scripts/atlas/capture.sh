#!/usr/bin/env bash
# Use Paper libraries from an initialized, disposable test installation.
# No source world, server settings, credentials or other plugins enter the export.
set -euo pipefail
runtime=$(realpath "${1:?Usage: capture.sh PAPER_TEST_DATA APOCALYPSE_JAR}")
jar=$(realpath "${2:?Missing DuckCatApocalypse JAR}")
root=$(cd "$(dirname "$0")" && pwd)
grep -qx 'eula=true' "$runtime/eula.txt"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
cp -r "$runtime"/{paper-26.4-65.jar,libraries,versions,eula.txt} "$work/"
mkdir "$work/cache"
cp "$runtime/cache/mojang_26.4.jar" "$work/cache/"
cp "$jar" "$work/input.jar"
cp "$root/AtlasExport.java" "$work/"
cat > "$work/plugin.yml" <<'YAML'
name: AtlasExport
version: '1'
main: org.duckcatmine.apocalypse.scenario.city.AtlasExport
api-version: '26.4'
load: STARTUP
YAML
# The exporter only draws into BlueprintCanvas. It never needs a player or a loaded world.
docker run --rm --network none --hostname localhost --entrypoint bash --user "$(id -u):$(id -g)" -v "$work:/work" -w /work \
    maven:3.9.11-eclipse-temurin-25 -ec '
    mkdir plugins
    javac -proc:none -cp "input.jar:$(find libraries -name "*.jar" -printf "%p:")" -d . AtlasExport.java
    mv input.jar plugins/AtlasExport.jar
    jar uf plugins/AtlasExport.jar plugin.yml org
    timeout 120 java -XX:ActiveProcessorCount=3 -Xmx1G -jar paper-26.4-65.jar --nogui <<<stop >paper.log 2>&1 || {
        cat paper.log >&2
        exit 1
    }
    test -s apartments.json.gz && test -s interiors.json.gz || { cat paper.log >&2; exit 1; }
'
gzip -t "$work"/{apartments,interiors}.json.gz
mv "$work"/{apartments,interiors}.json.gz "$root/"
printf 'AtlasExport · %s/{apartments,interiors}.json.gz\n' "$root"
