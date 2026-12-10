#!/usr/bin/env bash
# Sauvegarde quotidienne de PostgreSQL (garde les 14 derniers jours).
# Cron conseillé (crontab -e) :
#   0 3 * * * bash /opt/farmerai/deploy/backup-db.sh >> /var/log/farmerai-backup.log 2>&1
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/farmerai}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/backups}"
mkdir -p "$BACKUP_DIR"
cd "$APP_DIR"

file="$BACKUP_DIR/farmerai_$(date +%F_%H%M).sql.gz"
docker compose -f docker-compose.prod.yml exec -T db \
  sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' | gzip > "$file"
echo "Sauvegarde créée : $file"

find "$BACKUP_DIR" -name 'farmerai_*.sql.gz' -mtime +14 -delete
