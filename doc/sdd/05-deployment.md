# Sơ đồ triển khai (deployment)

> **Cập nhật đối chiếu mã & workflow thực tế ngày 2026-12-26.** Đã có môi trường phát triển cục bộ (Docker MongoDB `rs0`) và workflow CI/CD 6 chặng cho GitHub Actions. Khung triển khai staging (`deploy/staging/`, `Dockerfile`) đã có sẵn nhưng chưa bật (`STAGING_ENABLED` chưa cấu hình).

## 1. Sơ đồ

```mermaid
flowchart TB
    subgraph dev["Máy phát triển"]
        ng["LMS-UI (Angular 21)"]
        app["LMS-API (./mvnw spring-boot:run, Java 25)"]
        mongoDev[("Docker lms-mongo<br/>mongo:8.0, rs0, port 27017")]
        ng -- "HTTP + Bearer JWT" --> app
        app -- "spring.mongodb.uri" --> mongoDev
    end

    subgraph gh["GitHub Actions (.github/workflows/ci.yml — 6 chặng)"]
        s1["1. build<br/>./mvnw package"]
        s2["2. lint<br/>Spotless + SpotBugs + PMD CPD (+ Sonar nếu có token)"]
        s3["3. test<br/>Mongo 8.0 rs0 + ./mvnw verify + JaCoCo >= 70%"]
        s4a["4a. secret-scan<br/>Gitleaks (history)"]
        s4b["4b. dependency-scan<br/>Trivy trên JAR"]
        s5["5. package-image<br/>Dockerfile + Trivy image + push GHCR"]
        s6["6. deploy-staging<br/>SSH deploy.sh -> smoke.sh -> auto rollback.sh"]
        s1 --> s2 --> s5
        s1 --> s3 --> s5
        s1 --> s4b --> s5
        s4a --> s5 --> s6
    end

    dev -- "git push / PR" --> s1
    dev -- "git push / PR" --> s4a
```

## 2. Chi tiết môi trường & căn cứ

- **Máy phát triển**:
  - MongoDB chạy container `lms-mongo` build từ `docker/mongo/Dockerfile` (replica set `rs0`, nạp `doc/database_import.js`).
  - Biến môi trường cấu hình qua `application.properties` (tham khảo `src/main/resources/application.properties.example`): `MONGODB_URI`, `JWT_SECRET` (bắt buộc ≥ 32 bytes, fail-fast nếu thiếu), `GOOGLE_CLIENT_ID`, `APP_CORS_ALLOWED_ORIGINS`, `SCORE_IMPORT_STORAGE_DIR`, `UPLOAD_MAX_FILE_SIZE`, `UPLOAD_MAX_REQUEST_SIZE`, `INITIAL_ADMIN_*`.
- **CI/CD (`.github/workflows/ci.yml`)**:
  - 9 job chia 6 chặng: `lint`, `test`, `dependency-scan` chạy song song sau `build`; `secret-scan` chạy độc lập; `package-image` chờ cả bốn. Job `test` ghim `ubuntu-22.04` cho MongoDB `8.0` `rs0`, các job khác dùng `ubuntu-24.04`.
  - Đóng gói container bằng `Dockerfile` (multi-stage build, `HEALTHCHECK` gọi `http://127.0.0.1:8080/actuator/health`).
- **Staging (`doc/deploy/staging.md`, `deploy/staging/`)**:
  - Đã có script `deploy.sh`, `smoke.sh`, `rollback.sh`, `.env.example`, nhưng job `deploy-staging` đang gating bởi `vars.STAGING_ENABLED == 'true'` và chưa có máy chủ staging thực tế (cần hoàn tất trước khi bảo vệ để đạt cổng **G6**).
  - `SONAR_TOKEN` chưa cấu hình nên bước SonarCloud trong chặng `lint` đang được bỏ qua có điều kiện.
