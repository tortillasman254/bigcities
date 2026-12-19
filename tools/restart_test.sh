#!/bin/sh
# Rebuild the jar and restart the isolated test server (testserver/). Usage: tools/restart_test.sh [wipe]
cd "$(dirname "$0")/.."
export JAVA_HOME="/c/Program Files/Java/jdk-17"
python -I tools/rcon.py "stop" 25577 test >/dev/null 2>&1; sleep 6
./gradlew build --console=plain 2>&1 | grep -E "error:|BUILD" -A3
cp build/libs/bigcities-1.0.0.jar testserver/mods/
if [ "$1" = "wipe" ]; then rm -rf testserver/world testserver/bigcities_maps; fi
cd testserver && (nohup ./start.sh > server.log 2>&1 &)
for i in $(seq 1 90); do sleep 2; grep -q "Done (" server.log 2>/dev/null && break; done
grep -E "Done \(|ERROR" server.log | head -3
