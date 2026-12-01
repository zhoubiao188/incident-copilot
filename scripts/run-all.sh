#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ -z "${JAVA_HOME:-}" ]; then
  if [ -x /usr/libexec/java_home ]; then
    export JAVA_HOME="$(/usr/libexec/java_home -v 17 2>/dev/null || /usr/libexec/java_home)"
  fi
fi

echo "==> packaging"
mvn -q -DskipTests package

mkdir -p logs

start() {
  local name="$1"
  local jar="$2"
  if [ -f "logs/${name}.pid" ] && kill -0 "$(cat "logs/${name}.pid")" 2>/dev/null; then
    echo "==> ${name} already running"
    return
  fi
  nohup java -jar "$jar" > "logs/${name}.log" 2>&1 &
  echo $! > "logs/${name}.pid"
  echo "==> ${name} started (pid $(cat "logs/${name}.pid"))"
}

start order-service order-service/target/order-service-1.0.0.jar
start payment-service payment-service/target/payment-service-1.0.0.jar
start agent-service agent-service/target/agent-service-1.0.0.jar
start gateway gateway/target/gateway-1.0.0.jar

echo
echo "gateway:  http://localhost:8080"
echo "agent:    http://localhost:8083"
echo "logs:     ./logs"
echo "frontend: cd web-vue && npm run dev"
echo "demo:     ./scripts/demo.sh"
