#!/usr/bin/env bash
set -euo pipefail

compose=(docker compose -f docker-compose.yml -f docker-compose.perf.yml)
base_url="${PERF_PUBLIC_URL:-http://localhost:18080}"
health_url="${PERF_HEALTH_URL:-http://localhost:18081/actuator/health}"
user_count="${PERF_USER_COUNT:-100}"
voucher_id="${VOUCHER_ID:-900001}"
voucher_stock="${VOUCHER_STOCK:-100}"
mysql_root_password="${MYSQL_ROOT_PASSWORD:-290390}"
verification_code="246810"

mkdir -p perf/data perf/results

wait_for_health() {
  for _ in $(seq 1 90); do
    if curl --fail --silent "$health_url" >/dev/null; then
      return 0
    fi
    sleep 2
  done
  echo "Backend did not become healthy: $health_url" >&2
  return 1
}

wait_for_health

# Reset only the isolated performance stack. Stopping the consumer prevents old
# messages from racing with the deterministic fixture reset.
"${compose[@]}" stop backend >/dev/null
"${compose[@]}" exec -T rabbitmq rabbitmqctl purge_queue QA >/dev/null 2>&1 || true
"${compose[@]}" exec -T rabbitmq rabbitmqctl purge_queue QD >/dev/null 2>&1 || true

"${compose[@]}" exec -T mysql mysql \
  --user=root --password="$mysql_root_password" dingping <<SQL
DELETE FROM tb_voucher_order WHERE voucher_id = ${voucher_id};
INSERT INTO tb_voucher
  (id, shop_id, title, sub_title, rules, pay_value, actual_value, type, status)
VALUES
  (${voucher_id}, 1, 'performance voucher', 'isolated perf fixture', 'test only', 100, 100, 1, 1)
ON DUPLICATE KEY UPDATE type = 1, status = 1;
INSERT INTO tb_seckill_voucher (voucher_id, stock, begin_time, end_time)
VALUES (${voucher_id}, ${voucher_stock}, NOW() - INTERVAL 1 DAY, NOW() + INTERVAL 1 DAY)
ON DUPLICATE KEY UPDATE stock = ${voucher_stock},
  begin_time = NOW() - INTERVAL 1 DAY,
  end_time = NOW() + INTERVAL 1 DAY;
SQL

mapfile -t pending_ids < <("${compose[@]}" exec -T redis redis-cli --raw \
  ZRANGE seckill:reservation:pending 0 -1 | tr -d '\r')
for order_id in "${pending_ids[@]}"; do
  [[ -z "$order_id" ]] && continue
  reservation_voucher=$("${compose[@]}" exec -T redis redis-cli --raw \
    HGET "seckill:reservation:${order_id}" voucherId | tr -d '\r')
  if [[ "$reservation_voucher" == "$voucher_id" ]]; then
    "${compose[@]}" exec -T redis redis-cli DEL \
      "seckill:reservation:${order_id}" >/dev/null
    "${compose[@]}" exec -T redis redis-cli ZREM \
      seckill:reservation:pending "$order_id" >/dev/null
  fi
done
"${compose[@]}" exec -T redis redis-cli DEL \
  "seckill:stock:${voucher_id}" "seckill:window:${voucher_id}" "seckill:order-map:${voucher_id}" >/dev/null
"${compose[@]}" exec -T redis redis-cli SET \
  "seckill:stock:${voucher_id}" "$voucher_stock" >/dev/null

"${compose[@]}" start backend >/dev/null
wait_for_health

mapfile -t phones < <("${compose[@]}" exec -T mysql mysql \
  --batch --skip-column-names --user=root --password="$mysql_root_password" \
  dingping --execute="SELECT phone FROM tb_user ORDER BY id LIMIT ${user_count}" | tr -d '\r')

if [[ "${#phones[@]}" -lt "$user_count" ]]; then
  echo "Requested ${user_count} users but only found ${#phones[@]}" >&2
  exit 1
fi

access_tokens='[]'
refresh_tokens='[]'
for phone in "${phones[@]}"; do
  "${compose[@]}" exec -T redis redis-cli SET \
    "login:code:${phone}" "$verification_code" EX 120 >/dev/null
  header_file=$(mktemp)
  body_file=$(mktemp)
  curl --fail --silent --show-error \
    --dump-header "$header_file" \
    --output "$body_file" \
    --header 'Content-Type: application/json' \
    --data "{\"phone\":\"${phone}\",\"code\":\"${verification_code}\"}" \
    "${base_url}/api/user/login"
  access_token=$(jq --raw-output '.data // empty' "$body_file")
  refresh_token=$(sed -nE \
    's/^[Ss]et-[Cc]ookie: hmdp_refresh=([^;]+).*/\1/p' "$header_file" | tr -d '\r' | head -n 1)
  rm -f "$header_file" "$body_file"
  if [[ -z "$access_token" || -z "$refresh_token" ]]; then
    echo "Failed to prepare tokens for a performance user" >&2
    exit 1
  fi
  access_tokens=$(jq --compact-output --arg token "$access_token" '. + [$token]' <<<"$access_tokens")
  refresh_tokens=$(jq --compact-output --arg token "$refresh_token" '. + [$token]' <<<"$refresh_tokens")
done

printf '%s\n' "$access_tokens" > perf/data/access-tokens.json
printf '%s\n' "$refresh_tokens" > perf/data/refresh-tokens.json
chmod 600 perf/data/access-tokens.json perf/data/refresh-tokens.json
echo "Prepared ${#phones[@]} isolated performance sessions and voucher ${voucher_id}."
