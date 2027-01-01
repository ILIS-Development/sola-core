#!/bin/bash
# Starts Payara with the database password from a Docker secret, so that it is not in the image, the compose file or "docker inspect".
set -euo pipefail
SECRET=/run/secrets/db_app_password
[ -s "$SECRET" ] || { echo "[sola] $SECRET is missing or empty" >&2; exit 1; }
SOLA_DB_PASSWORD="$(cat "$SECRET")"; export SOLA_DB_PASSWORD
# Encrypts the passwords that are kept in the settings, such as that of the mail account
if [ -s /run/secrets/settings_key ]; then SOLA_SETTINGS_KEY="$(cat /run/secrets/settings_key)"; export SOLA_SETTINGS_KEY; fi
exec /opt/payara/scripts/entrypoint.sh
