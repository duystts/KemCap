#!/bin/sh
# Sao lưu CSDL và tệp tải lên (data/files: âm thanh của bài test, 002 NFR-REL-10) lên Cloudflare R2
# (T138, T210, R17): RPO ≤ 24 h. R2 bắt buộc — thiếu cấu hình thì báo lỗi.
# Mỗi lần tạo một cặp cùng mốc thời gian: english_<mốc>.dump + files_<mốc>.tar.gz.
# Chạy tay: docker compose -f docker-compose.prod.yml exec backup backup.sh
set -eu
set -o pipefail

log() { echo "[backup $(date '+%Y-%m-%d %H:%M:%S %Z')] $*"; }

for v in R2_ENDPOINT R2_BUCKET R2_ACCESS_KEY_ID R2_SECRET_ACCESS_KEY; do
  eval "val=\${$v:-}"
  if [ -z "$val" ]; then
    log "LỖI: thiếu $v trong deploy/.env — bản sao lưu phải nằm ngoài VPS (R17)"
    exit 1
  fi
done
export AWS_ACCESS_KEY_ID="$R2_ACCESS_KEY_ID" AWS_SECRET_ACCESS_KEY="$R2_SECRET_ACCESS_KEY"
export AWS_DEFAULT_REGION=auto
s3() { aws --endpoint-url "$R2_ENDPOINT" s3 "$@"; }

KEEP="${BACKUP_KEEP:-7}"
FILES_DIR="${FILES_DIR:-/data/files}"
STAMP="$(date +%Y%m%d_%H%M%S)"
NAME="english_$STAMP.dump"
FILE="/backups/$NAME"
FILES_NAME="files_$STAMP.tar.gz"
mkdir -p /backups
if [ ! -d "$FILES_DIR" ]; then
  log "LỖI: không thấy thư mục tệp $FILES_DIR (volume files của backend chưa gắn vào service backup)"
  exit 1
fi

log "pg_dump → $FILE"
pg_dump --format=custom --no-owner --file "$FILE"
log "Đã tạo $(du -h "$FILE" | cut -f1)"

# Đóng gói tệp SAU khi dump: tệp chỉ được thêm mới, nên mọi tệp mà bản dump tham chiếu đều có trong gói
log "tar $FILES_DIR → /backups/$FILES_NAME"
tar -czf "/backups/$FILES_NAME" -C "$FILES_DIR" .
log "Đã đóng gói $(find "$FILES_DIR" -type f | wc -l) tệp, $(du -h "/backups/$FILES_NAME" | cut -f1)"

s3 cp --only-show-errors "$FILE" "s3://$R2_BUCKET/backups/$NAME"
s3 cp --only-show-errors "/backups/$FILES_NAME" "s3://$R2_BUCKET/backups/$FILES_NAME"
log "Đã tải lên s3://$R2_BUCKET/backups/$NAME và $FILES_NAME"

# Giữ $KEEP bản mới nhất trên R2 (tên có timestamp → sắp theo tên là theo thời gian)
for pattern in '^english_.*\.dump$' '^files_.*\.tar\.gz$'; do
  s3 ls "s3://$R2_BUCKET/backups/" | awk '{print $4}' | grep "$pattern" | sort -r \
    | tail -n +"$((KEEP + 1))" | while read -r old; do
      s3 rm --only-show-errors "s3://$R2_BUCKET/backups/$old"
      log "Đã xóa bản cũ trên R2: $old"
    done
done

# Trên VPS chỉ giữ 2 bản gần nhất (khôi phục nhanh, không đầy ổ đĩa)
ls -1 /backups/english_*.dump | sort -r | tail -n +3 | xargs -r rm -f
ls -1 /backups/files_*.tar.gz 2>/dev/null | sort -r | tail -n +3 | xargs -r rm -f
log "Hoàn tất"
