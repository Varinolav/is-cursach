#!/bin/sh
# Только для локального стенда (docker compose): создаёт схему fuel_delivery и выполняет в ней
# скрипты БД этапа 2 из db/ без изменений. Каждый скрипт — одна транзакция
# (отложенные ограничения truck ↔ truck_parameters проверяются при её завершении).
set -e
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" <<SQL
CREATE SCHEMA fuel_delivery AUTHORIZATION $POSTGRES_USER;
ALTER ROLE $POSTGRES_USER SET search_path TO fuel_delivery;
SQL
for f in /stage2/*.sql; do
  echo "running $f"
  psql -v ON_ERROR_STOP=1 --single-transaction -q -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f "$f"
done
