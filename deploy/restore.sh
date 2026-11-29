#!/usr/bin/env bash
# Puts a backup back:  ./restore.sh /opt/tenemsa/backups/tenemsa-nightly-20261128-020000.sql.gz
# This REPLACES everything in the database with the backup. It asks you to confirm first.
set -euo pipefail
cd "$(dirname "$0")"
FILE="${1:?usage: restore.sh <backup.sql.gz>}"
[ -f "$FILE" ] || { echo "No such file: $FILE"; exit 1; }
set -a; . ./.env.prod; set +a
read -r -p "This replaces ALL current data with $FILE. Type RESTORE to continue: " ANSWER
[ "$ANSWER" = "RESTORE" ] || { echo "Cancelled."; exit 1; }
COMPOSE="docker compose -f compose.prod.yml --env-file .env.prod"
$COMPOSE stop backend
gunzip -c "$FILE" | $COMPOSE exec -T db psql -v ON_ERROR_STOP=1 -U "${DATABASE_USERNAME:-tenemsa}" -d "${DB_NAME:-tenemsa}"
$COMPOSE start backend
echo "Restored. The backend is starting again; check https://${API_DOMAIN}/api/health"
