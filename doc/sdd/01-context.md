# Sơ đồ ngữ cảnh (context)

> **Cập nhật đối chiếu mã thực tế ngày 2026-12-26.** Chỉ vẽ các thành phần đã có trong mã và hạ tầng CI/CD hiện hành; phần chưa triển khai thực tế nêu rõ ở mục 3.

## 1. Sơ đồ

```mermaid
flowchart LR
    subgraph users["Người dùng (4 vai trò trong enum Role — ADR 0017)"]
        admin["ADMIN"]
        dean["DEAN"]
        vicedean["VICE_DEAN"]
        lecturer["LECTURER"]
    end

    ui["LMS-UI<br/>Angular 21 (repo riêng)"]
    google["Google OAuth2 JWK<br/>(xác thực ID Token — ADR 0016)"]
    api["LMS-API<br/>Spring Boot 4.1.3, Java 25<br/>REST JSON, tiền tố /api/v1"]
    db[("MongoDB 8.0<br/>replica set rs0<br/>CSDL learning_outcomes")]
    gha["GitHub Actions<br/>6 chặng CI/CD"]

    admin --> ui
    dean --> ui
    vicedean --> ui
    lecturer --> ui
    ui -- "HTTP + Bearer JWT (CORS theo app.cors.allowed-origins)" --> api
    api -- "Tải JWK công khai xác thực Google ID Token" --> google
    api -- "Spring Data MongoDB, giao dịch đa tài liệu" --> db
    gha -. "build, lint, test+JaCoCo, gitleaks+trivy, docker, staging" .-> api
```

## 2. Giải thích và căn cứ trong mã

| Thành phần | Nội dung | Căn cứ đã đọc |
|---|---|---|
| Người dùng | 4 giá trị `Role` (ADR 0017): `ADMIN` (quản trị toàn hệ thống), `DEAN` (Trưởng khoa, quản lý toàn diện CTĐT/học phần/đề cương/lớp thuộc Khoa), `VICE_DEAN` (Phó khoa, hỗ trợ quản lý CTĐT/học phần/đề cương thuộc Khoa), `LECTURER` (giảng viên biên soạn đề cương được phân công, tự khóa ma trận đề lớp phụ trách, nhập điểm). | `enums/Role.java`, `@PreAuthorize` trong `controller/*`, `SecurityConfig`, `ScopeAuthorizationServiceImpl` |
| LMS-UI | Giao diện Angular 21 gọi API qua HTTP; **không** truy cập MongoDB. | `CLAUDE.md`, rule 02 |
| LMS-API | Ứng dụng Spring Boot `4.1.3` (Java 25), stateless, xác thực JWT HS256 (Nimbus OAuth2 Resource Server) + Google ID Token (ADR 0016), CORS theo `app.cors.allowed-origins`. | `pom.xml`, `SecurityConfig`, `JwtConfig`, `GoogleIdTokenVerifierImpl` |
| MongoDB | Một CSDL `learning_outcomes`, chạy **replica set** `rs0` để hỗ trợ multi-document transaction; kết nối qua `spring.mongodb.uri` (`MONGODB_URI`). | `application.properties.example`, `MongoConfig`, `docker/mongo/` |
| GitHub Actions | Pipeline 6 chặng: (1) `build`, (2) `lint` (Spotless, SpotBugs, PMD CPD, Sonar tùy chọn), (3) `test` (MongoDB `rs0` + `./mvnw verify` + JaCoCo ≥ 70%), (4a) `secret-scan` (Gitleaks), (4b) `dependency-scan` (Trivy), (5) `package-image` (Docker + Trivy + GHCR), (6) `deploy-staging` + `smoke-staging` + `rollback-staging`. | `.github/workflows/ci.yml`, `Dockerfile`, `deploy/staging/` |

## 3. Chưa triển khai thực tế (không vẽ như đang chạy)

- Không có `websocket`, không có gửi `mail`, không có ML (đã loại bỏ khỏi `pom.xml` và CSDL).
- Tệp điểm gốc (F05b) lưu trong thư mục cục bộ theo `app.score-import.storage-dir` (ADR 0013).
- F08 (cải tiến) tạm hoãn: `improvement_actions` có trong `doc/database_import.js`, chưa có `@Document`/module trong `src/main/java`.
- Môi trường staging đã có script/workflow (`.github/workflows/ci.yml`, `deploy/staging/`) nhưng **chưa bật** (`STAGING_ENABLED` chưa cấu hình → 0 lần deploy thật — xem [`05-deployment.md`](05-deployment.md)).
