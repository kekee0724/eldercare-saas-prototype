#!/bin/bash
# launchd 单项保活入口：所有服务只绑回环；环境变量仅从 ~/.eldercare-demo/env (0600) 读取
set -euo pipefail
SERVICE="${1:?usage: start-service.sh mysql|redis|backend|erupt|iot|nginx}"
REPO="$HOME/eldercare-saas-prototype"
DEMO="$HOME/.eldercare-demo"
ENV_FILE="$DEMO/env"

if [ -f "$ENV_FILE" ]; then
  set -a; source "$ENV_FILE"; set +a
fi
mkdir -p "$DEMO/logs" "$DEMO/www" "$DEMO/redis" "$DEMO/nginx-run"

case "$SERVICE" in
  mysql)
    exec /opt/homebrew/bin/mysqld \
      --datadir="$REPO/.runtime/mysql-data" \
      --port="${MYSQL_PORT:-3307}" \
      --bind-address=127.0.0.1 \
      --socket="$REPO/.runtime/mysql.sock" \
      --pid-file="$DEMO/mysql.pid" \
      --log-error="$DEMO/logs/mysql.log" \
      --mysqlx=OFF \
      --character-set-server=utf8mb4 \
      --collation-server=utf8mb4_unicode_ci
    ;;
  redis)
    exec /opt/homebrew/bin/redis-server \
      --bind 127.0.0.1 --port "${REDIS_PORT:-6380}" \
      --dir "$DEMO/redis" --appendonly no --save "" --protected-mode yes
    ;;
  backend)
    export SERVER_ADDRESS="${SERVER_ADDRESS:-127.0.0.1}"
    export SERVER_PORT="${SERVER_PORT:-8081}"
    exec /opt/homebrew/opt/openjdk@17/bin/java -jar "$REPO/backend/target/eldercare-backend-1.0.0.jar"
    ;;
  erupt)
    export ADMIN_ADDRESS="${ADMIN_ADDRESS:-127.0.0.1}"
    export ADMIN_PORT="${ADMIN_PORT:-8083}"
    exec /opt/homebrew/opt/openjdk@17/bin/java -jar "$REPO/admin-erupt/target/eldercare-admin-erupt-1.0.0.jar"
    ;;
  iot)
    export ELDERCARE_BACKEND="http://127.0.0.1:${SERVER_PORT:-8081}"
    exec python3 "$REPO/iot-simulator/server.py" \
      --http-port "${IOT_HTTP_PORT:-18090}" \
      --mqtt-port "${IOT_MQTT_PORT:-1883}" \
      --bind "${IOT_BIND:-127.0.0.1}"
    ;;
  nginx)
    exec /opt/homebrew/bin/nginx -p "$DEMO" -c "$DEMO/nginx.conf" -g "daemon off;"
    ;;
  *)
    echo "unknown service: $SERVICE" >&2; exit 2
    ;;
esac
