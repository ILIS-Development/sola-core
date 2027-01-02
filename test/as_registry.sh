#!/usr/bin/env bash
# Runs create_job.py, documents.py, workflow.py, notices.py, sending.py, asking.py, objections.py, displays.py, letters.py and valuations.py with the trial switched to Registry, then switches it back to State Land. Restarts the web service twice.
# Usage: as_registry.sh <base url> <web container> <database container> <address of the mail server's page> <mail container> <file with its password>
set -uo pipefail
url=$1 web=$2 psql="docker exec -i $3 psql -U postgres -d sola" mail=("$4" "$5" "$6" "$2")
switch() {
  echo "UPDATE system.setting SET vl = '$1' WHERE name = 'product-code'" | $psql -q || return 1
  docker restart "$web" >/dev/null || return 1
  for _ in $(seq 90); do curl -sfo /dev/null "$url/login.xhtml" && return 0; sleep 1; done
  echo "The web service did not come back" >&2; return 1
}
trap 'switch ssl' EXIT
switch sr || exit 1
out=$(mktemp -d); bad=0
run() { python3 "$(dirname "$0")/$1.py" "$url" "$psql" "${mail[@]}" >"$out/$1" 2>&1; }
# At the same time: each has its own users and jobs. But asking waits for sending, which stops the mail server
run create_job & a=$!; run documents & b=$!; run workflow & c=$!; run notices & d=$!; { run sending; s=$?; run asking && [ $s = 0 ]; } & e=$!; run objections & g=$!; run displays & h=$!; run letters & i=$!; run valuations & k=$!
for p in $a $b $c $d $e $g $h $i $k; do wait "$p" || bad=1; done
cat "$out"/*; rm -r "$out"
exit $bad
