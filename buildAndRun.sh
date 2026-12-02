#!/usr/bin/env bash

set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

BUILD_ONLY=false
RUN_ONLY=false
SKIP_CONTRACTS=false
PROFILE="local"

usage() {
  cat <<'EOF'
Usage: ./buildAndRun.sh [options]

Options:
  --build-only       Build and test without starting the application
  --run-only         Start the application without rebuilding
  --skip-contracts   Skip XML contract validation
  --profile local|mock|demo
                     Spring profile (default: local)
  -h, --help         Show this help
EOF
}

while (($# > 0)); do
  case "$1" in
    --build-only) BUILD_ONLY=true ;;
    --run-only) RUN_ONLY=true ;;
    --skip-contracts) SKIP_CONTRACTS=true ;;
    --profile)
      (($# >= 2)) || { echo "Missing value for --profile" >&2; exit 2; }
      PROFILE="$2"
      shift
      ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown option: $1" >&2; usage >&2; exit 2 ;;
  esac
  shift
done

case "$PROFILE" in
  local|mock|demo) ;;
  *) echo "Unknown profile: $PROFILE" >&2; exit 2 ;;
esac

for command in java python3 curl lsof; do
  command -v "$command" >/dev/null 2>&1 || { echo "Missing required command: $command" >&2; exit 1; }
done

if [[ "$BUILD_ONLY" == true && "$RUN_ONLY" == true ]]; then
  echo "--build-only and --run-only cannot be used together." >&2
  exit 2
fi

stop_existing_app() {
  mapfile -t pids < <(lsof -tiTCP:8087 -sTCP:LISTEN | sort -u)
  for pid in "${pids[@]}"; do
    args="$(ps -p "$pid" -o args= || true)"
    if [[ "$args" != *com.nexuspay.destpsp.DestinationPspApplication* ]]; then
      echo "Port 8087 is occupied by a process not recognized as destination-psp (PID $pid)." >&2
      return 1
    fi
    kill -TERM "$pid"
  done
  for _ in $(seq 1 20); do
    [[ -z "$(lsof -tiTCP:8087 -sTCP:LISTEN)" ]] && return 0
    sleep 0.5
  done
  echo "Could not free application port 8087." >&2
  return 1
}

if [[ "$BUILD_ONLY" != true ]]; then
  stop_existing_app
fi

if [[ "$RUN_ONLY" != true ]]; then
  echo "==> Building and testing the Spring service"
  ./gradlew --no-daemon --no-configuration-cache :service:build
  if [[ "$SKIP_CONTRACTS" != true ]]; then
    echo "==> Validating XML contract samples"
    python3 -m pip install --disable-pip-version-check lxml
    python3 contracts/tools/validate.py inbound contracts/samples/*_inbound.xml
    python3 contracts/tools/validate.py outbound contracts/samples/*_outbound.xml
  fi
elif [[ "$SKIP_CONTRACTS" == true ]]; then
  echo "Run-only mode ignores --skip-contracts." >&2
  exit 2
fi

if [[ "$BUILD_ONLY" == true ]]; then
  echo "Build completed successfully."
  exit 0
fi

LOG_DIR="$(mktemp -d /tmp/destination-psp-build-and-run.XXXXXX)"
BACKEND_PID=""
cleanup() {
  if [[ -n "$BACKEND_PID" ]] && kill -0 "$BACKEND_PID" 2>/dev/null; then
    kill "$BACKEND_PID" 2>/dev/null || true
  fi
  [[ -n "$BACKEND_PID" ]] && wait "$BACKEND_PID" 2>/dev/null || true
  rm -rf "$LOG_DIR"
}
trap cleanup EXIT INT TERM

echo "==> Starting destination-psp with profile $PROFILE on http://localhost:8087"
SPRING_PROFILES_ACTIVE="$PROFILE" \
  ./gradlew --no-daemon --no-configuration-cache :service:bootRun \
  >"$LOG_DIR/backend.log" 2>&1 &
BACKEND_PID=$!

for attempt in $(seq 1 120); do
  if ! kill -0 "$BACKEND_PID" 2>/dev/null; then
    echo "Backend exited before becoming ready." >&2
    tail -n 80 "$LOG_DIR/backend.log" >&2
    exit 1
  fi
  if curl --fail --silent --show-error --max-time 2 http://localhost:8087/actuator/health/readiness >/dev/null 2>&1; then
    break
  fi
  if [[ "$attempt" == 120 ]]; then
    echo "Backend did not become ready within 120s." >&2
    tail -n 80 "$LOG_DIR/backend.log" >&2
    exit 1
  fi
  sleep 1
done

echo
echo "Application is running."
echo "  Profile:   $PROFILE"
echo "  Swagger:   http://localhost:8087/swagger-ui/index.html"
echo "  API docs:  http://localhost:8087/v3/api-docs"
echo "  Readiness: http://localhost:8087/actuator/health/readiness"
echo "Press Ctrl+C to stop."
wait "$BACKEND_PID"
