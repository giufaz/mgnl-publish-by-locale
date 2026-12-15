#!/usr/bin/env bash
# Integration tests: builds the module and the demo, starts Magnolia (author + public) on a fresh repository, runs the
# Karate features in features/, then stops Magnolia and removes its data.
#
# Usage: integration-tests/run.sh [--keep] [--reuse [--rebuild]] [Karate options, e.g. --tags=@smoke]
#   --keep     leave Magnolia running afterwards (http://localhost:8064, superuser / superuser)
#   --reuse    run against the Magnolia left running by --keep: no build, no restart; implies --keep
#   --rebuild  with --reuse: build the jars again and restart Magnolia with them, keeping its data
#   --stop     stop the Magnolia left running and remove its data; nothing else
# A Karate tag needs the "=" (--tags=@smoke): Karate reads a separate "@smoke" as a file of arguments.
# Env: MGNL_PORT (8064), MGNL_VERSION (6.4.12), MGNL_SUPERUSER_PASSWORD (superuser), KARATE_VERSION (2.1.4),
#      MVN (Maven command; default: mvn if installed, else Maven in Docker, env/mvn.sh),
#      WARMUP_TIMEOUT (240: seconds the AdminCentral gets to open its first app before the scenarios)
# Needs Docker. The two images are built on first use.
set -euo pipefail
IT="$(cd "$(dirname "$0")" && pwd)"; P="$(cd "$IT/.." && pwd)"
KEEP=false; REUSE=false; REBUILD=false; STOP=false; ARGS=()
for a in "$@"; do
  case "$a" in
    --keep) KEEP=true ;;
    --reuse) REUSE=true; KEEP=true ;;
    --rebuild) REBUILD=true ;;
    --stop) STOP=true ;;
    *) ARGS+=("$a") ;;
  esac
done
PORT="${MGNL_PORT:-8064}"; KV="${KARATE_VERSION:-2.1.4}"; MV="${MGNL_VERSION:-6.4.12}"; WARMUP="${WARMUP_TIMEOUT:-240}"
AUTH="superuser:${MGNL_SUPERUSER_PASSWORD:-superuser}"
W="$IT/.work"
export IT_ENV_DIR="$W/env" IT_DATA_DIR="$W/data" IT_UID="$(id -u)" IT_GID="$(id -g)" MGNL_PORT="$PORT" MGNL_VERSION="$MV"
DC=(docker compose -f "$IT/env/docker-compose.yml")
VERSION="$(sed -n 's#.*<version>\(.*\)</version>.*#\1#p' "$P/pom.xml" | head -1)"

stop() {
  echo "== Stopping Magnolia and removing its data"
  "${DC[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
  rm -rf "$W"
}
if [ "$STOP" = true ]; then stop; exit 0; fi

build() {
  echo "== Building the module"
  if [ -n "${MVN:-}" ]; then read -r -a M <<< "$MVN"; elif command -v mvn >/dev/null; then M=(mvn); else M=("$IT/env/mvn.sh"); fi
  (cd "$P" && "${M[@]}" -q -B clean package)
  mkdir -p "$IT_ENV_DIR/jars"; rm -f "$IT_ENV_DIR"/jars/*.jar
  cp "$P/module/target/mgnl-publish-by-locale-$VERSION.jar" "$P/demo/target/mgnl-publish-by-locale-demo-$VERSION.jar" "$IT_ENV_DIR/jars/"
  cp "$IT/env/entrypoint.sh" "$IT_ENV_DIR/"
}

if [ "$REUSE" = false ]; then
  # One Magnolia at a time on a machine: same port, a lot of memory
  if docker ps --format '{{.Names}}' | grep -qi mgnl; then echo "A Magnolia container is already running:"; docker ps; exit 1; fi
  rm -rf "$W"; mkdir -p "$IT_DATA_DIR"
  build
  echo "== Starting a fresh Magnolia $MV (author + public, port $PORT)"
  "${DC[@]}" build -q
  "${DC[@]}" up -d
elif [ "$REBUILD" = true ]; then
  build
  echo "== Restarting Magnolia with the new jars"
  "${DC[@]}" restart
fi
trap 'if [ "$KEEP" = false ]; then stop; else echo "== Magnolia left running on http://localhost:$PORT (stop: integration-tests/run.sh --stop)"; fi' EXIT

# Both instances answer on the demo's test driver
for ctx in magnoliaAuthor magnoliaPublic; do
  c=000
  for _ in $(seq 1 120); do
    c="$(curl -s -o /dev/null -w '%{http_code}' -u "$AUTH" -X POST -H 'Content-Type: text/plain' --data-binary 'null' \
      "http://localhost:$PORT/$ctx/.rest/pbl-demo/groovy" || true)"
    [ "$c" = 200 ] && break; sleep 5
  done
  [ "$c" = 200 ] || { echo "$ctx did not start (HTTP $c)"; "${DC[@]}" logs --tail 80; exit 1; }
done

RUN_ID="$(date +%Y%m%d_%H%M%S)"
mkdir -p "$IT/reports"
docker build -q -t "pbl-it/karate:$KV" --build-arg KARATE_VERSION="$KV" "$IT/env/karate" >/dev/null
# Karate in its image, in features/ (where karate-config.js is)
karate() {
  docker run --rm -u "$IT_UID:$IT_GID" -e HOME=/tmp --add-host=host.docker.internal:host-gateway \
    -e JAVA_TOOL_OPTIONS="-Dmgnl.base=http://host.docker.internal:$PORT -Dproject.version=$VERSION -Dwarmup.seconds=$WARMUP -Dmgnl.authToken=$(printf %s "$AUTH" | base64 | tr -d '\n') -Dmgnl.user=${AUTH%%:*} -Dmgnl.password=${AUTH#*:}" \
    -v "$IT:/it" -w /it/features "pbl-it/karate:$KV" "$@"
}

# A Magnolia that has just started opens its first app slowly: wait for it here, not in a UI scenario
echo "== Warming up the AdminCentral (up to ${WARMUP}s)"
if ! karate --output "/it/reports/$RUN_ID/warmup" ../warmup/warmup.feature > "$W/warmup.log" 2>&1; then
  echo "== Warm-up failed: the AdminCentral did not open an app within ${WARMUP}s. Scenarios not run."
  echo "   On a slow machine give it more time, e.g.: WARMUP_TIMEOUT=600 integration-tests/run.sh"
  tail -15 "$W/warmup.log"
  exit 1
fi

echo "== Running Karate $KV (report: reports/$RUN_ID)"
set +e
karate --output "/it/reports/$RUN_ID" "${ARGS[@]}" .
RC=$?
set -e

# The module must not log a WARN or an ERROR
LOGS="$(grep -h -E '(^| )(WARN|ERROR) .*(giufaz|localepublishing)' "$IT_DATA_DIR"/author/logs/*.log "$IT_DATA_DIR"/public/logs/*.log 2>/dev/null | sort -u || true)"
if [ -n "$LOGS" ]; then echo "== Module WARN/ERROR in the Magnolia logs:"; echo "$LOGS" | head -20; RC=1; else echo "== Magnolia logs: no WARN/ERROR from the module"; fi
ln -sfn "$RUN_ID" "$IT/reports/latest"
echo "== Karate exit code $RC. Report: $IT/reports/$RUN_ID/karate-summary.html (also reports/latest)"
exit $RC
