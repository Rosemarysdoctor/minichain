#!/usr/bin/env bash
# 一键构建：编译后端 + 跑测试 + 安装前端依赖
# 用法：./scripts/build.sh
set -e

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "===== [1/3] 后端编译（mvn clean install）====="
mvn clean install -DskipTests -B

echo ""
echo "===== [2/3] 后端单元测试（inventory 模块 FefoPlannerTest）====="
mvn test -pl minichain-inventory -B

echo ""
echo "===== [3/3] 前端依赖安装（三端）====="
for app in web-admin web-supplier web-pda; do
  echo "--- $app ---"
  (cd "frontend/$app" && npm install --registry=https://registry.npmmirror.com)
done

echo ""
echo "✅ 构建完成。启动后端：./scripts/start-backend.sh"
