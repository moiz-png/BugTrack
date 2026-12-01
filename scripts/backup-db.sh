#!/usr/bin/env bash
# Backs up the BugTrack MySQL database (NFR-11) to backups/bugtrack-<date>.sql.gz and keeps the last 14 backups.
#
# It reads the database name, user and password from config/db.properties (the same file the app uses).
# If the mysqldump command is not installed, it runs mysqldump inside the Docker container named in
# BUGTRACK_MYSQL_CONTAINER (default: bugtrack-mysql).
#
# Run it once:     scripts/backup-db.sh
# Run it daily:    crontab -e, then add (change the path to your copy of the project):
#                  0 2 * * * /path/to/BugTrack/scripts/backup-db.sh >> /path/to/BugTrack/backups/backup.log 2>&1
# Restore:         gunzip -c backups/bugtrack-<date>.sql.gz | mysql -u <user> -p <database>
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CONFIG="${BUGTRACK_DB_CONFIG:-$ROOT/config/db.properties}"
BACKUP_DIR="${BUGTRACK_BACKUP_DIR:-$ROOT/backups}"
KEEP="${BUGTRACK_BACKUP_KEEP:-14}"
CONTAINER="${BUGTRACK_MYSQL_CONTAINER:-bugtrack-mysql}"

if [[ ! -f "$CONFIG" ]]; then
    echo "No database config at $CONFIG. Copy config/db.example.properties to config/db.properties first." >&2
    exit 1
fi

prop() { grep -E "^$1=" "$CONFIG" | head -n 1 | cut -d= -f2-; }
URL="$(prop db.url)"
USER="$(prop db.username)"
PASSWORD="$(prop db.password)"
# jdbc:mysql://host:port/database?options
HOST_PORT="$(sed -E 's#^jdbc:mysql://([^/]+)/.*#\1#' <<<"$URL")"
DATABASE="$(sed -E 's#^jdbc:mysql://[^/]+/([^?]+).*#\1#' <<<"$URL")"
HOST="${HOST_PORT%%:*}"
PORT="3306"
[[ "$HOST_PORT" == *:* ]] && PORT="${HOST_PORT##*:}"

mkdir -p "$BACKUP_DIR"
TARGET="$BACKUP_DIR/bugtrack-$(date +%Y-%m-%d_%H%M%S).sql.gz"
DUMP_OPTIONS=(--single-transaction --routines --triggers --no-tablespaces)

if command -v mysqldump >/dev/null 2>&1; then
    MYSQL_PWD="$PASSWORD" mysqldump -h "$HOST" -P "$PORT" -u "$USER" "${DUMP_OPTIONS[@]}" "$DATABASE" \
        | gzip > "$TARGET.tmp"
elif command -v docker >/dev/null 2>&1 && docker inspect "$CONTAINER" >/dev/null 2>&1; then
    docker exec -e MYSQL_PWD="$PASSWORD" "$CONTAINER" mysqldump -u "$USER" "${DUMP_OPTIONS[@]}" "$DATABASE" \
        | gzip > "$TARGET.tmp"
else
    echo "Neither mysqldump nor the Docker container '$CONTAINER' is available." >&2
    exit 1
fi
mv "$TARGET.tmp" "$TARGET"

# Keep only the newest $KEEP backups.
ls -1t "$BACKUP_DIR"/bugtrack-*.sql.gz 2>/dev/null | tail -n +"$((KEEP + 1))" | while read -r old; do rm -f "$old"; done

echo "$(date '+%Y-%m-%d %H:%M:%S') Backed up $DATABASE to $TARGET ($(du -h "$TARGET" | cut -f1))"
