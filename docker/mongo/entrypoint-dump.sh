#!/bin/bash
# Khởi chạy mongod replica set một node (như entrypoint.sh gốc) rồi, nếu DB còn trống,
# nạp dump dữ liệu đóng gói sẵn vào learning_outcomes. Chạy lại an toàn: dump chỉ nạp
# khi students rỗng; đã có dữ liệu thì bỏ qua (không --drop, không xóa dữ liệu đang chạy).
set -euo pipefail

PORT="${MONGO_PORT:-27017}"
RS="${MONGO_REPLSET:-rs0}"
DUMP_FILE="${LMS_DUMP_FILE:-/opt/loms/lms-data.archive.gz}"
DB_NAME="${LMS_DB_NAME:-learning_outcomes}"

mongod --port "$PORT" --replSet "$RS" --bind_ip_all &
MONGOD_PID=$!

trap 'kill -TERM "$MONGOD_PID"; wait "$MONGOD_PID" || true; exit 0' TERM INT

until mongosh --port "$PORT" --quiet --eval 'db.hello().ok' >/dev/null 2>&1; do
  sleep 1
done

mongosh --port "$PORT" --quiet --eval "
  try { rs.status() }
  catch (e) { rs.initiate({ _id: '$RS', members: [{ _id: 0, host: 'localhost:$PORT' }] }) }
" >/dev/null

until mongosh --port "$PORT" --quiet --eval 'db.hello().isWritablePrimary' | grep -q true; do
  sleep 1
done

# Lớp schema trước (giống entrypoint gốc): tạo collections/validators rỗng, chạy lại an toàn.
mongosh --port "$PORT" --quiet --file /opt/loms/database_import.js

# Nạp dump chỉ khi DB còn trống (students chưa có bản ghi nào). Dùng --drop ở đây là an toàn vì
# chỉ chạy trên DB trống; dữ liệu đang có thì nhánh này bị bỏ qua hoàn toàn.
STUDENT_COUNT="$(mongosh --port "$PORT" --quiet --eval "db.getSiblingDB('$DB_NAME').students.countDocuments({})")"
if [ "$STUDENT_COUNT" = "0" ] && [ -f "$DUMP_FILE" ]; then
  echo ">>> Nạp dump dữ liệu đóng gói từ $DUMP_FILE vào $DB_NAME ..."
  mongorestore --uri "mongodb://localhost:$PORT/$DB_NAME?directConnection=true" \
    --archive="$DUMP_FILE" --gzip --drop
else
  echo ">>> DB $DB_NAME đã có dữ liệu (students=$STUDENT_COUNT) hoặc không có dump; bỏ qua nạp dump."
fi

echo ">>> MongoDB sẵn sàng tại localhost:$PORT (replica set $RS)"
wait "$MONGOD_PID"
