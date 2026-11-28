#!/usr/bin/env bash
# CityPick-城觅 本地中间件统一启停脚本（不依赖 Docker，仅管理 MySQL 与 Redis）。
# 用法：
#   ./scripts/services.sh start  [mysql|redis]   不带参数则全部启动
#   ./scripts/services.sh stop   [mysql|redis]
#   ./scripts/services.sh status
# 端口：MySQL 3308（避开其他项目 3306/3307）、Redis 6380（避开 6379）
set -euo pipefail

# 项目路径含中文：统一使用 UTF-8 语言环境，避免命令行参数里的中文路径被错误解码
export LANG=en_US.UTF-8 LC_ALL=en_US.UTF-8

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RT="$ROOT/.runtime"
mkdir -p "$RT/run" "$RT/logs" "$RT/mysql-data" "$RT/redis-data"

resolve_bin() {
  local home="$1" name="$2"
  if [[ -n "$home" && -x "$home/bin/$name" ]]; then
    printf '%s\n' "$home/bin/$name"
  elif command -v "$name" >/dev/null 2>&1; then
    command -v "$name"
  fi
}

MYSQL_HOME="${MYSQL_HOME:-}"
MYSQLD_BIN="$(resolve_bin "$MYSQL_HOME" mysqld || true)"
MYSQLADMIN_BIN="$(resolve_bin "$MYSQL_HOME" mysqladmin || true)"
MYSQL_BIN="$(resolve_bin "$MYSQL_HOME" mysql || true)"
if [[ -z "$MYSQL_HOME" && -n "$MYSQLD_BIN" ]]; then
  MYSQL_HOME="$(cd "$(dirname "$MYSQLD_BIN")/.." && pwd)"
fi
MYSQL_PORT=3308
MYSQL_SOCK="$RT/run/mysql.sock"

REDIS_HOME="${REDIS_HOME:-}"
REDIS_SERVER_BIN="$(resolve_bin "$REDIS_HOME" redis-server || true)"
REDIS_CLI_BIN="$(resolve_bin "$REDIS_HOME" redis-cli || true)"
REDIS_PORT=6380

DB_NAME=citypick
DB_TEST_NAME=citypick_test
DB_USER=citypick
DB_PASS=citypick_dev_password

need() {
  [[ -n "$1" && -x "$1" ]] || {
    echo "缺少 $2，请将其加入 PATH 或设置环境变量 MYSQL_HOME / REDIS_HOME" >&2
    exit 1
  }
}

wait_for() { # $1 描述 $2 次数 $3... 检查命令
  local desc=$1 n=$2; shift 2
  for _ in $(seq 1 "$n"); do "$@" >/dev/null 2>&1 && { echo "  $desc 就绪"; return 0; }; sleep 1; done
  echo "  $desc 启动超时，请查看 $RT/logs/" >&2; return 1
}

pid_alive() { [[ -f "$1" ]] && kill -0 "$(cat "$1")" 2>/dev/null; }

# ---------------- MySQL ----------------
mysql_up() { "$MYSQLADMIN_BIN" --socket="$MYSQL_SOCK" -uroot ping; }
ensure_mysql_db() {
  "$MYSQL_BIN" --socket="$MYSQL_SOCK" -uroot <<SQL
CREATE DATABASE IF NOT EXISTS $DB_NAME CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS $DB_TEST_NAME CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '$DB_USER'@'127.0.0.1' IDENTIFIED BY '$DB_PASS';
CREATE USER IF NOT EXISTS '$DB_USER'@'localhost' IDENTIFIED BY '$DB_PASS';
GRANT ALL PRIVILEGES ON $DB_NAME.* TO '$DB_USER'@'127.0.0.1', '$DB_USER'@'localhost';
GRANT ALL PRIVILEGES ON $DB_TEST_NAME.* TO '$DB_USER'@'127.0.0.1', '$DB_USER'@'localhost';
FLUSH PRIVILEGES;
SQL
}

start_mysql() {
  need "$MYSQLD_BIN" mysqld
  need "$MYSQLADMIN_BIN" mysqladmin
  need "$MYSQL_BIN" mysql
  if pid_alive "$RT/run/mysql.pid" && mysql_up >/dev/null 2>&1; then
    echo "MySQL 已在运行"
    ensure_mysql_db
    return
  fi
  if [[ ! -d "$RT/mysql-data/mysql" ]]; then
    echo "初始化 MySQL 数据目录..."
    "$MYSQLD_BIN" --initialize-insecure --basedir="$MYSQL_HOME" --datadir="$RT/mysql-data" --user="$(whoami)"
  fi
  echo "启动 MySQL :$MYSQL_PORT"
  nohup "$MYSQLD_BIN" --basedir="$MYSQL_HOME" --datadir="$RT/mysql-data" \
    --port=$MYSQL_PORT --bind-address=127.0.0.1 --mysqlx=0 --socket="$MYSQL_SOCK" \
    --pid-file="$RT/run/mysql.pid" --log-error="$RT/logs/mysql.log" >/dev/null 2>&1 &
  wait_for MySQL 30 mysql_up
  ensure_mysql_db
}
stop_mysql() {
  pid_alive "$RT/run/mysql.pid" || { echo "MySQL 未运行"; return; }
  need "$MYSQLADMIN_BIN" mysqladmin
  "$MYSQLADMIN_BIN" --socket="$MYSQL_SOCK" -uroot shutdown && echo "MySQL 已停止"
}

# ---------------- Redis ----------------
redis_up() { [[ -n "$REDIS_CLI_BIN" ]] && [[ "$("$REDIS_CLI_BIN" -p $REDIS_PORT ping 2>/dev/null)" == PONG ]]; }
start_redis() {
  need "$REDIS_SERVER_BIN" redis-server
  need "$REDIS_CLI_BIN" redis-cli
  if redis_up; then echo "Redis 已在运行"; return; fi
  mkdir -p "$RT/redis-data"
  echo "启动 Redis :$REDIS_PORT"
  "$REDIS_SERVER_BIN" --port $REDIS_PORT --bind 127.0.0.1 --daemonize yes \
    --dir "$RT/redis-data" --appendonly yes --maxmemory 256mb --maxmemory-policy allkeys-lru \
    --pidfile "$RT/run/redis.pid" --logfile "$RT/logs/redis.log"
  wait_for Redis 10 redis_up
}
stop_redis() {
  if redis_up; then
    "$REDIS_CLI_BIN" -p $REDIS_PORT shutdown && echo "Redis 已停止"
  else
    echo "Redis 未运行"
  fi
}

status() {
  printf "%-14s %s\n" "MySQL:$MYSQL_PORT" "$(mysql_up >/dev/null 2>&1 && echo 运行中 || echo 未运行)"
  printf "%-14s %s\n" "Redis:$REDIS_PORT" "$(redis_up && echo 运行中 || echo 未运行)"
}

ALL=(mysql redis)
cmd=${1:-status}; shift || true
if [[ $# -eq 0 ]]; then
  targets=("${ALL[@]}")
else
  targets=("$@")
fi
case $cmd in
  start)  for s in "${targets[@]}"; do "start_$s"; done ;;
  stop)   for ((i=${#targets[@]}-1; i>=0; i--)); do "stop_${targets[$i]}"; done ;;
  status) status ;;
  *) echo "用法: $0 start|stop|status [mysql|redis]"; exit 1 ;;
esac
