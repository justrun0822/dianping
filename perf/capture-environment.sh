#!/usr/bin/env bash
set -euo pipefail

scenario="${1:?scenario is required}"
output="perf/results/${scenario}-environment.txt"
compose=(docker compose -f docker-compose.yml -f docker-compose.perf.yml)

{
  echo "captured_at_utc=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "scenario=${scenario}"
  echo "vus=${VUS:-scenario-default}"
  echo "duration=${DURATION:-scenario-default}"
  echo "iterations=${ITERATIONS:-scenario-default}"
  echo "shop_id=${SHOP_ID:-1}"
  echo "voucher_id=${VOUCHER_ID:-900001}"
  echo "voucher_stock=${VOUCHER_STOCK:-100}"
  echo "host=$(uname -a)"
  docker info --format 'docker_server={{.ServerVersion}} cpus={{.NCPU}} memory_bytes={{.MemTotal}}'
  echo "k6_image=grafana/k6:0.54.0"
  "${compose[@]}" exec -T backend java -version 2>&1
  "${compose[@]}" images
} > "$output"

echo "Captured sanitized environment metadata in ${output}."
