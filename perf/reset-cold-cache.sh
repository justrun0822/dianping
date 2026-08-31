#!/usr/bin/env bash
set -euo pipefail

compose=(docker compose -f docker-compose.yml -f docker-compose.perf.yml)
shop_id="${SHOP_ID:-1}"
health_url="${PERF_HEALTH_URL:-http://localhost:18081/actuator/health}"

"${compose[@]}" stop backend >/dev/null
"${compose[@]}" exec -T redis redis-cli DEL \
  "cache:shop:${shop_id}" "lock:shop:${shop_id}" >/dev/null
"${compose[@]}" start backend >/dev/null

for _ in $(seq 1 90); do
  if curl --fail --silent "$health_url" >/dev/null; then
    exit 0
  fi
  sleep 2
done
echo "Backend did not become healthy after the cold-cache reset" >&2
exit 1
