# Dữ liệu mẫu LMS-API (seed cho partner)

File `lms-data.archive.gz` là `mongodump --archive --gzip` của database
`learning_outcomes` cục bộ ngày 2026-12-21, sau khi xóa phiên bản FINTECH
`2025.v1` và dữ liệu riêng của phiên bản đó. FINTECH `2024.v2` vẫn ở trạng thái
`ARCHIVED`. Đây là mốc dữ liệu để phục hồi môi trường kiểm thử.

> CẢNH BÁO: dump chứa điểm số/sinh viên/giảng viên của môi trường local.
> Chỉ chia sẻ trong nhóm đồ án, không public, không commit lên repo public.

## Cách nạp (máy partner)

Lệnh `mongorestore --drop` bên dưới ghi đè các collection có trong bản dump.
Sao lưu dữ liệu hiện tại trước khi chạy. Các collection chỉ tồn tại trong DB
đích mà không có trong dump không được tự động xóa.

1. Build và chạy Mongo replica set như thường lệ (xem `docker/mongo/`,
   `README.md`): image `lms-mongo` chỉ chứa schema (`database_import.js`),
   **không** chứa dữ liệu — dữ liệu nằm trong dump dưới đây.

   ```powershell
   docker build -f docker/mongo/Dockerfile -t lms-mongo .
   docker run -d --name lms-mongo -p 27018:27018 -e MONGO_PORT=27018 -v lms-mongo-data:/data/db lms-mongo
   ```

2. Nạp dump vào DB `learning_outcomes` (mongorestore có trong image):

   ```powershell
   docker cp data/lms-data.archive.gz lms-mongo:/tmp/lms-data.archive.gz
   docker exec lms-mongo mongorestore --uri "mongodb://localhost:27018/learning_outcomes?directConnection=true" --archive=/tmp/lms-data.archive.gz --gzip --drop
   ```

3. Chạy backend như thường lệ; `InitialAdminSeeder` tự bỏ qua vì đã có users.

Kiểm chứng nhanh sau khi nạp, trong `mongosh`:

```javascript
const fintech = db.programs.findOne({code: 'FINTECH'});
db.program_versions.find({programId: fintech._id}, {version: 1, status: 1});
// Mốc 2026-12-21: chỉ còn 2024.v2 (ARCHIVED).
```

`docker/mongo/Dockerfile.dump` hiện dùng tệp dump có ngày 2026-12-11 riêng,
không tự lấy mốc `lms-data.archive.gz` mới này.
