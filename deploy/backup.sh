#!/bin/sh
# Veritabanı ve medya yedeği. "daily" ile her gün bir kez, argümansız bir kez çalışır.
# Geri yükleme: README.md, "Yedekten dönme".
set -eu

DIR=/backups
KEEP_DAYS="${KEEP_DAYS:-14}"
export PGHOST=postgres PGUSER="$POSTGRES_USER" PGPASSWORD="$POSTGRES_PASSWORD" PGDATABASE="$POSTGRES_DB"
umask 077

backup() {
    stamp=$(date -u +%Y%m%d-%H%M%S)
    # Yarım kalan dosya yedek sanılmasın: önce .part, bitince gerçek adı
    pg_dump -Fc -f "$DIR/db-$stamp.dump.part" &&
        pg_restore --list "$DIR/db-$stamp.dump.part" >/dev/null &&
        mv "$DIR/db-$stamp.dump.part" "$DIR/db-$stamp.dump" &&
        tar -C /media -czf "$DIR/media-$stamp.tar.gz.part" . &&
        mv "$DIR/media-$stamp.tar.gz.part" "$DIR/media-$stamp.tar.gz" || return 1
    # Eski yedekler yalnızca yenisi başarılıysa silinir
    find "$DIR" -maxdepth 1 -type f \( -name 'db-*' -o -name 'media-*' \) -mtime +"$KEEP_DAYS" -delete
    echo "Yedek alındı: $stamp"
}

if [ "${1:-}" != daily ]; then
    backup
    exit
fi
while true; do
    if backup; then sleep 86400; else
        echo "YEDEK ALINAMADI; bir saat sonra yeniden denenecek" >&2
        sleep 3600
    fi
done
