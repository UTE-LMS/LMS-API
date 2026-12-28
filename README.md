# LMS-API

Backend của **Hệ thống quản lý, đo lường và phân tích chuẩn đầu ra chương trình đào tạo** (Learning Outcomes
Management and Analytics System, LOMS). Tiểu luận chuyên ngành CNTT, Trường HCM-UTE.

Hệ thống tiếp nhận kết quả có sẵn sau khi thi (điểm theo từng câu hỏi/tiêu chí) và đo lường mức đạt theo chuỗi
*câu hỏi/tiêu chí → CLO → PI → PLO → báo cáo → hành động cải tiến*, có phiên bản và truy vết về dữ liệu gốc.
Không tổ chức thi, không sinh đề, không lưu bài làm của sinh viên.

> **Trạng thái:** đang phát triển. Đã có API cho F01–F07 (xác thực và phân quyền, CTĐT/PLO/PI, học phần/đề cương/CLO,
> bài đánh giá, lớp học phần và nhập điểm, đo lường, báo cáo và truy vết). F08 (hành động cải tiến) tạm hoãn. Chưa triển khai staging.

## Công nghệ

Java 25, Spring Boot 4.1.3 (Maven), Spring Data MongoDB, Spring Security, Bean Validation, Apache POI, MongoDB (replica set).
Frontend: `LMS-UI` (Angular 21 + TypeScript).

## Yêu cầu môi trường

| Thành phần | Phiên bản | Ghi chú |
|---|---|---|
| JDK | 25 (đang cấu hình trong `pom.xml`) | Chờ xác nhận bộ phiên bản với Trung tâm CNPM |
| Docker | bản gần đây | Cách nhanh nhất để có MongoDB replica set kèm schema (xem bên dưới) |
| MongoDB | 8.x, chạy dạng **replica set** | Cần cho transaction khi xác nhận nhập điểm; thiết kế đã thử trên 8.2.6. Image Docker dùng `mongo:8.0` |
| `mongosh` | bản đi kèm MongoDB | Chỉ cần khi cài MongoDB trực tiếp trên máy, không dùng Docker |
| Maven | dùng wrapper `mvnw` đi kèm | Không cần cài riêng |

## Cài đặt và chạy

1. **Cấu hình.** Sao chép file mẫu (file thật bị `.gitignore`, không commit):

   ```
   copy src\main\resources\application.properties.example src\main\resources\application.properties
   ```

   Spring Boot 4 đọc kết nối MongoDB từ `spring.mongodb.uri`. Mặc định là
   `mongodb://localhost:27017/learning_outcomes?replicaSet=rs0`, khớp image Docker ở mục dưới. Chỉ đặt biến
   `MONGODB_URI` khi dùng cổng hoặc máy khác, ví dụ
   `set MONGODB_URI=mongodb://localhost:27018/learning_outcomes?replicaSet=rs0`.

   **Bắt buộc** đặt `JWT_SECRET` (từ 32 byte trở lên), thiếu thì ứng dụng không khởi động. Lần chạy đầu, khi `users` còn
   trống, đặt thêm `INITIAL_ADMIN_USERNAME`, `INITIAL_ADMIN_EMAIL`, `INITIAL_ADMIN_PASSWORD` để tạo tài khoản ADMIN đầu tiên.

2. **MongoDB + dựng schema** — chọn một trong hai cách (xem mục [MongoDB bằng Docker](#mongodb-bằng-docker)
   và [MongoDB cài sẵn trên máy](#mongodb-cài-sẵn-trên-máy)). Script dựng **28 collection** kèm validator và chỉ mục:
   27 collection có lớp `@Document`, và `improvement_actions` để dành cho F08 (tạm hoãn). Script **không nạp dữ liệu**;
   dữ liệu vào qua chức năng import, hoặc dữ liệu thử nghiệm với profile `demo` (`doc/demo-data.md`).
   Chi tiết thiết kế: `doc/GiaiThich_CoSoDuLieu.md`.

3. **Chạy ứng dụng:**

   ```
   mvnw.cmd spring-boot:run      # Windows
   ./mvnw spring-boot:run        # Linux/macOS
   ```

## MongoDB bằng Docker

Image `lms-mongo` (định nghĩa ở `docker/mongo/`) gói sẵn MongoDB 8 chạy **replica set một node `rs0`** và tự
nạp `doc/database_import.js` mỗi lần container khởi động. Chỉ cần Docker, không cần cài MongoDB hay `mongosh`.

```
docker build -f docker/mongo/Dockerfile -t lms-mongo .
docker run -d --name lms-mongo -p 27017:27017 -v lms-mongo-data:/data/db lms-mongo
```

Theo dõi bằng `docker logs lms-mongo`: script in số collection và chỉ mục đã tạo, rồi container in
`>>> MongoDB sẵn sàng tại localhost:27017 (replica set rs0)`.

| Việc | Lệnh |
|---|---|
| Tắt / bật lại (dữ liệu giữ nguyên trong volume) | `docker stop lms-mongo` / `docker start lms-mongo` |
| Mở shell vào CSDL | `docker exec -it lms-mongo mongosh "mongodb://localhost:27017/learning_outcomes?replicaSet=rs0"` |
| Xóa sạch và dựng lại từ đầu | `docker rm -f lms-mongo && docker volume rm lms-mongo-data`, rồi `docker run` lại |

Tùy chọn (truyền bằng `-e` khi `docker run`):

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `MONGO_PORT` | `27017` | Cổng MongoDB. **Phải trùng cổng publish** (`-p N:N`), vì replica set quảng bá địa chỉ `localhost:N` cho client. |
| `LOMS_DB` | `learning_outcomes` | Tên CSDL. |

Ví dụ khi cổng 27017 đã bị MongoDB khác trên máy chiếm, dùng 27018:

```
docker run -d --name lms-mongo -e MONGO_PORT=27018 -p 27018:27018 -v lms-mongo-data:/data/db lms-mongo
```

rồi đặt `MONGODB_URI=mongodb://localhost:27018/learning_outcomes?replicaSet=rs0`.

Lưu ý: container **không bật xác thực**, chỉ dùng cho phát triển trên máy cá nhân; không mở cổng này ra mạng ngoài.
Sửa `doc/database_import.js` xong thì build lại image (`docker build` như trên) rồi chạy lại container; script
chạy lại an toàn, chỉ tạo collection/chỉ mục còn thiếu và cập nhật validator. Script không xóa chỉ mục cũ: CSDL dựng
trước ngày 2026-12-26 cần chạy thêm `doc/migrations/fix-audit-entity-index.js` một lần (cách chạy ghi ở đầu tệp).

**Khi thiết kế CSDL đổi phiên bản**, script *không sửa* bản ghi đã có. Nếu dữ liệu cũ không còn hợp lệ thì dựng lại từ đầu.
Các bước sau **xóa toàn bộ dữ liệu trong volume**, nên chỉ làm khi trong đó chỉ có dữ liệu thử nghiệm:

```
docker build -f docker/mongo/Dockerfile -t lms-mongo .
docker rm -f lms-mongo
docker volume rm lms-mongo-data
docker run -d --name lms-mongo -p 27017:27017 -v lms-mongo-data:/data/db lms-mongo
```

## MongoDB cài sẵn trên máy

Dành cho trường hợp không dùng Docker. Cần MongoDB 8.x và `mongosh`.

1. Chạy `mongod` với `--replSet rs0`, rồi khởi tạo replica set một lần:

   ```
   mongosh --eval "rs.initiate()"
   ```

2. Dựng schema (chạy lại nhiều lần được, không xóa dữ liệu; đổi tên CSDL bằng biến `LOMS_DB`):

   ```
   mongosh "mongodb://localhost:27017" --file doc/database_import.js
   ```

## Kiểm thử và build

```
mvnw.cmd verify      # build + test + Spotless, SpotBugs, CPD, cổng coverage JaCoCo
```

Test tích hợp cần MongoDB replica set, mặc định ở cổng **27018** (đổi bằng `MONGODB_URI`). Các lớp test, tầng kiểm thử và
bảng truy vết AC ↔ test: `doc/test-plan.md`.

## Docker, CI/CD và triển khai

### Chạy ứng dụng bằng Docker

`Dockerfile` ở gốc repo dựng image đa tầng (build JDK 25 Temurin, chạy JRE 25 Alpine, user không phải root,
`HEALTHCHECK` tới `/actuator/health`). Không có secret trong image; mọi cấu hình đi qua biến môi trường
(`application.properties.example`). Ví dụ chạy cạnh container MongoDB của mục trên (dùng chung mạng của container Mongo để
địa chỉ `localhost:27017` mà replica set quảng bá vẫn đúng):

```
docker build -t lms-api:local .
docker run -d --name lms-api --network container:lms-mongo -e JWT_SECRET=<chuỗi ngẫu nhiên >= 32 byte> lms-api:local
```

Cổng 8080 khi đó nằm trên container `lms-mongo`, nên cần publish `-p 8080:8080` lúc tạo container Mongo.

**Nhập điểm từ tệp (F05b):** tệp CSV điểm gốc của từng lô được lưu trong thư mục `SCORE_IMPORT_STORAGE_DIR` (mặc định `./data/score-import`,
đã `.gitignore`; xem ADR 0013, nháp). Trong image, thư mục mặc định là `/app/data/score-import` (đã tạo sẵn cho user không phải root); hãy gắn volume vào đó (ví dụ `-v lms-score-import:/app/data/score-import`)
hoặc đặt `SCORE_IMPORT_STORAGE_DIR` tới thư mục khác đã gắn volume; nếu không tệp mất khi container được tạo lại và lô chưa xác nhận không thể kiểm tra/xác nhận tiếp.

**Giới hạn dung lượng tải tệp (TD-39):** mặc định nằm trong `src/main/resources/upload-defaults.properties` (được commit), nên có hiệu lực ở mọi cách chạy,
kể cả khi `application.properties` cục bộ là bản sao cũ. Con số 10 MB là đề xuất, chờ sinh viên và GVHD xác nhận.

| Biến môi trường | Mặc định | Ý nghĩa |
|---|---|---|
| `UPLOAD_MAX_FILE_SIZE` | `10MB` | Dung lượng tối đa của một tệp. Đổi thì phải đổi cả `IMPORT_MAX_BYTES` trong `import-file.util.ts` của LMS-UI |
| `UPLOAD_MAX_REQUEST_SIZE` | `21MB` | Dung lượng tối đa của cả yêu cầu. Phải lớn hơn 2 lần giới hạn tệp vì có endpoint nhận hai tệp. Cũng là mức Tomcat đọc bỏ khi từ chối, để client nhận được phản hồi 400 thay vì bị ngắt kết nối |

Tệp vượt giới hạn bị từ chối bằng 400 `VALIDATION_ERROR`. Nếu sau này đặt reverse proxy trước API thì giới hạn của proxy (ví dụ
`client_max_body_size` của nginx, mặc định 1 MB) cũng phải lớn hơn hoặc bằng `UPLOAD_MAX_REQUEST_SIZE`.

### Pipeline CI (`.github/workflows/ci.yml`)

Workflow viết cho repo riêng của LMS-API trên GitHub. Trong repo gộp (LMS-API, LMS-UI chung một gốc), tệp nằm ở thư mục con nên không tự chạy.

```mermaid
flowchart LR
  build[1 Build] --> lint[2 Lint + SpotBugs]
  build --> test[3 Test + JaCoCo >= 70%]
  build --> dep[4b Quet phu thuoc<br/>Trivy]
  sec[4a Quet secret<br/>gitleaks] --> img
  lint --> img
  test --> img
  dep --> img[5 Docker image<br/>Trivy image, push GHCR]
  img --> dep6[6 Deploy staging]
  dep6 --> smoke[6b Smoke] --> rb[6c Rollback neu smoke do]
```

| Chặng | Job | Ghi chú |
|---|---|---|
| 1 | `build` | `./mvnw -DskipTests package` |
| 2 | `lint` | `test-compile spotless:check spotbugs:check pmd:cpd-check` (cấu hình trong `pom.xml`); Sonar chỉ chạy khi có secret `SONAR_TOKEN` — **chưa có token nên chưa quét Sonar** |
| 3 | `test` | MongoDB 8.0 replica set `rs0` + `./mvnw verify` (cổng JaCoCo ≥ 70% dòng trong `pom.xml`, không đạt thì build lỗi); báo cáo JaCoCo là artifact `jacoco-report` |
| 4 | `secret-scan`, `dependency-scan` | gitleaks (toàn bộ lịch sử); Trivy trên JAR |
| 5 | `package-image` | build image, Trivy quét image, đẩy GHCR **chỉ** khi push vào `main` hoặc tag `v*.*.*`; PR chỉ build + quét |
| 6 | `deploy-staging`, `smoke-staging`, `rollback-staging` | chỉ ở `main` và khi biến repository `STAGING_ENABLED == 'true'`; **hiện chưa có nền tảng staging nên bị bỏ qua** |

Tag image: `sha-<7 ký tự commit>` (dùng để deploy/rollback) và `<YYYYMMDD>-<7 ký tự commit>` (với git tag `vX.Y.Z` thì là `X.Y.Z`); không có `latest`.
Thời gian commit → image: chưa có số ghi lại trong repo; workflow ghi số thật vào job summary khi chạy trên `main`.
Lần chạy GitHub Actions đầu tiên và các quyết định về pipeline: `doc/adr/0006-ci-cd-va-staging.md`.

### Staging

Khung triển khai (Docker Compose, `deploy.sh`, `rollback.sh`, `smoke.sh`) ở `deploy/staging/`, hướng dẫn đầy đủ ở
`doc/deploy/staging.md`: quy trình, health check (US-39), rollback, xem log, cảnh báo, danh sách biến môi trường, secret/variable cần tạo.
Nền tảng staging chưa được chọn (Q06, Q07) nên chưa có môi trường chạy thật.

## Cấu trúc

Dự án áp dụng mô hình kiến trúc phân tầng 3 lớp (**Package-by-Layer**) trực tiếp dưới `com.hcmute.lms.lmsapi` kết hợp các package `.impl` và interface trừu tượng nhằm tuân thủ nghiêm ngặt 5 nguyên lý **SOLID**:

```
src/main/java/com/hcmute/lms/lmsapi/
├── controller/         # Tầng Presentation: REST Controller (chỉ phụ thuộc Service interface)
├── dto/                # Request/response DTO, chia theo nhóm nghiệp vụ (auth, program, syllabus, assessment…)
├── service/            # Tầng Business Logic: interface nghiệp vụ
│   └── impl/           # Hiện thực nghiệp vụ, engine đo lường, kiểm tra phạm vi quyền
├── repository/         # Tầng Data Access: interface Spring Data MongoDB
│   └── impl/           # Truy vấn mở rộng dùng MongoTemplate
├── document/           # @Document và lớp nhúng của MongoDB
├── enums/              # Vai trò, trạng thái, loại lỗi…
├── mapper/             # Interface chuyển đổi document ↔ DTO
│   └── impl/           # Hiện thực mapper
├── exporter/           # Xuất CSV/XLSX cho phân tích và báo cáo
├── validator/          # Ràng buộc Bean Validation riêng
├── util/               # Đọc CSV/XLSX, checksum, chuẩn hóa chuỗi…
├── exception/          # Xử lý lỗi tập trung: AppException, ErrorCode, GlobalExceptionHandler
├── config/             # Spring Beans: SecurityConfig, JwtConfig, MongoConfig, seeder
└── filter/             # CorrelationIdFilter, MustChangePasswordFilter

src/main/resources/     # Cấu hình môi trường (application.properties.example)
docker/mongo/           # Cấu hình Docker MongoDB replica set dev
Dockerfile              # Image ứng dụng (đa tầng, user không root)
deploy/staging/         # Khung triển khai staging: compose, deploy.sh, rollback.sh, smoke.sh
.github/                # Workflow CI (ci.yml) và composite action (install-trivy, staging-ssh)
doc/                    # Tài liệu kỹ thuật, kiến trúc ADR, kế hoạch thực hiện
logsAI/                 # Nhật ký sử dụng AI (Rubric TC2.3)
```

## Tài liệu chính

- `doc/sdd/` — sơ đồ ngữ cảnh, component, ERD, sequence, triển khai; `doc/test-plan.md` — kế hoạch kiểm thử.
- `doc/GiaiThich_CoSoDuLieu.md` — giải thích thiết kế CSDL MongoDB; `doc/database_import.js` là script dựng CSDL.
- `doc/ke-hoach-xay-dung.md` — kế hoạch v0.3, backlog, lộ trình, rủi ro; `doc/plan/` — kế hoạch tách theo từng feature (F01…F08) để giao cho LLM hỗ trợ code.
- `doc/chot-feature-do-an.md` — đề xuất chốt danh sách tính năng (chưa ký); `doc/tom-tat-du-an-de-thao-luan.md` — tóm tắt để thảo luận.
- `doc/cam-ket-san-pham-metric.md` — bản cam kết Bước 3 (dự thảo).
- `doc/adr/` — quyết định thiết kế (ví dụ ADR 0006: CI/CD và staging; ADR 0017: phân quyền 4 vai trò).
- `doc/deploy/staging.md` — triển khai staging, health check, rollback, log, biến môi trường.
- `doc/coding-convention.md`, `doc/tech-debt.md`, `doc/rubric-checklist.md`.
- `doc/BS.md`, `doc/Misa.md` — kế hoạch và hướng dẫn đọc CTĐT.

## Quy trình đóng góp

Nhánh theo tác vụ (`feat/…`, `fix/…`), commit theo Conventional Commits, mở Pull Request, **sinh viên còn lại review**
trước khi merge vào `main`. Không commit secret hay dữ liệu sinh viên thật. Hai sinh viên cùng làm; xem
`doc/quy-trinh/phan-cong.md`.
