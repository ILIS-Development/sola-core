#!/usr/bin/env bash
# Builds SOLA core with Java 21 in a throwaway Maven container, so nothing needs installing. Run from anywhere on a machine with Docker.
# Downloads are kept in ~/.sola-core-m2. Extra arguments go to Maven; default: clean package.
set -euo pipefail
cd "$(dirname "$0")/.."; mkdir -p ~/.sola-core-m2
[ $# -gt 0 ] || set -- clean package
docker run --rm -m 1600m -u "$(id -u):$(id -g)" -e HOME=/tmp -e MAVEN_OPTS=-Xmx900m -v "$PWD":/src -v ~/.sola-core-m2:/m2 -w /src \
  maven:3.9-eclipse-temurin-21 mvn -B -ntp -q -Dmaven.repo.local=/m2 "$@"
