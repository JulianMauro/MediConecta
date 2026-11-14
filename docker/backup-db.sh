#!/bin/sh
# Backup de la base de produccion. Correr en el servidor, desde la carpeta del repo:
#   sh docker/backup-db.sh
# Deja backups/peoplebikes-AAAAMMDD-HHMM.sql.gz y borra los de mas de 14 dias.
# Para hacerlo todos los dias a las 4 AM (crontab -e):
#   0 4 * * * cd /opt/peoplebikes && sh docker/backup-db.sh >> backups/backup.log 2>&1
#
# Restaurar:
#   gunzip -c backups/ARCHIVO.sql.gz | docker compose -f docker-compose.prod.yml exec -T postgres \
#     sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
set -eu

mkdir -p backups
archivo="backups/peoplebikes-$(date +%Y%m%d-%H%M).sql.gz"

docker compose -f docker-compose.prod.yml exec -T postgres \
	sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists' | gzip > "$archivo"

find backups -name 'peoplebikes-*.sql.gz' -mtime +14 -delete
echo "backup ok: $archivo"
