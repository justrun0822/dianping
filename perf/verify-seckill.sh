#!/usr/bin/env bash
set -euo pipefail

compose=(docker compose -f docker-compose.yml -f docker-compose.perf.yml)
voucher_id="${VOUCHER_ID:-900001}"
initial_stock="${VOUCHER_STOCK:-100}"
expected_orders="${EXPECTED_ORDERS:-${VUS:-100}}"
mysql_root_password="${MYSQL_ROOT_PASSWORD:-290390}"

mysql_value() {
  "${compose[@]}" exec -T mysql mysql --batch --skip-column-names \
    --user=root --password="$mysql_root_password" dingping --execute="$1" | tr -d '\r'
}

for _ in $(seq 1 90); do
  orders=$(mysql_value "SELECT COUNT(*) FROM tb_voucher_order WHERE voucher_id=${voucher_id}")
  redis_stock=$("${compose[@]}" exec -T redis redis-cli --raw \
    GET "seckill:stock:${voucher_id}" | tr -d '\r')
  if [[ "$orders" -eq "$expected_orders" \
        && $((orders + redis_stock)) -eq "$initial_stock" ]]; then
    break
  fi
  sleep 2
done

orders=$(mysql_value "SELECT COUNT(*) FROM tb_voucher_order WHERE voucher_id=${voucher_id}")
duplicate_groups=$(mysql_value "SELECT COUNT(*) FROM (SELECT user_id FROM tb_voucher_order WHERE voucher_id=${voucher_id} GROUP BY user_id HAVING COUNT(*) > 1) duplicates")
database_stock=$(mysql_value "SELECT stock FROM tb_seckill_voucher WHERE voucher_id=${voucher_id}")
redis_stock=$("${compose[@]}" exec -T redis redis-cli --raw \
  GET "seckill:stock:${voucher_id}" | tr -d '\r')

if [[ "$orders" -ne "$expected_orders" \
      || "$duplicate_groups" -ne 0 \
      || "$database_stock" -lt 0 \
      || "$redis_stock" -lt 0 \
      || $((orders + database_stock)) -ne "$initial_stock" \
      || $((orders + redis_stock)) -ne "$initial_stock" ]]; then
  echo "Seckill invariants failed: orders=${orders}, expected=${expected_orders}, duplicate_groups=${duplicate_groups}, db_stock=${database_stock}, redis_stock=${redis_stock}" >&2
  exit 1
fi

echo "SECKILL_INVARIANTS orders=${orders} duplicate_groups=0 db_stock=${database_stock} redis_stock=${redis_stock} oversell=0"
