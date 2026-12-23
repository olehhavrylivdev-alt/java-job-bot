#!/bin/bash
# Really runs the project: PostgreSQL from compose.yaml, both services from their jars, health checks
# and a restart of core-service. Needs the jars that scripts/check.sh builds.
# It has its own ports and a throwaway database, so a running development setup is not touched.
# Arguments, if any, are a command to run while the services are up, with CORE_URL and AI_URL set.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../../.."

# Set here so that a local .env cannot make Compose and core-service disagree.
export DB_PORT=${VERIFY_DB_PORT:-5499} DB_NAME=jobbot DB_USER=jobbot DB_PASSWORD=jobbot
CORE_PORT=${VERIFY_CORE_PORT:-18080}
AI_PORT=${VERIFY_AI_PORT:-18081}
JAVA=${JAVA_HOME:+$JAVA_HOME/bin/}java

compose=(docker compose -p "jobbot-verify-$DB_PORT" -f compose.yaml -f .claude/skills/verify/compose.verify.yaml)
pids=()

stop() {
  kill "$1" 2> /dev/null || true
  wait "$1" 2> /dev/null || true
}

cleanup() {
  for pid in "${pids[@]}"; do stop "$pid"; done
  "${compose[@]}" down > /dev/null 2>&1 || true
}

fail() { echo "ERROR: $1"; exit 1; }

# Runs with the same DB_PORT share a Compose project, so the cleanup of a second run would remove the
# database of the first. Check before setting the trap. Two runs that start at once are not caught.
[ -z "$("${compose[@]}" ps -q)" ] ||
  fail "another verify run uses this database. If none is running, remove it: docker compose -p jobbot-verify-$DB_PORT down"
trap cleanup EXIT

# start <module> <port>: returns once the health endpoint answers 200, which Actuator does only for UP.
start() {
  local log="$1/target/verify.log" jars=("$1"/target/"$1"-*.jar)
  [ -f "${jars[0]}" ] || fail "no jar for $1, run scripts/check.sh first"
  [ "${#jars[@]}" = 1 ] || fail "several jars in $1/target, delete the old ones"
  if curl -s -m 2 -o /dev/null "http://localhost:$2"; then fail "port $2 is already in use"; fi
  "$JAVA" -jar "${jars[0]}" "--server.port=$2" > "$log" 2>&1 &
  PID=$!
  pids+=("$PID")
  for _ in {1..60}; do
    if health=$(curl -fs -m 2 "http://localhost:$2/actuator/health"); then
      echo "$1 on port $2: $health"
      return
    fi
    kill -0 "$PID" 2> /dev/null || break
    sleep 1
  done
  grep -E "ERROR|Exception|Caused by" "$log" | head -n 20 | cut -c1-300 || true
  fail "$1 did not become healthy, see $log"
}

core_sees_database() {
  [[ $health == *'"db":{"status":"UP"}'* ]] || fail "core-service does not report the database as UP"
}

echo "== PostgreSQL"
"${compose[@]}" up -d --wait

echo "== core-service"
start core-service "$CORE_PORT"
core_sees_database
core_pid=$PID

echo "== core-service again, on the migrated database"
stop "$core_pid"
start core-service "$CORE_PORT"
core_sees_database

echo "== ai-service"
start ai-service "$AI_PORT"

echo "== The application runs"

if [ $# -gt 0 ]; then
  echo "== $*"
  CORE_URL="http://localhost:$CORE_PORT" AI_URL="http://localhost:$AI_PORT" "$@"
fi
