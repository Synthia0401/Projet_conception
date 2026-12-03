#!/usr/bin/env bash
# Lance tout en local sans Docker : moniteur, superviseur et N philosophes.
# Usage : ./scripts/run-local.sh [MODE] [N]     ex : ./scripts/run-local.sh SPOILED 5
set -euo pipefail
cd "$(dirname "$0")/.."

MODE=${1:-SPOILED}
N=${2:-5}
mkdir -p logs

./mvnw -q -DskipTests package

PEERS=$(for i in $(seq 0 $((N-1))); do printf "http://localhost:%d," $((8090+i)); done)
PEERS=${PEERS%,}

java -jar monitor-service/target/monitor-service-*.jar > logs/monitor.log 2>&1 &
java -jar supervisor-service/target/supervisor-service-*.jar --supervisor.fork-count=$N > logs/supervisor.log 2>&1 &
sleep 5
for i in $(seq 0 $((N-1))); do
  PHILO_ID=$i PORT=$((8090+i)) PHILO_COUNT=$N PHILO_MODE=$MODE PHILO_PEERS=$PEERS \
    java -jar philosopher-service/target/philosopher-service-*.jar > logs/philo-$i.log 2>&1 &
done

echo "Tableau de bord : http://localhost:8080   (logs dans ./logs, Ctrl+C pour tout arrêter)"
trap 'kill $(jobs -p) 2>/dev/null' EXIT
wait
