#!/usr/bin/env bash
# Runs create_job.py and documents.py with the trial switched to Registry, then switches it back to State Land. Restarts the web service twice.
# Usage: as_registry.sh <base url> <web container> <database container>
set -uo pipefail
url=$1 web=$2 psql="docker exec -i $3 psql -U postgres -d sola"
switch() {
  echo "UPDATE system.setting SET vl = '$1' WHERE name = 'product-code'" | $psql -q || return 1
  docker restart "$web" >/dev/null || return 1
  for _ in $(seq 90); do curl -sfo /dev/null "$url/login.xhtml" && return 0; sleep 1; done
  echo "The web service did not come back" >&2; return 1
}
trap 'switch ssl' EXIT
switch sr || exit 1
bad=0
for t in create_job documents; do python3 "$(dirname "$0")/$t.py" "$url" "$psql" || bad=1; done
exit $bad
