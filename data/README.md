# Dữ liệu mẫu LMS-API (seed cho partner)

File `lms-data.archive.gz` (~1.2MB) là `mongodump --archive --gzip` của database
`learning_outcomes` tại thời điểm 2026-12-10 (369k+ documents ở 27 collection,
đã gồm 300 chương và backfill `chapterIds` 705/706 bài theo ADR 0020 + mục 4).
File này **không** chứa mật khẩu
của người dùng thật — collection `users` trong dump mang hash BCrypt của tài
khoản demo/dev local, partner dùng để đăng nhập demo hoặc tự tạo admin mới.

> CẢNH BÁO: dump chứa điểm số/sinh viên/giảng viên của môi trường local.
> Chỉ chia sẻ trong nhóm đồ án, không public, không commit lên repo public.

## Cách nạp (máy partner)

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

Kiểm chứng nhanh sau khi nạp:

```powershell
mongosh "mongodb://localhost:27018/learning_outcomes?directConnection=true" --eval "db.assessments.countDocuments({chapterIds:{$exists:true,$ne:[]}})"
# kỳ vọng: 705 (1 bài test ITEST còn rỗng vì syllabus của nó không có CLO/chương)
```
