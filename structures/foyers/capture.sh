#!/usr/bin/env bash
# Only copy the runtime from the disposable installation, never a world or its plugins.
set -euo pipefail
runtime=$(realpath "${1:?Usage: capture.sh PAPER_TEST_DATA APOCALYPSE_JAR OUTPUT}")
jar=$(realpath "${2:?Missing DuckCatApocalypse JAR}")
out=${3:?Missing output directory}
root=$(dirname "$0")
grep -qx 'eula=true' "$runtime/eula.txt"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
cp -r "$runtime"/{paper-26.4-65.jar,libraries,versions,eula.txt} "$work/"
mkdir "$work/cache"
cp "$runtime/cache/mojang_26.4.jar" "$work/cache/"
cp "$jar" "$work/input.jar"
cp "$root/FoyerExport.java" "$work/"
mkdir -p "$work/world/datapacks/foyers"
cp -r "$root"/{pack.mcmeta,data} "$work/world/datapacks/foyers/"
cat > "$work/plugin.yml" <<'YAML'
name: FoyerExport
version: '1'
main: org.duckcatmine.apocalypse.scenario.city.FoyerExport
api-version: '26.4'
load: STARTUP
YAML
docker run --rm --network none --hostname localhost --entrypoint bash --user "$(id -u):$(id -g)" -v "$work:/work" -w /work \
    maven:3.9.11-eclipse-temurin-25 -ec '
    mkdir plugins
    javac -proc:none -cp "input.jar:$(find libraries -name "*.jar" -printf "%p:")" -d . FoyerExport.java
    mv input.jar plugins/FoyerExport.jar
    jar uf plugins/FoyerExport.jar plugin.yml org
    if ! timeout 120 java -XX:ActiveProcessorCount=3 -Xmx1G -jar paper-26.4-65.jar --nogui <<<stop >paper.log 2>&1 ||
            ! test -s foyers.json; then
        grep -A8 -E "Error occurred while enabling|IllegalStateException|Failed to load" paper.log >&2 || tail -40 paper.log >&2
        exit 1
    fi
'
mkdir -p "$out"
mv "$work/foyers.json" "$out/"
