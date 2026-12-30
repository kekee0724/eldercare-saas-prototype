#!/bin/bash
# 备份：MySQL 全库逻辑备份 + Redis RDB 快照，保留最近 7 天；恢复说明见 docs/backup-restore.md
set -euo pipefail
DEMO="$HOME/.eldercare-demo"
ENV_FILE="$DEMO/env"
[ -f "$ENV_FILE" ] && { set -a; source "$ENV_FILE"; set +a; }
BACKUP_DIR="$DEMO/backups/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$BACKUP_DIR"

MYSQL_PORT="${MYSQL_PORT:-3307}"
MYSQL_USER="${MYSQL_USER:-eldercare}"
MYSQL_PASSWORD="${MYSQL_PASSWORD:?MYSQL_PASSWORD required}"
MYSQL_DB="${MYSQL_DB:-eldercare}"
REDIS_PORT="${REDIS_PORT:-6380}"

mysqldump -h 127.0.0.1 -P "$MYSQL_PORT" -u "$MYSQL_USER" -p"$MYSQL_PASSWORD" \
  --single-transaction --routines --triggers --set-gtid-purged=OFF \
  "$MYSQL_DB" > "$BACKUP_DIR/eldercare-mysql.sql"
redis-cli -h 127.0.0.1 -p "$REDIS_PORT" BGSAVE
# 等待 RDB 落盘（最多 10s）
for _ in $(seq 1 20); do
  [ "$(redis-cli -h 127.0.0.1 -p "$REDIS_PORT" LASTSAVE)" ] && break
  sleep 0.5
done
cp "$DEMO/redis/dump.rdb" "$BACKUP_DIR/eldercare-redis.rdb" 2>/dev/null || true
chmod 600 "$BACKUP_DIR"/*
echo "backup created: $BACKUP_DIR"
find "$DEMO/backups" -mindepth 1 -maxdepth 1 -type d -mtime +7 -exec rm -rf {} + 2>/dev/null || true
