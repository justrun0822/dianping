#!/usr/bin/env bash
set -euo pipefail

scenario="${1:-shop-cache}"
compose=(docker compose -f docker-compose.yml -f docker-compose.perf.yml --profile perf)

case "$scenario" in
  shop-cache|shop-cache-cold|seckill|auth-refresh) ;;
  *) echo "Unknown scenario: $scenario" >&2; exit 2 ;;
esac

bash perf/capture-environment.sh "$scenario"

prepare_run() {
  if [[ "$scenario" == "shop-cache-cold" ]]; then
    bash perf/reset-cold-cache.sh
  elif [[ "$scenario" == "seckill" || "$scenario" == "auth-refresh" ]]; then
    bash perf/prepare-fixtures.sh
  fi
}

run_k6() {
  local run_id="$1"
  "${compose[@]}" run --rm \
    -e SCENARIO="$scenario" \
    -e RUN_ID="$run_id" \
    -e VUS="${VUS:-}" \
    -e DURATION="${DURATION:-}" \
    -e ITERATIONS="${ITERATIONS:-}" \
    -e SHOP_ID="${SHOP_ID:-1}" \
    -e VOUCHER_ID="${VOUCHER_ID:-900001}" \
    k6
  if [[ "$scenario" == "seckill" ]]; then
    bash perf/verify-seckill.sh
  fi
}

prepare_run
run_k6 warmup

for run_id in 1 2 3; do
  prepare_run
  run_k6 "$run_id"
done

report_args=(
  "$scenario"
  "perf/results/${scenario}-1.json"
  "perf/results/${scenario}-2.json"
  "perf/results/${scenario}-3.json"
  --output "perf/results/${scenario}-median.json"
  --environment "perf/results/${scenario}-environment.txt"
)
if [[ -n "${BASELINE_REPORT:-}" ]]; then
  report_args+=(--baseline "$BASELINE_REPORT")
fi
python3 perf/report_median.py "${report_args[@]}"
