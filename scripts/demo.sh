#!/usr/bin/env bash
set -euo pipefail

BASE="${BASE:-http://localhost:8080}"

echo "==> creating demo incident (inject fault + warm-up traffic)"
response="$(curl -s -X POST "${BASE}/api/agent/demo/incidents")"
incident_id="$(printf '%s' "$response" | python3 -c 'import sys,json; print(json.load(sys.stdin)["id"])')"
echo "incident: ${incident_id}"

for i in $(seq 1 40); do
  state="$(curl -s "${BASE}/api/agent/incidents/${incident_id}" \
    | python3 -c 'import sys,json; print(json.load(sys.stdin)["status"])')"
  echo "[${i}] ${state}"

  if [ "$state" = "AWAITING_APPROVAL" ]; then
    echo "==> approving remediation"
    curl -s -X POST "${BASE}/api/agent/incidents/${incident_id}/approve" \
      -H 'Content-Type: application/json' \
      -d '{"approved":true}'
    echo
  fi

  if [ "$state" = "RESOLVED" ] || [ "$state" = "REJECTED" ] || [ "$state" = "FAILED" ]; then
    break
  fi
  sleep 1
done

echo
echo "==> final incident"
curl -s "${BASE}/api/agent/incidents/${incident_id}" | python3 -m json.tool
