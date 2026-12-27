#!/usr/bin/env bash
# End-to-end check: start the demo with the agent, call the two pages with deliberate mistakes and
# make sure the map recorded them and spotted the repeated query and HTTP call.  Usage: scripts/smoke-test.sh [agent.jar] [app.jar]
set -euo pipefail
cd "$(dirname "$0")/.."
agent=${1:-agent/target/livemap-agent.jar}
app=${2:-demo/target/demo.jar}
log=$(mktemp)

fail() { echo "FAIL: $1"; tail -40 "$log"; exit 1; }
for port in 8080 8081 7070; do   # otherwise the checks below would talk to some other program
  if (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then fail "port $port is already in use"; fi
done

java -javaagent:"$agent" -jar "$app" > "$log" 2>&1 &
pid=$!
trap 'kill $pid 2>/dev/null || true; wait $pid 2>/dev/null || true' EXIT   # free the ports before leaving

for _ in $(seq 1 90); do
  curl -sf -o /dev/null localhost:8080/products && break
  kill -0 $pid 2>/dev/null || fail "the demo stopped while starting"
  sleep 1
done

curl -sf -o /dev/null localhost:8080/orders/report || fail "GET /orders/report did not answer"
curl -sf -o /dev/null localhost:8080/orders/tracking || fail "GET /orders/tracking did not answer"
sleep 1
events=$(curl -s -m 2 localhost:7070/events || true)   # the stream never ends, so stop after 2 s
grep -q '"name":"GET /orders/report".*"queries":21,' <<<"$events" || fail "the map did not record 21 queries"
grep -q '"name":"GET /orders/tracking".*"calls":6,' <<<"$events" || fail "the map did not record 6 HTTP calls"
grep -q 'ran the same query 20 times' "$log" || fail "no repeated-query warning"
grep -q 'made the same HTTP call 6 times' "$log" || fail "no repeated-call warning"
echo "OK: 21 queries and 6 HTTP calls recorded, both repeats detected"
