#!/bin/bash
set -eu
cd "$(dirname "$0")"
data=${PAPER_DATA:-../cicadas-minecraft/local/data}
cp=$(find "$data/libraries" -name '*.jar' | paste -sd:)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir -p build
trail=${PAPERTRAIL_DIR:-../PaperTrail}
javac --release 25 -proc:none -classpath "$cp" -d "$out" src/friends/*.java \
    "$trail"/core/src/main/java/dev/papertrail/*.java \
    "$trail"/paper/src/main/java/dev/papertrail/paper/*.java
jar cf build/SpiderFriends.jar -C "$out" . -C resources .
if [[ ${1:-} == test ]]; then
  javac --release 25 -proc:none -classpath "$cp:$out" -d "$out" test/friends/*.java
  sed 's/main: friends.Friends/main: friends.Probe/' resources/plugin.yml > "$out/plugin.yml"
  cp resources/config.yml "$out/"
  jar cf build/Probe.jar -C "$out" .
fi
