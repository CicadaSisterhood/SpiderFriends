#!/bin/bash
set -eu
cd "$(dirname "$0")"
./build.sh test
data=${PAPER_DATA:-../cicadas-minecraft/local/data}
dir=$(mktemp -d)
echo "Test server logs in $dir"
mkdir "$dir/plugins"
cp build/Probe.jar "$dir/plugins/"
cp -r "$data"/{eula.txt,cache,libraries,versions,paper-26.4-51.jar} "$dir/"
root=$PWD
cd "$dir"
mkdir config
printf "_version: 32\nentities:\n  activation-range:\n    monsters: 0\n" > config/paper-world-defaults.yml
printf '%s\n' 'server-ip=127.0.0.1' 'server-port=0' 'level-type=minecraft:flat' 'generator-settings={"layers":[{"block":"minecraft:stone","height":5}],"biome":"minecraft:plains"}' 'view-distance=3' 'simulation-distance=3' 'online-mode=false' > server.properties
if [[ -n ${PROTOCOL_JAR:-} ]]; then
  echo '[{"name":"SpiderTester","uuid":"c6a23d4a-3be3-3aff-8705-bbb1195f8833"}]' > whitelist.json
  port=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1])')
  sed -i "s/server-port=0/server-port=$port/" server.properties
  timeout 60 java -XX:ActiveProcessorCount=4 -Xmx1500m -DclientTest=true -jar paper-26.4-51.jar nogui --noconsole >server.log 2>&1 &
  pid=$!
  for i in {1..30}; do grep -q 'Done (' server.log && break; sleep 1; done
  timeout 25 java -cp "$PROTOCOL_JAR" "$root/test/Client.java" "$port" >client.log 2>&1 || tail client.log
  wait "$pid"
  grep 'PASS' server.log || true
  grep -q 'PROBE PASS' server.log
  exit
fi
for pass in 1 2; do
  timeout 120 java -XX:ActiveProcessorCount=4 -Xmx1500m -jar paper-26.4-51.jar nogui --noconsole > "$pass.log" 2>&1 || { tail -30 "$pass.log"; exit 1; }
  grep -o 'PASS.*' "$pass.log" || true
  grep -q 'PROBE PASS' "$pass.log" || { tail -60 "$pass.log"; exit 1; }
done
grep -q "\[teleport\].*state=success .*verticalOffset=0 searchDurationMicros=[0-9]* fallback=true .*previousFailures=2" 1.log
grep -q "state=damage .*damageCause=.* finalDamage=.* healthBefore=.* damageCancelled=false" 1.log
grep -q "state=death .*damageType=" 1.log
grep -q "state=sample .*ticksSinceTeleport=0 lastTeleportDestination=" 1.log
for cause in fall stalagmite; do
  grep -q "state=damage .*ticksSinceTeleport=59 .*damageType=minecraft:$cause .*damageCancelled=true" 1.log
  grep -q "state=damage .*ticksSinceTeleport=60 .*damageType=minecraft:$cause .*damageCancelled=false" 1.log
done
grep -o 'restart persistence' 2.log
