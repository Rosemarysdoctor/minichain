#!/usr/bin/env bash
# 一键启动全部后端服务（6 个，各自独立进程）
# 用法：./scripts/start-backend.sh
set -e

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

PIDS=()
cleanup() {
  echo "停止所有后端服务..."
  for p in "${PIDS[@]}"; do
    kill "$p" 2>/dev/null || true
  done
}
trap cleanup EXIT INT TERM

MODULES=(
  "minichain-gateway:8080"
  "minichain-user:8101"
  "minichain-product:8102"
  "minichain-purchase:8103"
  "minichain-inventory:8104"
  "minichain-report:8105"
)

for entry in "${MODULES[@]}"; do
  mod="${entry%%:*}"
  port="${entry##*:}"
  echo "启动 $mod (端口 $port)..."
  java -jar "$mod/target/$mod-1.0.0.jar" > "/tmp/$mod.log" 2>&1 &
  PIDS+=("$!")
done

echo ""
echo "✅ 已启动 ${#MODULES[@]} 个服务，日志见 /tmp/minichain-*.log"
echo "   端口：8080(gateway) 8101(user) 8102(product) 8103(purchase) 8104(inventory) 8105(report)"
echo "   Ctrl+C 停止全部"

# 保持前台运行
wait
