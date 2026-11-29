#!/usr/bin/env bash
# Dumps the database, keeps the last 7 days on the server and (if configured) copies it to free cloud storage.
# Runs every night from cron (installed by server-setup.sh) and before each deploy:  ./backup.sh [label]
# Restore with restore.sh.
set -euo pipefail
cd "$(dirname "$0")"
set -a
[ -f .env.prod ] && . ./.env.prod
[ -f .env.backup ] && . ./.env.backup
set +a

LABEL="${1:-nightly}"
DIR="${BACKUP_DIR:-/opt/tenemsa/backups}"
STAMP="$(date -u +%Y%m%d-%H%M%S)"
FILE="$DIR/tenemsa-$LABEL-$STAMP.sql.gz"
mkdir -p "$DIR"

docker compose -f compose.prod.yml --env-file .env.prod exec -T db \
  pg_dump -U "${DATABASE_USERNAME:-tenemsa}" -d "${DB_NAME:-tenemsa}" --no-owner --clean --if-exists | gzip > "$FILE"
# An empty or tiny file means the dump failed; refuse to count it as a backup.
[ "$(stat -c %s "$FILE")" -gt 1000 ] || { echo "Backup looks empty, removing it"; rm -f "$FILE"; exit 1; }
echo "Backup written: $FILE ($(du -h "$FILE" | cut -f1))"

# Keep 7 days on the server.
find "$DIR" -name 'tenemsa-*.sql.gz' -mtime +7 -delete

# Off-server copy (survives losing the whole server). Needs rclone and the values in .env.backup.
if [ -n "${BACKUP_REMOTE:-}" ] && command -v rclone >/dev/null; then
  rclone copy "$FILE" "$BACKUP_REMOTE" --s3-no-check-bucket
  rclone delete "$BACKUP_REMOTE" --min-age "${BACKUP_REMOTE_DAYS:-30}d" || true
  echo "Copied off-server to $BACKUP_REMOTE"
else
  echo "No off-server copy configured (BACKUP_REMOTE empty)."
fi

# Optional "dead man's switch": healthchecks.io emails you if this ping ever stops arriving.
[ -n "${BACKUP_PING_URL:-}" ] && curl -fsS -m 10 "$BACKUP_PING_URL" >/dev/null || true
