#!/bin/bash
set -eu
cd "$(dirname "$0")"
data=${PAPER_DATA:-../cicadas-minecraft/local/data}
cp=$(find "$data/libraries" -name '*.jar' | paste -sd:)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir -p build
javac --release 25 -proc:none -classpath "$cp" -d "$out" src/friends/*.java
jar cf build/SpiderFriends.jar -C "$out" . -C resources .
