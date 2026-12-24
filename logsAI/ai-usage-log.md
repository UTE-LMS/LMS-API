# Nhật ký sử dụng AI (AI Usage Log)

Phục vụ Rubric TC2.3 và Mục 8 #5. Nhật ký của repo `LMS-API`; repo `LMS-UI` có nhật ký riêng tại `D:\TLCN\LMS-UI\logsAI\ai-usage-log.md` (cùng định dạng). Khi nộp, gộp hai nhật ký.
Quy tắc ghi: `.claude/rules/01-ai-usage-and-ownership.md`.

- Ghi đúng sự thật; kê khai phải khớp `git log` và phần vấn đáp (mâu thuẫn = G4).
- Agent điền các cột về công cụ, phạm vi, prompt, file. Cột **"Sinh viên đã sửa/rà soát"** và **"Commit"** do sinh viên điền sau khi đọc và hiểu mã.
- Mỗi vị trí mã AI sinh phải được sinh viên giải thích được (mục tiêu 100% khi hội đồng chọn ≥ 5 vị trí).
- Cột "Sinh viên": `git config user.name` hiện là `TinMH`, chưa rõ là IBS hay IT nên để _chờ điền_.
- Cột "Prompt chính" chỉ tóm tắt yêu cầu, không chép nguyên văn câu lệnh. Ngày 2026-10-27 nhật ký được gộp từ 14 dòng thành 8; bản 13 dòng gần nhất nằm ở commit `ee14d8f` (`git show ee14d8f:logsAI/ai-usage-log.md`). Ngày 2026-10-28 rút gọn cột prompt và phạm vi dòng 10.

## A. Nhật ký phiên làm việc

| # | Ngày | Sinh viên | Repo | Công cụ / mô hình | Phạm vi | Prompt chính (tóm tắt) | File AI sinh/sửa | Sinh viên đã sửa/rà soát | Kiểm chứng đã làm | Commit |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | 2026-10-20 | _chờ điền_ | LMS-API, LMS-UI | Claude Code, claude-sonnet-5-5 | Soạn và chỉnh bộ rule cho agent (5 lượt yêu cầu trong ngày): rule theo Rubric; chốt công nghệ; chuyển nhật ký sang `logsAI/`; đồ án nhóm 2 sinh viên; mỗi repo một nhật ký; bảng theo dõi minh chứng | Đặt rule để agent không vi phạm Rubric; chốt công nghệ (Angular hiện đại, không AngularJS 1.x); log để trong `logsAI/`; repo làm chung 2 sinh viên | `CLAUDE.md`, `LMS-UI/CLAUDE.md`, `.claude/rules/01…05`, `logsAI/ai-usage-log.md`, `doc/rubric-checklist.md` | _Chờ sinh viên rà soát_ | Đối chiếu `Rubric…md` (ngưỡng, mã G/V), `BS.md` §2, `Misa.md` §4 và §9, `pom.xml`, `package.json`; grep không còn đường dẫn log cũ. Chưa chạy build/test vì chưa có mã | PR #1 (nhánh `chore/project-setup`); sinh viên đối chiếu từng mục với `bca824c`, `9734703` |
| 2 | 2026-10-20 | _chờ điền_ | LMS-API | Claude Code, claude-sonnet-5-5 | Chuyển `pom.xml` từ JPA/PostgreSQL sang MongoDB | "sửa pom.xml sang MongoDB đi" | `pom.xml`, `CLAUDE.md` | _Chờ sinh viên rà soát_ | Artifact `spring-boot-starter-data-mongodb` và `-mongodb-test` 4.1.0 có trên Maven Central; `mvnw test` (Java 25.0.1): context khởi động, Spring Data MongoDB được nạp (chỉ có test mẫu `contextLoads`) | PR #1 |
| 3 | 2026-10-20 | _chờ điền_ | LMS-API, LMS-UI | Claude Code, claude-sonnet-5-5 | Soạn kế hoạch xây dựng `doc/ke-hoach-xay-dung.md` (v0.1) rồi nâng v0.2: đang tuần 5, bỏ ML, hỗ trợ chéo, lệch tài liệu thì theo CSDL; đồng bộ rule | Lập kế hoạch xây dựng từ các file doc; đang tuần 5, bỏ ML, không phân công cứng, lệch tài liệu thì theo CSDL | `doc/ke-hoach-xay-dung.md`, `CLAUDE.md`, `LMS-UI/CLAUDE.md`, `.claude/rules/02…`, `05…` | _Chờ sinh viên rà soát. Số NFR/KPI và phân công IBS/IT là đề xuất của AI_ | Đối chiếu F01–F08, 30 collection, Q01–Q16, ngưỡng Mức 5; đọc `git log` hai repo (mỗi repo 1 commit ngày 2026-08-07); đếm lại 40 story (32 M + 7 S + 1 C); grep `ml_experiments` trong `database_import.js` (có khai báo, chưa dùng). Không chạy mã | PR #1 |
| 4 | 2026-10-20 | _chờ điền_ | LMS-API | Claude Code, claude-sonnet-5-5 | Soạn dự thảo K1 và hồ sơ hỗ trợ; sửa `.gitignore`; README; khung CI | "bạn hãy làm theo hướng bạn nghĩ tối ưu nhất" | `doc/cam-ket-san-pham-metric.md`, `doc/quy-trinh/phan-cong.md`, `doc/coding-convention.md`, `doc/tech-debt.md`, `README.md`, `.gitignore`, `src/main/resources/application.properties.example`, `.github/workflows/ci.yml`; gỡ `application.properties` khỏi git index | _Chờ sinh viên rà soát. K1, phân công, convention là DỰ THẢO; KPI/NFR là đề xuất của AI_ | Chạy thực nghiệm xác định property Mongo của Spring Boot 4 (xem B1); `mvnw verify` BUILD SUCCESS; `git check-ignore`: `application.properties` bị ignore, `.example` thì không. **Chưa kiểm chứng:** cú pháp và lần chạy thật của `ci.yml` trên GitHub | PR #1 (`619baa0` là workflow CI) |
| 5 | 2026-10-21 | _chờ điền_ | LMS-API | Claude Code, claude-sonnet-5-5 | Tóm tắt kế hoạch thành `doc/tom-tat-du-an-de-thao-luan.md` để hai sinh viên thảo luận | Tóm tắt đầu ra của dự án thành file .md để thảo luận | `doc/tom-tat-du-an-de-thao-luan.md` | _Chờ sinh viên rà soát. Chỉ tổng hợp lại tài liệu có sẵn; mục [ĐỀ XUẤT]/[CHỜ XÁC NHẬN] giữ nguyên_ | Đọc 4 file nguồn; đếm lại story và collection; ghi vào mục thảo luận 2 chỗ lệch giữa kế hoạch và bản cam kết (tên K1–K6 trùng giữa cổng và KPI; 6 so với 7 KPI). **Chưa kiểm chứng:** phần "hiện trạng" chưa đối chiếu lại `pom.xml` và CI | `947cf04` |
| 6 | 2026-10-23 | _chờ điền_ | LMS-API | Claude Code, claude-sonnet-5-5 | Dựng MongoDB replica set bằng Docker, nạp `database_import.js`, đóng gói image; cập nhật README | Dựng MongoDB trên Docker, nạp data trong doc; đóng gói image, cập nhật README | `docker/mongo/Dockerfile`, `entrypoint.sh`, `Dockerfile.dockerignore`, `.gitattributes`, `README.md`, `application.properties.example` | _Chờ sinh viên rà soát. Cổng mặc định, tag `mongo:8.0`, không bật xác thực là lựa chọn của AI cho môi trường dev_ | Build image; `rs.status` ra PRIMARY; script nạp 30 collection (7 PLO, 17 PI); khởi động lại không nhân đôi dữ liệu; `LOMS_DB`/`LOMS_SAMPLE` có tác dụng; `docker stop` thoát mã 0 (xem B2). `mvnw spring-boot:run` với `MONGODB_URI` cổng 27018: driver thấy `REPLICA_SET_PRIMARY` của `rs0`, Tomcat lên cổng 8080. **Chưa kiểm chứng:** mặc định cổng 27017 (máy có MongoDB cục bộ chiếm cổng); app chưa có repository nên chưa đọc dữ liệu thật; chưa thử trên Linux/macOS | PR #2 (`cbf22ac`, `b1cc1bb`) |
| 7 | 2026-10-23 | _chờ điền_ | LMS-API | Claude Code, claude-sonnet-5-5 | Cập nhật CSDL lên v0.5 theo `PLO_DB_UPDATE.md`; chốt danh sách feature đồ án | Sửa CSDL theo `PLO_DB_UPDATE.md`; tạo file chốt feature | `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md` (v0.4 → v0.5), `doc/chot-feature-do-an.md` (mới) | _Chờ sinh viên rà soát. Các điểm lệch phạm vi/nguyên tắc (duyệt ma trận đề thi, `irmWeights`, `departmentId`) và danh sách C/MR/K là đề xuất của AI, chưa được GVHD/Khoa duyệt_ | Chạy `database_import.js` hai lần trên MongoDB 8.0 (30 collection, 62 chỉ mục, không nhân đôi seed) và 59 ca chấp nhận/từ chối validator: 59 đạt. Bổ sung ngoài `PLO_DB_UPDATE.md`: `calculation_runs.scopeRef`, chỉ mục khóa chạy theo `PENDING`/`PROCESSING`, `scope.cohort`/`termId` trong `aggregate_results`. **Chưa kiểm chứng:** MongoDB 8.2.6 (chỉ thử 8.0) | `9977777`, `947cf04` |
| 8 | 2026-10-27 | _chờ điền_ | LMS-API | Claude Code, claude-sonnet-5-5 | (a) Đồng bộ kế hoạch, cam kết, rule, README với CSDL v0.5 và thêm ADR 0001 (nháp); (b) tách commit và push `feat/docker-mongo`; (c) tách kế hoạch thành `doc/plan/` theo feature để giao cho LLM; (d) ghi công thức `PLO_DB_UPDATE.md` §4 làm công thức triển khai và liệt kê công thức còn thiếu (CT-01…CT-11, Q20–Q23) để hỏi GVHD; (e) gộp nhật ký này | Cập nhật doc/plan/README theo CSDL mới và import lại DB; tách commit, push; chia plan theo feature; ghi công thức còn thiếu để hỏi GVHD; xóa log thừa | `doc/ke-hoach-xay-dung.md` (v0.3), `tom-tat-…`, `cam-ket-…`, `chot-feature-…`, `GiaiThich` §8 (Q20–Q23), `CLAUDE.md`, `.claude/rules/02…`, `doc/adr/0001-…` (mới), `README.md`, `doc/plan/` (11 file mới), `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát. AC, API, luồng trạng thái trong `doc/plan/` và ADR 0001 là bản nháp của AI. Danh sách CT-01…CT-11 có thể còn sót, IBS rà lại_ | Image `lms-mongo` build lại, chạy container tạm cổng 27019: 30 collection, 92 chỉ mục (62 + 30 `_id`), `plos.category`, `program_versions.totalCredits`, validator từ chối `APPROVED` với `isLocked=false` (mã 121), chấp nhận `DEPARTMENT_HEAD`; container tạm đã dừng. Tính tay lại ví dụ công thức bằng awk (CLO1 0,8; CLO2 0,57778; PI1 0,8; PI2 0,52727; PI1 FROM_CLOS 0,66667) khớp. Quét secret thủ công trên các dòng thêm (chưa cài gitleaks). Lỗi AI: xem B3–B5. **Chưa làm:** dựng lại container `lms-mongo` chính (lệnh xóa container/volume cũ bị hệ thống từ chối, container cũ còn dữ liệu v0.4); xóa "file thừa" (người dùng chưa chọn); chưa chạy `mvnw verify` (không đổi mã Java) | `9977777`, `947cf04`, `c9def16`, `db7ffa9`, `ee14d8f`, `4377683`, `f29fb3b`, `3d2e8bb` (đã push); sửa nhật ký này ở commit sau `3d2e8bb` |
| 9 | 2026-10-27 | TinMH (IT) | LMS-API (kết nối LMS-UI) | Claude Code, claude-sonnet-5-5 | Triển khai Bước 00: Nền tảng dùng chung (US-39, US-40); tái cấu trúc 3 tầng (Package-by-Layer ở cấp gốc kết hợp `.impl` tuân thủ 5 nguyên lý SOLID); kiểm thử MongoDB 8.0 Replica Set; CI PR; ADR 0002; hợp đồng API liên repo; cập nhật nợ kỹ thuật TD-04, TD-12 | Triển khai Bước 00 (US-39, US-40), CI chạy MongoDB 8.0 replica set khi tạo PR, khởi tạo `API-CONTRACT.md`; mô hình 3 tầng, package-by-layer kèm `.impl` | `pom.xml`, `src/main/java/com/hcmute/lms/lmsapi/{controller,dto,service,service/impl,repository,repository/impl,document,mapper,mapper/impl,exception,config,filter}/*`, `src/test/java/...`, `.github/workflows/ci.yml`, `doc/adr/0002-nen-tang-chung-step-00.md`, `doc/coding-convention.md`, `doc/plan/00-nen-tang-chung.md`, `doc/tech-debt.md`, `LMS-UI/doc/API-CONTRACT.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw verify` kiểm thử 100% pass với container MongoDB replica set rs0; test MockMvc kiểm chứng US-40 (400, 401, 403, 404, 409, 422, 500 không lộ stack trace); integration test rollback transaction; test Actuator health/info đạt 200 OK; CI workflow cấu hình service MongoDB 8.0 rs0 nạp schema validator | _Chờ sinh viên điền commit_ |
| 10 | 2026-10-27 | TinMH (IT) / IBS | LMS-API | Teamwork Agent, Gemini / Claude | Triển khai F01 (Người dùng và phân quyền) qua PR 2–PR 5: (PR 2) ADR 0003, `tokenVersion`, `User`, `PasswordPolicyValidator`, `InitialAdminSeeder`; (PR 3) US-01 xác thực Nimbus OAuth2 Resource Server, `/api/v1/auth/login|logout|me`; (PR 4) US-02 CRUD `/api/v1/users/**`, 3 guard bảo vệ ADMIN; (PR 5) US-03 `CourseSection`, `ScopeAuthorizationService`, tài liệu vấn đáp F01, cập nhật CI | Triển khai API F01, lập ADR 0003, đồng bộ tài liệu CSDL, theo kiến trúc 3 tầng (ADR 0002); tách commit rõ ràng | `pom.xml`, `.github/workflows/ci.yml`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/database_import.js`, `doc/adr/0003-xac-thuc-phan-quyen-f01.md`, `doc/de-van-dap/f01-xac-thuc-phan-quyen.md`, `doc/plan/F01-nguoi-dung-phan-quyen.md`, `doc/tech-debt.md`, `src/main/java/com/hcmute/lms/lmsapi/{config,controller,document,dto,exception,mapper,repository,service,util,validator}/**`, `src/test/java/com/hcmute/lms/lmsapi/**`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `./mvnw -B verify` pass 100% (425 tests, 0 failures, 0 errors, JaCoCo >= 70% với overall ~84%, `service.impl` 91%, `controller` 92%, `filter` 100%); kiểm chứng độc lập chống timing attack, thu hồi phiên khi logout/khóa rồi mở khóa, 3 guard bảo vệ ADMIN, quy tắc `lecturerIds` độc lập, strict empty scope của VIEWER, fail-closed khi chỉ có `programIds`, và nạp quyền động từ DB mỗi request | `b1fcd3e`, `53e7243`, `74916b1`, `be1d4ef`, `137c184` (nhánh `feat/f01-user-auth-and-authorization`) |
| 11 | 2026-10-28 | TinMH (chờ xác nhận IBS/IT) | LMS-API | Claude Code, claude-sonnet-5-5 | Tách enum nghiệp vụ (`Role`, `UserStatus`, `AuditAction`, `AccessType`) ra package `enums` ở cấp gốc (trước đó `AccessType` nằm ở `dto`, 3 enum còn lại ở `document`); `ErrorCode` giữ ở `exception`; cập nhật tài liệu | Phản biện vị trí enum trong `document`; tách enum ra package riêng ở gốc | `enums/*.java` (git mv), `document/{User,RoleAssignment,AuditLog}.java` (thêm import), các file import 4 enum này (main + test, gồm chuỗi SpEL `T(...AccessType)`), `doc/coding-convention.md`, `doc/plan/00-nen-tang-chung.md`, `doc/adr/0002-nen-tang-chung-step-00.md` (sơ đồ package) | _Chờ sinh viên rà soát. Giữ tên package `document`; không đổi thành `domain`_ | `mvnw test-compile` thành công; `ScopeAuthorizationServiceImplTest`, `UserScopeEmpiricalChallengeTest`, `UserScopeTest` pass. **Chưa kiểm chứng:** test tích hợp (cần MongoDB `localhost:27018`, đang không chạy nên báo `MongoTimeoutException`), đặc biệt chuỗi SpEL trong `ScopeAuthorizationTestController` | chưa commit |
| 12 | 2026-10-28 | TinMH (chờ xác nhận IBS/IT) | LMS-API | Claude Code, claude-sonnet-5-5 | Sửa CI treo ở bước khởi động MongoDB: vòng chờ `until … ping` lặp vô hạn khi container `mongodb` đã thoát; thêm `concurrency` hủy run cũ khi có commit mới; tìm ra nguyên nhân mongod thoát (kernel runner ≥ 6.19, SERVER-121912) và ghim `runs-on: ubuntu-22.04`; rút gọn nhật ký này | Dán log CI "container … is not running"; "chỉnh lại log AI, xóa bớt prompt thừa"; "commit mới lên PR thì hủy CI đang chạy trước" | `.github/workflows/ci.yml` (hàm `wait_for`: tối đa 60 lần, kiểm tra container còn chạy, in `docker logs mongodb` rồi `exit 1`; khối `concurrency`), `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | Đọc log run treo/xanh/đỏ bằng `gh`: mongod thoát với "Linux kernel versions 6.19 and newer has a known incompatibility". Đọc ticket SERVER-121912, -125742, -121885 (bản vá 8.0.30 chỉ bỏ chặn trên kernel ≥ 7.0.14, không sửa kernel 6.19–7.0.13). **Chưa kiểm chứng:** `ubuntu-22.04` có tránh được kernel lỗi hay không (cần xem dòng `Runner kernel` qua nhiều lần chạy). **Sai sót AI:** đề xuất ghim bản vá 8.0 mới hơn, sau đọc ticket thấy không sửa được | chưa commit |
| 13 | 2026-10-28 | TinMH (chờ xác nhận IBS/IT) | LMS-API | Claude Code, claude-sonnet-5-5 | Chuyển quyền xác nhận nội dung CTĐT, PLO, PI (US-08) từ `PROGRAM_MANAGER` sang `QA_OFFICER` trong tài liệu; thêm ADR 0004 (đề xuất, chờ Q08) | Hỏi các vai trò trong dự án và ai duyệt CTĐT/PLO; phản biện tạo vai trò Trưởng khoa hay gắn quyền vào vai trò cũ; "chỉnh lại cho QA duyệt chương trình đào tạo, PLO" | `doc/plan/F02-ctdt-plo-pi.md`, `doc/chot-feature-do-an.md`, `doc/adr/0004-qa-xac-nhan-ctdt-plo.md` (mới), `doc/plan/F01-nguoi-dung-phan-quyen.md` (§9 ghi chú chuyển giao F02), `doc/de-van-dap/f01-xac-thuc-phan-quyen.md` (bỏ "Trưởng khoa" gán cho `PROGRAM_MANAGER`), `enums/Role.java` (chỉ sửa javadoc `QA_OFFICER`), `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát. Lựa chọn QA_OFFICER và việc gồm cả `program_versions`, `pis` là đề xuất của AI, chưa được Khoa/GVHD duyệt_ | Đọc `Role.java`, F01, F02, `chot-feature-do-an.md` §6, `database_import.js`; grep `src/` không có mã F02 nên không sửa mã. Không chạy build/test (chỉ đổi tài liệu). **Chưa đồng bộ:** `GiaiThich_CoSoDuLieu.md` §8 (Q08), `tom-tat-du-an-de-thao-luan.md` | chưa commit |
| 14 | 2026-10-29 | TinMH (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Hoàn thiện và kiểm chứng toàn diện phân hệ F02 (Chương trình, phiên bản CTĐT, PLO, PI, đóng góp học phần I/R/M, quy trình xác nhận QA) | Tiếp tục code và hoàn thiện F02 dựa trên logsAI/F02-compaction.md | `src/main/java/com/hcmute/lms/lmsapi/{controller,document,dto,enums,mapper,mapper/impl,repository,repository/impl,service,service/impl,util}/**`, `src/test/java/...`, `doc/plan/F02-ctdt-plo-pi.md`, `logsAI/F02-compaction.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test -Dtest=ProgramIntegrationTest` pass 3/3 test suites (xác thực, phân quyền, chuyển trạng thái DRAFT->ACTIVE->ARCHIVED, validate mã regex, kiểm tra trùng lặp, QA verification theo program scope, dọn dẹp dữ liệu test); `mvnw -B verify` đạt BUILD SUCCESS với 496/496 test pass (0 failures, 0 errors), JaCoCo check đạt 100% ngưỡng quy định | chưa commit |
| 15 | 2026-11-02 | TinMH (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Chốt câu hỏi Q17: loại bỏ collection `departments` và bỏ trường `courses.departmentId`, giữ vai trò `DEPARTMENT_HEAD` duyệt ma trận đề thi phân quyền trực tiếp qua `scope.courseIds` | "bỏ collection departments và giữ role DEPARTMENT_HEAD" | `Course.java`, `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/chot-feature-do-an.md`, `doc/ke-hoach-xay-dung.md`, `doc/tom-tat-du-an-de-thao-luan.md`, `doc/plan/F03-hoc-phan-clo.md`, `doc/plan/F04-bai-danh-gia.md`, `doc/PLO_DB_UPDATE.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test-compile` thành công; `mvnw test -Dtest=ScopeAuthorizationServiceImplTest` chạy 33/33 test pass; kiểm chứng tài liệu khớp 100% không còn tham chiếu tới collection `departments` hay `departmentId` | chưa commit |
| 16 | 2026-11-02 | TinMH (chờ xác nhận IBS/IT) | LMS-API, LMS-UI | Claude Code, claude-sonnet-5-5 (điều phối + 6 subagent song song) | Hoàn thiện nhóm F00 (nền tảng, CI/CD, chất lượng, tài liệu, khung test): tạo 80 issue GitHub (48 API, 32 UI) từ `doc/plan/`; API — PR #59 (tài liệu: test plan, sơ đồ, NFR đề xuất, hướng dẫn bảo vệ `main`), #60 (CI ≥ 6 chặng, Dockerfile, khung staging), #61 (khung test tích hợp, 317 test mới, seed demo, sửa lỗi enum ordinal), #62 (Spotless/SpotBugs/CPD/Sonar, sửa cổng JaCoCo, gỡ websocket/mail, nâng Spring Boot 4.1.2); UI — PR #41 (thành phần dùng chung, xử lý lỗi), #42 (ADR SSR, coverage, CI, Docker, Playwright + axe) | "làm các issue F00, hoàn thiện toàn bộ"; quyết định: staging chỉ chuẩn bị, bảo vệ `main` chỉ viết hướng dẫn, sửa hết vi phạm, tạo PR | Xem danh sách file trong từng PR (#59–#62 API; #41–#42 UI); `doc/adr/0005,0006,0008`; `doc/quality/README.md`; `doc/deploy/staging.md`; `doc/test-plan.md`; `doc/sdd/`; `doc/srs/` | _Chờ sinh viên rà soát_ | Do từng agent chạy thật: API `./mvnw verify` 524 test (PR #62, trên 4.1.2) và 813 test (PR #61, trước khi tích hợp #62), 0 fail/0 skip; SpotBugs 22→0, CPD 18→0; lõi JaCoCo 84,85%; UI lint sạch, 205 test pass (PR #42) và 381 test pass (PR #41), E2E 9/9, `docker build` + smoke; gitleaks lịch sử sạch (sau `.gitleaksignore` cho 3 dương tính giả); CI thật PR #42 xanh. **Chưa chạy/chưa đo:** Sonar, deploy staging, thời gian commit→image, CI thật của PR #59/#61/#62, E2E trên backend thật | PR #59–#62 (API), #41–#42 (UI) — chưa merge; điền mã commit sau khi merge |
| 17 | 2026-11-02 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Xử lý nợ kỹ thuật TD-06: Loại bỏ hoàn toàn collection `ml_experiments` khỏi `database_import.js` và đồng bộ các tài liệu (CSDL còn 29 collection chính, xác nhận không thực hiện Machine Learning trong phạm vi đồ án) | "ở doc/tech-debt.md còn TD-06 nói về việc khai báo ml_experiments thì hiện tại ML chưa được thực hiện trong phạm vi đồ án nên sẽ không sử dụng collection này sửa các doc có liên quan tới ML và collection này để không làm tới nó" | `doc/tech-debt.md`, `doc/database_import.js`, `README.md`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/PLO_DB_UPDATE.md`, `doc/chot-feature-do-an.md`, `doc/ke-hoach-xay-dung.md`, `doc/sdd/03-erd-collection.md`, `doc/tom-tat-du-an-de-thao-luan.md`, `.claude/rules/02-domain-invariants.md`, `doc/adr/0002-nen-tang-chung-step-00.md`, `doc/plan/README.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `git grep -i "ml_experiments"` kiểm tra toàn bộ repo không còn tham chiếu chưa xử lý; `git grep -i "30 collection"` không còn; xác minh cú pháp JS của `database_import.js` hợp lệ với 29 collection; kiểm tra TD-06 chuyển sang trạng thái "Đã xử lý" | chưa commit |
| 18 | 2026-11-03 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Bổ sung thuộc tính học phần học trước (`previousCourseIds`) vào collection `program_courses`, Document, DTOs, Mapper, Service, Validation, Test suites; bổ sung kiểm tra xung đột giữa tiên quyết và học trước (`PREREQUISITE_AND_PREVIOUS_CONFLICT`) | "ở database các document programcourses đang chỉ có học phần tiên quyết thôi chứ thiếu học phần học trước, thêm thuộc tính đó vô database và các file liên quan"; "có kiểm tra lỗi nếu vừa tiên quyết vừa học trước chưa" | `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/PLO_DB_UPDATE.md`, `doc/plan/F02-ctdt-plo-pi.md`, `doc/plan/F03-hoc-phan-clo.md`, `doc/de-van-dap/f03-hoc-phan-clo.md`, `src/main/java/com/hcmute/lms/lmsapi/document/ProgramCourse.java`, `src/main/java/com/hcmute/lms/lmsapi/dto/ProgramCourseRequest.java`, `src/main/java/com/hcmute/lms/lmsapi/dto/ProgramCourseUpdateRequest.java`, `src/main/java/com/hcmute/lms/lmsapi/dto/ProgramCourseResponse.java`, `src/main/java/com/hcmute/lms/lmsapi/mapper/impl/ProgramCourseMapperImpl.java`, `src/main/java/com/hcmute/lms/lmsapi/service/impl/ProgramCourseServiceImpl.java`, `src/test/java/com/hcmute/lms/lmsapi/service/impl/ProgramCourseServiceImplTest.java`, `src/test/java/com/hcmute/lms/lmsapi/dto/CourseValidationTest.java`, `src/test/java/com/hcmute/lms/lmsapi/controller/CourseIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test "-Dtest=ProgramCourseServiceImplTest,CourseValidationTest"` đạt 17/17 test pass (0 failures, 0 errors); `mvnw spotless:check` đạt BUILD SUCCESS; kiểm tra tính toàn vẹn tham chiếu cấp ứng dụng (chặn self-reference `PREVIOUS_COURSE_SELF_REFERENCE`, chặn non-existent `PREVIOUS_COURSE_NOT_FOUND`, chặn xung đột vừa tiên quyết vừa học trước `PREREQUISITE_AND_PREVIOUS_CONFLICT`, validate ObjectId hex 24 ký tự); đồng bộ schema MongoDB validator trong `database_import.js` | chưa commit |
| 19 | 2026-11-04 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Triển khai trước module Quản lý học kỳ `terms` (F05a / US-18, Issue #28) làm căn cứ xác thực thời gian hiệu lực cho đề cương môn học `syllabi` (F03 / US-10, Issue #21); Hoàn thiện toàn bộ các User Story cốt lõi của F03 gồm chuẩn đầu ra học phần `clos` (US-11, Issue #22) và liên kết `clo_pi_links`, ma trận CLO x PI, thẩm định QA (US-12, Issue #23); Đồng bộ tài liệu vấn đáp F03 và kế hoạch | "ở f03 issues trên git này đang chưa thực hiện xong do chưa thực hiện các bảng liên quan đến clo giờ hãy thực hiện, đồng thời làm trước việc quản lý terms của f05a để code được cho syllabi và đánh dấu git issues của f03 nếu đã thực hiện xong và báo cáo sao để biết được f05a đã thực hiện việc quản lý terms trước. Cái nào chưa xác nhận được thì chưa làm và ghi report ở cuối cái gfi chưa làm và lí do" | `src/main/java/com/hcmute/lms/lmsapi/{document,enums,repository,dto,mapper,mapper/impl,service,service/impl,controller}/**` cho `Term`, `Syllabus`, `Clo`, `CloPiLink`; các bài test `TermServiceImplTest`, `TermValidationTest`, `TermIntegrationTest`, `SyllabusServiceImplTest`, `CloServiceImplTest`, `CloPiLinkServiceImplTest`, `CloValidationTest`, `CloIntegrationTest`; `doc/plan/F03-hoc-phan-clo.md`, `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `doc/de-van-dap/f03-hoc-phan-clo.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test "-Dtest=TermServiceImplTest,TermValidationTest,SyllabusServiceImplTest,CloServiceImplTest,CloPiLinkServiceImplTest,CloValidationTest"` đạt 48/48 test pass (0 failures, 0 errors); kiểm chứng toàn vẹn tham chiếu cấp dịch vụ (chặn duplicate `code`/`version`, chặn `startDate > endDate`, chặn `effectiveToTermId < effectiveFromTermId`, đóng băng sửa CLO khi đề cương `CONFIRMED`, chặn xóa Term có tham chiếu); `mvnw spotless:apply` đạt BUILD SUCCESS | chưa commit |

| 20 | 2026-11-05 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Tiếp nhận 3 tệp minh chứng thực tế ngành Fintech; Ban hành ADR 0010 thay thế hoàn toàn ADR 0009; Tái cấu trúc mô hình phân quyền: Admin độc quyền quản lý Master Catalog `courses`, Trưởng bộ môn (`DEPARTMENT_HEAD`) phân công Giảng viên (`LECTURER`) biên soạn đề cương/CLO (DRAFT) và TBM duyệt CONFIRMED, Trưởng ngành (`PROGRAM_MANAGER`) quản lý CTĐT và liên kết CLO-PI; Triệt tiêu lỗ hổng TD-29; Cập nhật toàn diện các tài liệu thiết kế liên quan | "nếu đề cương là do giảng viên biên soạn và trưởng bộ môn là người duyệt thì sao... sửa lại các doc cho về là admin tạo ra các môn học, bỏ đi quyền đó của program manager, đồng thời admin sẽ gán scope các môn cho trưởng bộ môn và trưởng bộ môn sẽ là người phân công quyền viết đề cương cho giảng viên và trưởng bộ môn duyệt các đề cương đó" | `doc/adr/0010-phan-quyen-de-cuong-theo-bo-mon-va-giang-vien.md`, `doc/adr/0009-phan-quyen-pham-vi-de-cuong-clo.md`, `doc/plan/F03-hoc-phan-clo.md`, `doc/de-van-dap/f03-hoc-phan-clo.md`, `doc/sdd/02-component.md`, `doc/sdd/04-sequence.md`, `doc/srs/README.md`, `doc/tech-debt.md`, `doc/test-plan.md`, `doc/cam-ket-san-pham-metric.md`, `doc/ke-hoach-xay-dung.md`, `doc/rubric-checklist.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | Đối chiếu 3 tệp đề cương/CTĐT thật của Fintech; kiểm tra toàn bộ liên kết và ma trận phân quyền khớp 100% nguyên tắc kiểm định AUN-QA và cấu trúc quản trị đại học; giải quyết triệt để TD-29; kiểm tra `git status` và `git diff` sạch | PR #73 (92c703c) |
| 21 | 2026-11-05 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Triển khai mã nguồn và bộ kiểm thử toàn diện cho ADR 0010 (Quy trình biên soạn & phê duyệt đề cương giữa Bộ môn, Giảng viên, Trưởng ngành và Admin): Admin độc quyền CRUD Master Courses; Phân công môn học cho GV (`POST /api/v1/departments/assign-course`); Tối ưu `canAccessCourse` $O(1)$; Khóa đề cương/CLO khi khác DRAFT (TD-27); Chặn liên kết CLO-PI nếu môn không thuộc CTĐT (TD-28) | "triển khai mã nguồn và bộ test tương ứng lại trên nhánh mới đi" | `AssignCourseRequest.java`, `DepartmentService.java`, `DepartmentServiceImpl.java`, `DepartmentController.java`, `DepartmentIntegrationTest.java`, `ScopeAuthorizationService.java`, `ScopeAuthorizationServiceImpl.java`, `CourseController.java`, `SyllabusController.java`, `CloController.java`, `CloServiceImpl.java`, `CloPiLinkServiceImpl.java`, `CourseScopeAuthorizationTest.java`, `CloServiceImplTest.java`, `CloPiLinkServiceImplTest.java`, `CourseIntegrationTest.java`, `CloIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | Chạy `CourseScopeAuthorizationTest`, `CloServiceImplTest`, `CloPiLinkServiceImplTest`, `DepartmentIntegrationTest`, `CourseIntegrationTest`, `CloIntegrationTest` (52/52 pass); Chạy toàn bộ test suite `./mvnw test` (977/977 pass 100%); Chạy `./mvnw spotless:check` đạt BUILD SUCCESS; Triệt tiêu triệt để TD-27, TD-28, TD-29 | 03f61c2 |

| 22 | 2026-11-05 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Tách biệt trạng thái vòng đời phiên bản CTĐT (`status`) khỏi DTO cập nhật nội dung `ProgramVersionUpdateRequest`; bổ sung endpoint chuẩn RESTful `PUT /api/v1/program-versions/{id}/status` với `ProgramVersionStatusUpdateRequest`; bảo toàn nguyên tắc tách quyền giữa QA thẩm định (`verification.status`) và Trưởng CTĐT quản lý vòng đời; cập nhật và kiểm thử toàn diện | "ở phiên bản chương trình đào tạo, do đang là QA duyệt chương trình đào tạo, để tránh hỏng phân quyền thì ở việc chỉnh sửa phiên bản chương trình đào tạo bỏ status ở dto ProgramVersionUpdateRequest được không có hỏng gì không"; "thực hiện điều đó đi" | `src/main/java/com/hcmute/lms/lmsapi/dto/ProgramVersionStatusUpdateRequest.java` (mới), `ProgramVersionUpdateRequest.java`, `ProgramVersionService.java`, `ProgramVersionServiceImpl.java`, `ProgramVersionController.java`, `ProgramVersionServiceImplTest.java`, `ProgramVersionApiIntegrationTest.java`, `ProgramIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test "-Dtest=ProgramVersionServiceImplTest,ProgramVersionApiIntegrationTest,ProgramIntegrationTest"` (54/54 pass); `mvnw test "-Dtest=ProgramServiceImplTest,ProgramVersionServiceImplTest,PloServiceImplTest,PiServiceImplTest,CoursePiContributionServiceImplTest,ProgramVerificationServiceImplTest,ProgramScopeAuthorizationTest,F02ValidationTest"` (71/71 pass); `mvnw spotless:check` đạt BUILD SUCCESS; xác nhận bảo toàn FSM `DRAFT -> ACTIVE -> ARCHIVED` qua endpoint riêng | 2bf4f7a |
| 23 | 2026-11-06 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Bổ sung endpoint `GET /api/v1/departments/lecturers` và cơ chế lọc/kiểm soát phạm vi Khoa/Ngành (`scope.programIds`) khi Trưởng bộ môn (`DEPARTMENT_HEAD`) tra cứu và phân công Giảng viên biên soạn đề cương (`assign-course`, `unassign-course` theo ADR 0010 - Phương án A); chặn lỗi `422 LECTURER_OUT_OF_DEPARTMENT_SCOPE` nếu cố tình gán giảng viên ngoài phạm vi Khoa/Ngành | "ê nhưng mà nếu mà làm như này thì bộ môn thấy được tất cả giảng viên để phân công đề cương luôn à"; "thực hiện phương án A đi" | `UserRepository.java`, `DepartmentService.java`, `DepartmentServiceImpl.java`, `DepartmentController.java`, `DepartmentIntegrationTest.java`, `doc/adr/0010-phan-quyen-de-cuong-theo-bo-mon-va-giang-vien.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test "-Dtest=DepartmentIntegrationTest"` đạt 8/8 test pass (kiểm chứng TBM thuộc Program 1 chỉ thấy và gán được GV thuộc Program 1, chặn 422 khi gán GV thuộc Program 2, chặn 403 khi truyền courseId ngoài scope); `mvnw spotless:check` đạt BUILD SUCCESS | _Chờ sinh viên điền commit_ |
| 24 | 2026-11-06 | minhat5 (IT) | LMS-API | Claude Opus 5.5 / Gemini 3.8 Flash (Antigravity) | Rà soát toàn diện các mục chưa duyệt/xác nhận; tiếp nhận giải đáp và chốt nội bộ các câu hỏi Q01–Q23 (chốt Q01 áp dụng khóa K23..K27, Q02, Q05, Q06, Q08, Q09, Q10, Q11, Q14, Q16, Q18; làm rõ Q03; xác nhận chưa có công thức Khoa Q04, Q12, Q13, Q19–Q23); ban hành ADR 0011 (PI suy từ CLO, câu hỏi chỉ gán CLO, bỏ DIRECT_FROM_ITEMS) và ADR 0012 (bỏ hoàn toàn quy đổi I/R/M, xóa useIrmAsWeight/irmWeights); đồng bộ schema MongoDB validator, quy tắc miền, kế hoạch xây dựng, plan F04/F06 và ProgramReferenceRepositoryImpl | "quét lại một lần đồ án để xem những gì chưa được duyệt, xác nhanận"; "Q01-Q23 còn câu hỏi nào cần xác nhận..."; "Q01 áp dụng khoá K23 K24 K25 K26 K27"; "commit lên và tạo pr về main có title comment đầy đủ" | `doc/adr/0011-pi-suy-ra-tu-clo.md` (mới), `doc/adr/0012-bo-quy-doi-irm.md` (mới), `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/tom-tat-du-an-de-thao-luan.md`, `doc/chot-feature-do-an.md`, `doc/ke-hoach-xay-dung.md`, `doc/plan/F04-bai-danh-gia.md`, `doc/plan/F06-do-luong.md`, `doc/plan/README.md`, `doc/de-van-dap/f02-ctdt-plo-pi.md`, `.claude/rules/02-domain-invariants.md`, `src/main/java/.../ProgramReferenceRepositoryImpl.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw spotless:check` đạt BUILD SUCCESS; `mvnw test` đạt 981/981 tests pass 100%; kiểm tra schema MongoDB validator cho OUTCOME_MAPPING `{cloId, weight}` và loại bỏ useIrmAsWeight/irmWeights; đối chiếu tính nhất quán 100% giữa ADR 0011/0012 và mã/tài liệu | PR #77 (`987c9d1`) |
| 25 | 2026-11-07 | minhat5 (IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Thu hồi triệt để quyền biên soạn đề cương (`POST /courses/{id}/syllabi`), tạo/sửa/xóa CLO (`/clos/**`) và phê duyệt đề cương (`PUT /syllabi/{id}/status`) của Quản trị viên (`ADMIN`); bảo vệ tính liêm chính học thuật (Academic Integrity): Admin chỉ quản lý danh mục môn học (`courses`), việc viết đề cương thuộc về GV/TBM được phân công môn, việc duyệt đề cương độc quyền thuộc Trưởng bộ môn; cập nhật ADR 0010 và kiểm thử phân quyền tích hợp | "tại sao admin lại có quyền biên soạn đề cương vậy"; "thu hồi đi" | `src/main/java/com/hcmute/lms/lmsapi/controller/SyllabusController.java`, `src/main/java/com/hcmute/lms/lmsapi/controller/CloController.java`, `src/test/java/com/hcmute/lms/lmsapi/controller/CloIntegrationTest.java`, `doc/adr/0010-phan-quyen-de-cuong-theo-bo-mon-va-giang-vien.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw spotless:check` đạt BUILD SUCCESS; `mvnw test` đạt 981/981 tests pass 100% (kiểm chứng ADMIN cố tình POST syllabi hoặc POST/PUT/DELETE CLO bị từ chối 403 Forbidden fail-closed) | `ade4c16` |
| 26 | 2026-11-07 | minhat5 (IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Thu hồi triệt để quyền của ADMIN tại toàn bộ endpoint Bộ môn (`/api/v1/departments/**` gồm tra cứu GV bộ môn và phân công/gỡ môn của GV); loại bỏ bypass `isAdmin` trong `canAssignCourse` và `DepartmentServiceImpl`; loại bỏ hoàn toàn giao diện phân công GV viết đề cương ở trang Admin (cả frontend lẫn backend); cập nhật kiểm thử và ADR 0010 | "nên để lại giao diện phân quyền đề cương cho gianrg viên ở trong trang admin không"; "tôi nghĩ bỏ cả backend lẫn frontend luôn"; "có" | `DepartmentController.java`, `ScopeAuthorizationServiceImpl.java`, `DepartmentServiceImpl.java`, `DepartmentIntegrationTest.java`, `CourseScopeAuthorizationTest.java`, `doc/adr/0010-phan-quyen-de-cuong-theo-bo-mon-va-giang-vien.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test "-Dtest=DepartmentIntegrationTest,CourseScopeAuthorizationTest"` (22/22 pass); `mvnw test` toàn diện đạt 981/981 tests pass 100%; `mvnw spotless:check` đạt BUILD SUCCESS; kiểm chứng ADMIN gọi `/departments/**` bị 403 Forbidden | _Chờ sinh viên điền commit_ |
| 27 | 2026-11-08 | minhat5 (IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Triển khai tính năng nhập danh mục học phần hàng loạt từ tệp CSV (`POST /api/v1/courses/import`, US-09/AC-4); xây dựng parser CSV thuần Java RFC 4180 (`CsvUtils`) không phụ thuộc thư viện bên ngoài, xử lý UTF-8 BOM, dấu nháy kép `""` và dấu phẩy; xử lý nghiệp vụ theo cơ chế Best-effort vừa nạp dòng hợp lệ vừa báo lỗi chi tiết theo dòng; phân quyền bảo vệ độc quyền của ADMIN | "sử dụng phương án A với best effort ở cơ chế nghiệp vụ tại service" | `src/main/java/com/hcmute/lms/lmsapi/util/CsvUtils.java`, `dto/{CourseImportRowError,CourseImportResultResponse}.java`, `service/{CourseService,impl/CourseServiceImpl}.java`, `controller/CourseController.java`, `src/test/java/.../{CsvUtilsTest,CourseServiceImplTest,CourseIntegrationTest}.java`, `doc/plan/F03-hoc-phan-clo.md`, `doc/de-van-dap/f03-hoc-phan-clo.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test "-Dtest=CsvUtilsTest,CourseServiceImplTest,CourseIntegrationTest"` đạt 28/28 tests pass 100%; `mvnw spotless:check` đạt BUILD SUCCESS; kiểm chứng ca âm, ca biên và tích hợp với MongoDB replica set thật; kiểm chứng fail-closed phân quyền chỉ ADMIN được import | `c1c9e35` |
| 27 | 2026-11-08 | TinMH (chờ xác nhận IBS/IT) | LMS-API | Claude Code, claude-sonnet-5-5 | Hoàn tất F05a: lớp học phần (US-19: `/api/v1/sections`, quyền ghi theo `scope.programIds` của PM), sinh viên và ghi danh (US-20: xem danh sách, rút/ghi danh lại, nhập CSV một thao tác thống nhất, sĩ số dẫn xuất, đóng băng khi lớp/học kỳ không OPEN); cập nhật plan F05a §11, test-plan §8.5a, SDD (component + sequence), tech-debt TD-30…TD-33 | "tiến hành làm tiếp f05a cho hoàn tất đi. Tách commit ra và push lên một nhánh khác, khi hoàn thành tạo PR vào main. Trước khi push phải test lại và đảm bảo không phá hỏng CI" | `SectionController`, `SectionService(Impl)`, `SectionMapper(Impl)`, `Section*Request/Response`, `SectionStatus`, `CourseSection`, `EnrollmentController`, `EnrollmentService(Impl)`, `EnrollmentMapper(Impl)`, `Enrollment*`, `Student`, `Enrollment`, `StudentStatus`, `EnrollmentStatus`, `StudentRepository`, `EnrollmentRepository`, `EnrollmentCsvParser`, `ImportValidationException`, `GlobalExceptionHandler`, `ScopeAuthorizationService(Impl)`, các test `Section*`, `Enrollment*`, `ApiTestFixtures`; `doc/plan/F05a-…`, `doc/test-plan.md`, `doc/sdd/02-component.md`, `doc/sdd/04-sequence.md`, `doc/srs/README.md`, `doc/tech-debt.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | Mongo replica set `rs0` dựng từ image `lms-mongo:f05a` (cổng 27018); `./mvnw -B -ntp verify` (Spotless, SpotBugs, CPD, JaCoCo, toàn bộ test): lần 1 phát hiện 6 lỗi SpotBugs (B20), sau khi sửa chạy lại, kết quả ghi ở mô tả PR | _Chờ sinh viên điền commit_ |
| 28 | 2026-11-08 | TinMH (chờ xác nhận IBS/IT) | LMS-API | Claude Code, claude-sonnet-5-5 | Hiện thực F04: bài đánh giá khung và bản lớp (US-15), rubric mức 1-4 (US-16), quy trình duyệt ma trận NEW-01 (gửi duyệt, TBM duyệt/từ chối, khóa `items`, audit `ASSESSMENT_APPROVE/REJECT`, độ phủ theo CLO/Bloom); sửa xử lý WriteConflict MongoDB; cập nhật ADR 0001 (GVHD đã xác nhận Q11), plan F04 §11, test-plan §8.5b, SDD, tech-debt TD-34/35 | "NEW-01: GVHD đã ký xác nhận, tôi đã merge, làm f04 đi" | `Assessment*` (document, enum, DTO, mapper, service, controller), `AssessmentItemValidator`, `AssessmentCoverageCalculator`, `ScopeAuthorizationService(Impl)`, `GlobalExceptionHandler`, test `Assessment*`, `WriteConflictHandlingTest`, `ApiTestFixtures`; `CLAUDE.md`, `.claude/rules/02-domain-invariants.md`, `doc/adr/0001-…`, `doc/plan/F04-…`, `doc/test-plan.md`, `doc/sdd/*`, `doc/tech-debt.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | MongoDB `rs0` (container `lms-mongo-f05a`, cổng 27018); `AssessmentIntegrationTest` 22/22, các unit test F04; `./mvnw -B -ntp verify` ghi ở mô tả PR | _Chờ sinh viên điền commit_ |
| 28 | 2026-11-09 | minhat5 (IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Khởi tạo 2 tệp CSV dữ liệu danh mục học phần chuẩn hóa từ 2 bản mô tả CTĐT CNTT (93 môn) và FINTECH (77 môn) tại `doc/data/` phục vụ kiểm thử tính năng Import Course CSV (US-09/AC-4) và cơ chế Best-effort; bổ sung test case xác thực tệp thực tế trong `CsvUtilsTest` | "tạo cho tôi 2 file để import các course vô hệ thống để test chức năng import này thông qua 2 chương trình đào tạo 3_CNTT_Banmotactdt và file Biểu mẫu 09_CTĐT ngành FINTECH v2..."; "commit lên git và tạo pr về main đi" | `doc/data/courses_cntt.csv`, `doc/data/courses_fintech.csv`, `doc/3_CNTT_Banmotactdt.md`, `src/test/java/com/hcmute/lms/lmsapi/util/CsvUtilsTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw test -Dtest=CsvUtilsTest` đạt 7/7 tests pass 100% (xác thực toàn bộ 94 dòng CNTT và 78 dòng FINTECH khớp regex, không rỗng tên, tín chỉ không âm); `mvnw spotless:check` đạt BUILD SUCCESS | `37bb4c5` |
| 29 | 2026-11-10 | minhat5 (IT) | LMS-API | Gemini 4 Argon (Antigravity) | Soạn và chuẩn hóa tài liệu đặc tả nghiệp vụ & phương pháp tính toán mức độ đạt CLO (`doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md`) độc lập với mã nguồn cũ để trình GVHD xem xét: chốt phương án 1 vai trò quản lý học thuật Import CTĐT & Đề cương sinh PLO/PI/CLO (R1); giảng viên lớp học phần tạo bài kiểm tra + ma trận đề không lưu nội dung câu hỏi và tự khóa ma trận đề; giảng viên nhập trực tiếp điểm từng CLO tại từng câu hỏi (câu có nhiều CLO thì nhập riêng từng CLO, không chia theo trọng số); chỉ đo lường chuẩn đầu ra (không đo kết quả bài kiểm tra), tính CLO trên từng bài kiểm tra và tổng hợp CLO toàn học phần theo tỷ lệ tổng điểm đạt / tổng điểm tối đa của từng CLO (B1) kèm ví dụ tính tay | "Giảng viên hướng dẫn đang kêu đổi qua nghiệp vụ lại như thế này..."; "điểm của CLO của từng câu hỏi là do giảng viên nhập không phải theo trọng số, nếu 1 câu hỏi có nhiều CLO thì từng CLO của câu hỏi đó cũng do giảng viên nhập, ngoài ra hệ thống cũng không đo kết quả bài kiểm tra, chỉ đo lường chuẩn đầu ra mà thôi"; "về 3.1A tôi chọn phương án R1, 4.2 chọn phương án B1 câu hỏi 2 ở 7 giảng viên có thể tự khoá ma trận viết cho tôi một đặc tả không dính đến code cũ để gửi gvhd xem xét" | `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát và gửi GVHD xem xét_ | Kiểm tra toàn bộ phép tính tay ở Mục 5 (CLO1 = 12.5/17.0 = 73.53%, CLO2 = 7.3/11.0 = 66.36%, CLO3 = 1.2/2.0 = 60.00%); rà soát đảm bảo văn bản thuần đặc tả nghiệp vụ và toán học, không chứa tên bảng/biến code cũ hay lịch sử ADR nội bộ. Ghi nhận lỗi quán tính B26. Không sửa mã nguồn Java | chưa commit |
| 30 | 2026-11-13 | minhat5 (IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Tinh gọn hệ thống phân quyền từ 7 vai trò xuống 4 vai trò cốt lõi (`ADMIN`, `PROGRAM_MANAGER`, `LECTURER`, `QA`) theo đặc tả mới (ADR 0014, OBE Schema v0.7); hợp nhất `VIEWER` và `QA_OFFICER` thành `QA` (Cán bộ ĐBCL & Khảo thí, xem báo cáo đo lường, thẩm định CTĐT); loại bỏ `DEPARTMENT_HEAD` (bãi bỏ luồng duyệt ma trận đề); loại bỏ `STUDENT` khỏi enum `Role` (chỉ là thực thể dữ liệu học vụ trong `students`/`enrollments` tính mẫu số $N_{\text{section}}$); cập nhật MongoDB Schema validator, `DemoDataSeeder` (4 demo user), mã nguồn backend Spring Boot, sửa 103 test files (1109/1109 test pass 100%) và cập nhật toàn bộ tài liệu `doc/` | "kiểm tra toàn bộ doc và code backend xem chỗ nào còn chưa đúng với đặc tả mới để còn sửa đổi"; "tôi nghĩ thay tên role VIEWER thành QA để là người xem báo cáo đo lường, tinh gọn triệt để và cập nhật lại toàn bộ doc để đúng với đặc tả mới hiện tại" | `Role.java`, `DemoDataSeeder.java`, `ScopeAuthorizationServiceImpl.java`, `AssessmentController.java`, `CloController.java`, `CloPiLinkController.java`, `DepartmentController.java`, `DepartmentServiceImpl.java`, `PiController.java`, `PloController.java`, `ProgramVersionController.java`, `SyllabusController.java`, `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/adr/0003-xac-thuc-phan-quyen-f01.md`, `doc/adr/0004-qa-xac-nhan-ctdt-plo.md`, `doc/de-van-dap/f05b-nhap-diem.md`, `doc/plan/F04-bai-danh-gia.md`, `doc/sdd/*`, `doc/test-plan.md`, 20+ test files | _Chờ sinh viên rà soát_ | Chạy `mongosh` cập nhật JSON Schema Validator cho 25 collections trên MongoDB `rs0` cổng 27018; `mvnw test` đạt 1109/1109 test pass 100% (0 failures, 0 errors, BUILD SUCCESS trong 6:33 min); xác nhận bảo mật fail-closed và phân quyền 4 vai trò chuẩn hóa | chưa commit |
| 31 | 2026-11-13 | minhat5 (IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Bổ sung API xuất tệp CSV mẫu nhập điểm `GET /api/v1/assessments/{id}/scores/template-csv` và tích hợp cơ chế tự động nhận diện cột điểm từ header tệp mẫu (`autoDetectMapping`) cho F05b | "Bổ sung tính năng còn thiếu của F05b (Phase 3): Xây dựng API xuất tệp CSV mẫu GET /api/v1/assessments/{id}/scores/template-csv và tích hợp cơ chế tự động nhận diện cột điểm từ header tệp mẫu" | `AssessmentScoreTemplate.java`, `Student.java`, `AssessmentService.java`, `AssessmentServiceImpl.java`, `AssessmentController.java`, `ImportBatchServiceImpl.java`, `AssessmentIntegrationTest.java`, `ImportBatchUploadIntegrationTest.java`, `ImportBatchServiceImplTest.java`, `doc/plan/F05b-nhap-diem.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `mvnw spotless:apply` sạch 392 files; chạy 79/79 integration tests phân hệ F05b (`*Import*, *Score*`) pass 100%; kiểm chứng UTF-8 BOM, kiểm tra điều kiện LOCKED/SCORE_ENTERED, trích xuất itemCode/cloCode từ header | `73f1995` |
| 32 | 2026-11-13 | minhat5 (IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Khắc phục 3 lỗi phân tích tĩnh SpotBugs (`URF_UNREAD_FIELD` do trường thừa `adminToken` trong `DepartmentIntegrationTest` và `EI_EXPOSE_REP`/`EI_EXPOSE_REP2` do mutable array `byte[]` trong `AssessmentScoreTemplate`); tuân thủ tuyệt đối quy tắc không dùng `@SuppressWarnings`, dùng defensive copy clone mảng byte | Dán log SpotBugs báo 3 bugs (URF_UNREAD_FIELD, EI_EXPOSE_REP, EI_EXPOSE_REP2) | `AssessmentScoreTemplate.java`, `DepartmentIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `./mvnw test-compile spotbugs:check` đạt BUILD SUCCESS, `BugInstance size is 0`, `Error size is 0`, không có lỗi/cảnh báo; `spotless:check` sạch 392 files | `a6dc7e9` |
| 33 | 2026-11-13 | minhat5 (IT) | LMS-API | Gemini 3.8 Flash (Antigravity) | Khắc phục 2 lỗi trùng lặp mã nguồn của PMD CPD (`maven-pmd-plugin:cpd-check`): trích xuất hàm dùng chung `resolveCloCodeMap` vào `AssessmentItemValidator` cho `AssessmentServiceImpl` và `ImportBatchServiceImpl`; trích xuất helper `expectReadAndWriteForbidden` trong `ScopeAuthorizationMatrixIntegrationTest` | "tìm ra lỗi tận gốc chứng minh được do đó mới lỗi mới được sửa code"; "sửa đi" | `AssessmentItemValidator.java`, `AssessmentServiceImpl.java`, `ImportBatchServiceImpl.java`, `ImportBatchServiceImplTest.java`, `ScopeAuthorizationMatrixIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `./mvnw pmd:cpd-check` đạt BUILD SUCCESS (0 duplication); `./mvnw test-compile spotbugs:check` đạt 0 bug; 51/51 tests tích hợp/đơn vị liên quan pass 100% | _Chờ sinh viên điền commit_ |
| 34 | 2026-11-15 | TinMH (IT) | LMS-API | Antigravity (Gemini + Teamwork Multi-Agent) | Thiết kế và hiện thực tính năng Báo cáo phân tích đa chiều 5 chiều & Xuất CSV ma trận cho F07 (`GET /api/v1/reports/analytics` và `GET /api/v1/reports/analytics/export`, US-36/US-35): 5 chiều (`TIME_TERM`, `COURSE_SECTIONS`, `COHORT`, `ASSESSMENT_COMPONENT`, `CURRICULUM_CLASSIFICATION` gồm `PLO_CATEGORY`/`COURSE_TYPE`/`BLOOM_LEVEL`), tổng hợp chỉ đọc từ lượt chạy `SUCCESS` mà không đổi schema 25 collections MongoDB v0.7, bất biến 10 trường `MatrixMetricCell` xử lý mẫu số 0 trả `null`, phân quyền fail-closed 4 vai trò, chống CSV Formula Injection (CWE-1236), khắc phục 5 lỗi SpotBugs + 7 trùng lặp PMD CPD (B29), cập nhật tài liệu F07/SDD/vấn đáp | "Làm thêm chức năng report nhiều chiều được không?"; "/teamwork tôi muốn làm theo 5 chiều như bạn đề xuất, almf đi"; "coomit tao PR di" | `AnalyticsController.java`, `AnalyticsService.java`, `AnalyticsServiceImpl.java`, `MatrixCsvExporter.java`, `dto/analytics/{AnalyticsMatrixResponse,AnalyticsQueryRequest,MatrixHeader,MatrixMetricCell}.java`, `enums/{AnalyticsDimension,CurriculumClassificationType}.java`, `AnalyticsServiceImplTest.java`, `AnalyticsControllerIntegrationTest.java`, `doc/plan/F07-bao-cao-truy-vet.md`, `doc/sdd/02-component.md`, `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `./mvnw -B -ntp test-compile spotbugs:check pmd:cpd-check spotless:check` đạt BUILD SUCCESS (0 SpotBugs, 0 CPD duplications, 421 files Spotless clean); 74/74 unit + integration tests (`AnalyticsServiceImplTest` 31/31, `AnalyticsControllerIntegrationTest` 18/18, `ScopeAuthorizationServiceImplTest` 25/25) pass 100%; JaCoCo line coverage đạt 100% (`AnalyticsController`), 96.9% (`MatrixCsvExporter`), 88.3% (`AnalyticsServiceImpl`) | PR #91 (`e733fff`, `598de96`) |
| 35 | 2026-11-15 | TinMH (IT) | LMS-API | Antigravity (Gemini + Teamwork Multi-Agent) | Mở rộng báo cáo phân tích đa chiều F07 từ 5 lên 7 chiều bằng việc bổ sung `COURSE_LECTURER` (đánh giá hiệu quả giảng dạy môn học theo giảng viên) và `STUDENT` (kết quả chuẩn đầu ra chi tiết theo từng sinh viên), kèm phân quyền fail-closed (LECTURER chỉ đọc lớp mình phụ trách) và xuất CSV; đồng thời khắc phục triệt để lỗi CI trên PR #91 do test fixture thiếu các trường bắt buộc của `$jsonSchema` validator v0.7 (B30); cập nhật tài liệu F07/SDD/vấn đáp | "/teamwork chưa có cái theo một course của 1 giảng viên thì report sao, 1 sinh viên report sao thì mới nhận xét đc giảng viên dạy có ổn hay không. Thêm cho tôi 2 chiều này. CI của PR cũng đang còn đỏ, fix luôn đi"; "ok"; "push lên PR đi" | `AnalyticsDimension.java`, `AnalyticsQueryRequest.java`, `EnrollmentRepository.java`, `AnalyticsServiceImpl.java`, `AnalyticsServiceImplTest.java`, `AnalyticsControllerIntegrationTest.java`, `doc/plan/F07-bao-cao-truy-vet.md`, `doc/sdd/02-component.md`, `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | Spotless, SpotBugs (0 bugs), PMD CPD (0 duplications) PASS; `AnalyticsServiceImplTest` 39/39 PASS; `AnalyticsControllerIntegrationTest` 22/22 PASS trên MongoDB có bật `$jsonSchema` validator v0.7; JaCoCo line coverage đạt 100% (`AnalyticsController`), 98.46% (`MatrixCsvExporter`), 87.44% (`AnalyticsServiceImpl`) | PR #91 |
| 36 | 2026-12-01 | minhat5 (IT) | LMS-API | Antigravity (Gemini 4 Neon) | Thay thế chức năng thêm tay chương đề cương (`POST /api/v1/syllabi/{syllabusId}/chapters`) thành chức năng import chương từ tệp CSV và Excel `.xlsx` (`GET /import-template`, `POST /import` theo ADR 0015), kèm upsert theo mã chương, kiểm tra toàn bộ tệp (all-or-nothing), phân quyền ADMIN/PROGRAM_MANAGER theo phạm vi khoa, unit test và integration test | "sửa lại chức năng thêm chương thành import chương từ csv với excel" | `SyllabusChapterImportResponse.java`, `SyllabusChapterService.java`, `SyllabusChapterServiceImpl.java`, `SyllabusChapterController.java`, `SyllabusChapterServiceImplTest.java`, `SyllabusChapterImportIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `SyllabusChapterServiceImplTest` 17/17 pass; `SyllabusChapterImportIntegrationTest` 4/4 pass; `./mvnw -B -ntp verify` pass toàn bộ (970/970 tests, 0 failures, 0 errors, JaCoCo coverage đạt ngưỡng, Spotless sạch 487 files, SpotBugs 0 bugs, PMD CPD 0 duplications) | `2f14794` (nhánh `feat/chapter-import-and-remove-order-fields`) |
| 37 | 2026-12-01 | minhat5 (IT) | LMS-API | Antigravity (Gemini 4 Neon) | Loại bỏ toàn bộ 4 trường thứ tự hiển thị (`plos.displayOrder`, `pis.displayOrder`, `syllabus_chapters.orderIndex`, `assessments.items[].orderIndex`) khỏi MongoDB schema/validators (`database_import.js` và `lms-mongo`), entity, DTO, mapper, repository (`OrderByCodeAsc`), service, `DemoDataSeeder`, test, `doc/data/program_version_fintech.{csv,xlsx}` và tài liệu CSDL/SDD | "bỏ hết tất cả các trường thứ tự đấy đi" | `doc/database_import.js`, `doc/{GiaiThich_CoSoDuLieu.md,sdd/03-erd-collection.md,demo-data.md}`, `doc/data/program_version_fintech.{csv,xlsx}`, `document/{Plo,Pi,SyllabusChapter,AssessmentItem}.java`, `dto/{PloRequest,PloResponse,PiRequest,PiResponse,SyllabusChapterRequest,SyllabusChapterResponse,AssessmentItemDto}.java`, `mapper/impl/{Plo,Pi,Assessment}MapperImpl.java`, `repository/{Plo,Pi,SyllabusChapter}Repository.java`, `config/DemoDataSeeder.java`, `service/impl/{Plo,Pi,ProgramImport,Report,Analytics,Calculation,CloPiLink,SyllabusImport,AssessmentImport,SyllabusChapter}ServiceImpl.java`, `AssessmentChapterCoverageEvaluator.java`, 16 test files, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `git grep` 0 tham chiếu `displayOrder`/`orderIndex` trong `src/`; cập nhật validator `lms-mongo` thành công; `XlsxCsvConverterTest` 16/16 pass; `./mvnw -B -ntp verify` pass toàn bộ (970/970 tests, 0 failures, 0 errors, JaCoCo coverage đạt ngưỡng, Spotless sạch 487 files, SpotBugs 0 bugs, PMD CPD 0 duplications) | `2f14794` (nhánh `feat/chapter-import-and-remove-order-fields`) |
| 38 | 2026-12-01 | minhat5 (IT) | LMS-API | Antigravity (Gemini 4 Neon) | Gỡ bỏ 2 chức năng sửa (`PUT`) và xóa (`DELETE`) chương đề cương (`SyllabusChapterController`, `SyllabusChapterService`, `SyllabusChapterServiceImpl`), xóa DTO `SyllabusChapterRequest` và các truy vấn/dependency không còn dùng (`existsBySyllabusIdAndCode` ở `SyllabusChapterRepository`, `existsByChapterIdsContaining` ở `AssessmentRepository`), cập nhật unit test và integration test; giữ nguyên xem danh sách, tải mẫu và import CSV/XLSX upsert chương | "bỏ 2 chức năng đó luôn" | `SyllabusChapterController.java`, `SyllabusChapterService.java`, `SyllabusChapterServiceImpl.java`, `SyllabusChapterRepository.java`, `AssessmentRepository.java`, xóa `SyllabusChapterRequest.java`, `SyllabusChapterServiceImplTest.java`, `SyllabusChapterImportIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `git grep` 0 tham chiếu tới `SyllabusChapterRequest`, `updateChapter`, `deleteChapter`, `existsByChapterIdsContaining` trong `src/`; `./mvnw.cmd -B -ntp verify` đạt `BUILD SUCCESS` (967/967 tests pass, `SyllabusChapterServiceImplTest` 14/14, `SyllabusChapterImportIntegrationTest` 4/4, JaCoCo đạt ngưỡng, Spotless sạch 486 files, SpotBugs 0 bugs, PMD CPD 0 duplications) | `6e7ef3b` (nhánh `refactor/remove-chapter-update-delete`) |
| 39 | 2026-12-07 | minhat5 (IT) | LMS-API | Antigravity (Gemini 4 Neon) | Merge `origin/main` (gồm PR #109 RBAC 4 vai trò ADR 0017 và PR #110) vào nhánh `refactor/remove-chapter-update-delete`; giải quyết conflict tại `SyllabusChapterController.java` giữ nguyên `@PreAuthorize("@scopeAuthorizationService.canEditSyllabus(authentication.principal, #syllabusId)")` cho `/import-template` và `/import` và tiếp tục gỡ bỏ `PUT`/`DELETE`; cập nhật `SyllabusChapterImportIntegrationTest.java` kiểm chứng đầy đủ phân quyền 4 vai trò (`ADMIN`, `DEAN`/`VICE_DEAN` trong/ngoài/thiếu khoa, `LECTURER` được/không được phân công soạn đề cương) | "thực hiện đi nhưng phải đảm bảo đúng với phân quyền mới và role mới" | `SyllabusChapterController.java`, `SyllabusChapterImportIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `.\mvnw.cmd -B -ntp test "-Dtest=SyllabusChapterServiceImplTest,SyllabusChapterImportIntegrationTest"` đạt 18/18 pass (`SyllabusChapterImportIntegrationTest` 4/4, `SyllabusChapterServiceImplTest` 14/14); `.\mvnw.cmd -B -ntp verify` đạt `BUILD SUCCESS` (990/990 tests pass, 0 failures, 0 errors, 0 skipped, JaCoCo đạt ngưỡng 113 classes, Spotless sạch 510 files, SpotBugs 0 bugs, PMD CPD 0 duplications) | _Chờ sinh viên commit_ (đang merge trên `refactor/remove-chapter-update-delete`) |
| 40 | 2026-12-10 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | OpenCode (Muse Spark) | Giảm ghép dữ liệu ở UI bằng 3 thay đổi additive phía backend: (#8) `GET /api/v1/sections/enrollments?sectionIds=&status=` batch đã khử trùng theo studentId, fail-closed 403 nếu một lớp ngoài phạm vi READ; (#2) enrich `cloCode` vào `AssessmentCloWeightDto`/`OutcomeMappingDto`/`coverageSummary.byClo` (trước đây null) + `sectionCloWeightTotals` trong `/coverage` do backend cộng toàn lớp; (#1) `GET /api/v1/syllabi/{id}/detail?programVersionIds=` gom syllabus+clos+chapters+khối theo từng PV (PI có `ploCode`, link có `piCode`). Không sửa UI; endpoint cũ giữ nguyên | "thực hiện đi" (sau phiên phân tích 10 màn hình ghép dữ liệu) | `controller/{Enrollment,Syllabus}Controller.java`, `service/{Enrollment,Assessment,Syllabus}Service.java` + impl tương ứng, `dto/{StudentEnrollmentBriefResponse,SectionCloWeightTotalResponse,SyllabusDetailResponse}.java` (mới), `dto/{PiResponse,AssessmentCloWeightDto,OutcomeMappingDto,CoverageResponse}.java`, `mapper/impl/AssessmentMapperImpl.java`, `repository/{Enrollment,Pi,Plo}Repository.java`, test `EnrollmentServiceImplTest`, `AssessmentCloEnrichmentTest` (mới), `SyllabusDetailEnrichmentTest` (mới), `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `.\mvnw.cmd test -Dtest=EnrollmentServiceImplTest,AssessmentCloEnrichmentTest,SyllabusDetailEnrichmentTest,SyllabusServiceImplTest,AssessmentImportServiceImplTest`: Tests run 39, Failures 0, Errors 0; `.\mvnw.cmd clean test-compile spotless:check spotbugs:check pmd:cpd-check`: BUILD SUCCESS. Lỗi AI đã tự phát hiện và sửa trong phiên: cộng trùng trọng số bài hiện tại do kiểm tra nhầm key (B31), trùng lặp CPD 26 dòng + encoding PowerShell làm hỏng tiếng Việt trong test (B32, đã khôi phục). **Chưa kiểm chứng:** integration test thật với Mongo (cần replica set), UI chưa dùng endpoint mới | `813d71f` (xem mục 41) |
| 41 | 2026-12-10 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | OpenCode (Muse Spark) | Tiếp tục các mục còn lại theo phân tích gộp dữ liệu: (#4) `GET /api/v1/sections/{id}/assessments-workspace` gom section+assessments+templates+chapters+clos+course, templates chỉ nạp khi có READ đề cương (thiếu thì rỗng, không chặn workspace); (#7) `GET /api/v1/calculation-runs/dashboard-summary` đếm lớp trong phạm vi + totalRuns/successful/failed/running + latest SUCCESS + aggregates theo 4 level, tái dùng đúng scope của getCalculationRuns/getAggregateResults; (#5) `AssessmentScorePageResponse` thêm sectionCode + itemColumns vào trang điểm (phân trang theo sinh viên giữ nguyên); (#9) `termStatus` trong SectionResponse + `uploadedByName`/`confirmedByName` enrich trong ImportBatchResponse. Thay đổi `PageResponse` sang `@SuperBuilder` để class con kế thừa builder (additive, không đổi JSON). Không sửa UI | "thực hiện tiếp cho các mục mới" | `controller/{Section,Calculation,Assessment}Controller.java`, `service/{Section,Calculation,Assessment}Service.java` + impl (`SectionServiceImpl`, `CalculationQueryHelper/ServiceImpl`, `AssessmentScoreQueryHelper`, `ImportBatchServiceImpl`), `dto/{SectionAssessmentsWorkspaceResponse,DashboardSummaryResponse,AssessmentScorePageResponse}.java` (mới), `dto/{SectionResponse,ImportBatchResponse,PageResponse}.java`, `mapper/impl/SectionMapperImpl.java`, `repository/CalculationRunRepository.java`, test `SectionServiceImplTest`, `DashboardSummaryTest` (mới), `AssessmentScorePageEnrichmentTest` (mới), `ImportBatchServiceImplTest` | _Chờ sinh viên rà soát_ | `.\mvnw.cmd test` 9 suite liên quan: Tests run 72, Failures 0, Errors 0; `.\mvnw.cmd clean test-compile spotless:check spotbugs:check pmd:cpd-check`: BUILD SUCCESS (đã refactor trùng CPD 18 dòng giữa getCalculationRuns và dashboard thành helper `FacultyScopeIds`). Lỗi AI tự phát hiện trong phiên: `@Builder` ở class con không kế thừa được trường của cha khi cha cũng `@Builder` (compile error, sửa bằng `@SuperBuilder` cả hai). **Chưa kiểm chứng:** integration/MockMvc với Mongo thật, UI chưa nối endpoint mới | `813d71f` đã push lên `feat/backfill-chapter-ids-and-uncovered-chapters`; PR về `main` **chưa tạo** vì `gh` chưa đăng nhập host (`gh auth status` báo not logged in) — sinh viên chạy `gh auth login` rồi tạo PR từ link compare trên GitHub |
| 42 | 2026-12-11 | minhat5 (chờ xác nhận IBS/IT) | LMS-API | OpenCode (Muse Spark) | Mở rộng DemoDataSeeder thành thế giới demo đo lường được: khoa/học kỳ/2 đề cương/5+3 CLO/6 chương/mỗi học phần, 4 giảng viên + 5 lớp (48/57/34/41/39 SV ghi danh, 30–60/lớp), 22 bài kiểm tra đủ 6 loại (QUIZ/PRACTICAL/MIDTERM/FINAL/PROJECT/OTHER) theo từng giảng viên với chương + ma trận câu–CLO + cloWeights riêng từng lớp (tổng khóa mỗi CLO = 1.0), 3.735 điểm phân tán xác định có cả điểm 0 (vắng); sinh viên tên thật tiếng Việt + MSSV HCMUTE 2411xxxx, cohort K24, bỏ nhãn "[DỮ LIỆU THỬ NGHIỆM]" khỏi tên/mã hiển thị của bài kiểm tra/lớp/sinh viên/học phần (chỉ giữ trong note thẩm định nội bộ); PI2.1 weight=1.0 để engine Cấp 4 chạy được; lưu hàng loạt (saveAll) thay từng bản ghi. Cùng phiên: dọn sạch dữ liệu demo/test cũ trong MongoDB (4 CTĐT ITEST*, 620 SV dạng SV-, 58 bài BZ có nhãn, 28 user itest — kèm 1 assessment mồ côi), nạp lại validator `database_import.js` (container đã quay về bản bắt `displayOrder`), chạy lại app profile `demo` (key mặc định `demo`, cổng 8091 rồi tắt; cổng 8090 đang chạy bản IntelliJ của sinh viên nên không đụng) seed 4.254 bản ghi mới; sửa lỗi `lecturerIds` rỗng của lớp 05 (spec dùng user gốc `demo.lecturer` nhưng map giảng viên chỉ có a–d) cả trong code lẫn DB hiện tại | "sửa lại dữ liệu các bài kiểm tra trong từng lớp cho nó đa dạng... mỗi bài sẽ có chiếm clo khác nhau theo các lớp khác nhau, bổ sung thêm dữ liệu sinh viên để cho trong lớp ghi danh sẽ có được khoảng 30-60 sinh viên và gán điểm cho sinh viên cũng khác nhau"; "sửa lại cho sinh viên có tên đàng hoàng và mã số sinh viên theo dạng cấu hình của hcmute, đồng thời bỏ hết các chữ dữ liệu thử nghiệm ở các bài kiểm tra cũng như tên mã luôn"; "vẫn chưa seed lại dữ liệu sinh viên với bài kiểm tra à sao vẫn còn các dữ liệu có nhãn dữ liệu thử nghiệm với sinh viên vẫn không có tên giống thật, mssv giống mẫu của hcm-ute và khoá" | `config/DemoDataSeeder.java`, `config/DemoDataSeederTest.java`, `doc/demo-data.md` | _Chờ sinh viên rà soát_ | `./mvnw -Dtest=DemoDataSeederTest test` = 11/11 pass gồm kiểm 5 lớp 30–60 SV, 6 loại bài, tổng cloWeights khóa = 1.0 từng CLO, MSSV 8 số + tên thật không nhãn, engine 4 cấp; mongosh kiểm chứng DB sau seed: 228 SV `2411xxxx`/K24 tên thật không nhãn, 0 bài BZ có nhãn, 5 lớp 48/57/34/41/39 kèm GV có tên, 22 bài/3.735 điểm demo, CTĐT FINTECH + 189 lớp thật + điểm thật còn nguyên. **Chưa làm:** `mvn verify` toàn bộ (chỉ chạy test seeder + compile) | chưa commit |
| 43 | 2026-12-11 | minhat5 (IT) | LMS-API | OpenCode (Muse Spark) | SUA SAI PHAM VI o phien 42: hoan DemoDataSeeder ve ban goc (bo phan tu tao khoa/CTDT/lop demo), xoa sach du lieu DEMO con sot trong MongoDB (CTDT DEMO-CTDT-THU-NGHIEM + hoc phan DEMO-HP-THU-NGHIEM cua seeder goc lan chay lai), va viet tool rieng ExistingSectionFiller chi thao tac tren 181 lop FINTECH hien co (khong tao khoa/CTDT/lop moi): xoa 252 ghi danh mo coi, bo sung ghi danh de moi lop dat 30-60 SV (dich xoay vong 35-55, dung lai 213 SV 2411xxxx da co), sua 1 bai DRAFT trong + them 24 bai theo dung CLO/chuong that cua syllabus tung lop (tong cloWeights khoa = 1.0/CLO), gan them 215.648 diem cho cac cap chua co | nguoi dung phan bien: da goi dua bai vao cac lop hien co sao tu tao khoa/CTDT/lop de seed vo hong het du lieu; chon pham vi: toan bo 181 lop FINTECH + tao them SV mau 2411xxxx/K24; sau do chon: giu nguyen 213 SV da tao, dung ho vao cac lop do, sua bai hien co cho phu hop va gan them diem cho sinh vien moi | config/ExistingSectionFiller.java (moi), config/DemoDataSeeder.java (hoan nguyen), MongoDB learning_outcomes (177 lop FINTECH da co bai giu nguyen; chi them ghi danh/bai/diem bo sung), logsAI/ai-usage-log.md | _Cho sinh vien ra soat_ | mongosh xac minh sau khi chay: DEMO- = 0 o moi collection, 181/181 lop FINTECH dat 30-60 SV (enrolledCount khop), 0 ghi danh mo coi, tong cloWeights khoa dung 1.0 o ca 181 lop, 729 bai SECTION (QUIZ 181/PRACTICAL 93/MIDTERM 181/FINAL 181/PROJECT 90/OTHER 3), 254.220 diem tong (250.473 trong lop that), CTDT chi con FINTECH, 14 khoa nguyen. Test DemoDataSeeder* (ban goc) 10/10 pass. LOI AI o phien 42: hieu sai yeu cau dua bai vao lop hien co thanh tu tao the gioi demo moi + tu y don du lieu cu khi chua xac nhan pham vi xoa (da nhan phien va sua o phien nay theo dung pham vi nguoi dung chot) | chua commit |
| 44 | 2026-12-11 | minhat5 (IT) | LMS-API | OpenCode (Muse Spark) | Tang cau hoi + lam lech trong so CLO trong ExistingSectionFiller (chi tren lop FINTECH hien co, khong tao khoa/CTDT/lop moi): muc tieu cau theo loai QUIZ 12/PRACTICAL 10/MIDTERM 10/FINAL 14/PROJECT 8/OTHER 6; trong so bai moi lech theo 2-3 CLO trong tam xoay vong theo ma lop+loai bai roi chuan hoa ve phan con thieu; lam day + can lech cac bai KT* da sinh truoc do (chi dich trong so giua cac bai KT* cung lop, giu nguyen tong khoa tung CLO, khong dung bai goc QZ1/GK/CK da dung); hieu chinh lam tron 17 cap CLO thieu 0.03-0.04 ve dung 1.0; xoa phan DemoDataSeeder goc sinh lai khi khoi dong cung profile demo | yeu cau tang: cac cau hoi dang it qua cung nhu ti le cac clo trong bai dang chia deu nhau qua, chia cho no da dang hon va bo sung nhieu cau hoi hon nhung van phai dam bao tong ti le 1 clo trong tat ca cac bai la 100% | config/ExistingSectionFiller.java, MongoDB learning_outcomes (685 bai SECTION trong lop that + diem cho cau moi), logsAI/ai-usage-log.md | _Cho sinh vien ra soat_ | mongosh sau chay: tong cau/bai tang (QUIZ 181 bai/1243 cau, FINAL 181/1234, MIDTERM 181/1038, PRACTICAL 93/426, PROJECT 90/396, OTHER 3/20; tong mappings 5829), tong trong so khoa dung 1.0 o ca 181 lop (0 cap sai), 181/181 lop dat 30-60 SV, DEMO- = 0, CTDT chi con FINTECH; mau APCM220307_01: KT* tu 2-4 cau len 6/10/10/12/14, trong so giua cac bai lech manh (0.32/0.19/0.13/0.26/0.06). Test DemoDataSeeder* 10/10 pass (BUILD SUCCESS khi tat jacoco do file target bi tien trinh song song xoa). Dang ky: trong tung bai KT* cac CLO van bang nhau vi trong so duoc chuan hoa ve phan con thieu; do lech nam o giua cac bai (dung ban chat moi bai chiem CLO khac nhau) | chua commit |
| 45 | 2026-12-14 | minhat5 (IT) | LMS-API | Antigravity (Gemini 4 Neon) | Khảo sát toàn bộ 13 endpoint import và dữ liệu MongoDB thực tế (`learning_outcomes`); xây dựng script Python `data/import-test/generate_import_test_data.py` và sinh 130 tệp kiểm thử CSV/XLSX (gồm file mirror toàn bộ 14 khoa, 20 user, 238 sinh viên hiện có; phiên bản mới `FINTECH 2025.v1` K25 + 79 học phần CTĐT + đề cương `2025-v1` + liên kết CLO-PI biến tấu thực tế từ DB; lớp học phần 45–55 SV cho cả đề cương `2024-v1` cũ và `2025-v1` mới; 3 bài kiểm tra `QZ1`/`GK1`/`CK1` tổng `cloWeight=1.0`; file điểm khớp từng lớp và file `OVERWRITE` cho lớp thật `AIFI331110_01`, kèm bộ ca lỗi/biên cho tất cả luồng) và tài liệu hướng dẫn `data/import-test/README.md` | Chuẩn bị bộ dữ liệu kiểm thử toàn diện cho mọi chức năng import (cả file hợp lệ, mirror dữ liệu hiện có, biến tấu CTĐT/đề cương mới, lớp cũ/mới 40–60 SV, bài kiểm tra, điểm và ca lỗi) | `data/import-test/generate_import_test_data.py`, `data/import-test/README.md`, 130 tệp CSV/XLSX trong `data/import-test/00..12_*`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | Chạy `python data/import-test/generate_import_test_data.py`: sinh đủ 130 tệp và `ALL VERIFICATION CHECKS PASSED` (14 khoa, 20 user, 238 SV mirror; tổng `piWeight` mỗi PLO = 1.0; 100% CLO có chương; tổng `cloWeight` mỗi CLO = 1.0; sĩ số 45–55 SV/lớp khớp 1-1 với `MaSV` trong các tệp điểm và điểm trong `[0, maxScore]`; không sửa mã Java, không ghi vào MongoDB) | chưa commit |
| 46 | 2026-12-14 | minhat5 (IT) | LMS-API | Antigravity (Gemini 4 Neon) | Đồng bộ validator MongoDB từ `doc/database_import.js` lên container `lms-mongo`; cập nhật quy tắc khóa trạng thái: (1) `ScoreModificationGuard` + `ImportBatchServiceImpl` cho phép nhập/sửa điểm ngay cả khi Đề cương hoặc Phiên bản CTĐT đang `ARCHIVED` (chỉ chặn khi lớp `LOCKED`, học kỳ không `OPEN` hoặc bài đánh giá chưa khóa ma trận); (2) `CloPiLinkServiceImpl` + `CloPiLinkRepository` chỉ cho phép import liên kết CLO–PI lần đầu khi chưa có liên kết nào cho `(syllabusId, programVersionId)`, khóa import đè, thêm tay (`createLink`) và xóa (`deleteLink`) khi đề cương `CONFIRMED`/`ARCHIVED` hoặc phiên bản `ACTIVE`/`ARCHIVED`; (3) `PloServiceImpl` và `PiServiceImpl` khóa thêm/sửa/xóa tay PLO và PI khi phiên bản ở trạng thái `ACTIVE` hoặc `ARCHIVED` | Đồng bộ schema MongoDB, khóa CLO-PI link và PLO/PI khi CONFIRMED/ACTIVE, vẫn cho nhập/sửa điểm khi ARCHIVED | `ScoreModificationGuard.java`, `ImportBatchServiceImpl.java`, `CloPiLinkRepository.java`, `CloPiLinkServiceImpl.java`, `PloServiceImpl.java`, `PiServiceImpl.java`, `PloServiceImplTest.java`, `PiServiceImplTest.java`, `CloPiLinkServiceImplTest.java`, `ImportBatchServiceImplTest.java`, `ImportBatchOverwriteIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `.\mvnw.cmd -B -ntp test "-Dtest=PloServiceImplTest,PiServiceImplTest,CloPiLinkServiceImplTest,ImportBatchServiceImplTest,ImportBatchOverwriteIntegrationTest,ProgramAndSyllabusImportIntegrationTest,ProgramIntegrationTest"` đạt 37/37 pass (0 failures, 0 errors); chạy `spotless:check`, `spotbugs:check`, `pmd:cpd-check` | chưa commit |
| 47 | 2026-12-14 | minhat5 (IT) | LMS-API | Antigravity (Gemini 4 Neon) | Mở rộng quyền cập nhật trạng thái lớp học phần (`PUT /api/v1/sections/{id}/status`) cho Giảng viên phụ trách lớp (`canAccessSection(..., WRITE)`), cho phép chuyển `OPEN` ↔ `CLOSED` → `LOCKED` nhưng chặn Giảng viên mở lại lớp đã `LOCKED` (`403 AccessDeniedException`, chỉ `ADMIN`/`DEAN`/`VICE_DEAN` trong phạm vi mới được mở lại kèm lý do); cập nhật `SectionServiceImplTest` và `SectionIntegrationTest` | Cho giảng viên quyền sửa trạng thái lớp học phần nhưng khóa điểm (`LOCKED`) rồi thì không được mở lại | `SectionController.java`, `SectionService.java`, `SectionServiceImpl.java`, `SectionServiceImplTest.java`, `SectionIntegrationTest.java`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `.\mvnw.cmd -B -ntp clean test "-Dtest=SectionServiceImplTest,SectionIntegrationTest"` đạt 40/40 pass (`SectionIntegrationTest` 21/21, `SectionServiceImplTest` 19/19, 0 failures, 0 errors); `spotless:check` và `pmd:cpd-check` | chưa commit |
| 48 | 2026-12-14 | minhat5 (IT) | LMS-API | Antigravity (Gemini 4 Neon) | Tái thiết kế chức năng import bài đánh giá (`AssessmentController`, `AssessmentImportService`, `AssessmentImportServiceImpl`): loại bỏ hoàn toàn cột `chapterCodes` trong file import (chỉ nhận `chapterIds` từ metadata/tham số ngoài); tách `cloWeight` sang sheet riêng `CloWeights` (`cloCode,cloWeight`) trong `.xlsx` 2 sheet (`Items` + `CloWeights`) hoặc tham số `cloWeightsFile` cho chế độ CSV; cập nhật endpoint tải mẫu `GET /api/v1/syllabi/{syllabusId}/assessments/import-template` nhận `chapterIds` và `part` để điền sẵn đúng các CLO thuộc các chương đã chọn vào sheet `CloWeights` (nếu không chọn chương thì lấy toàn bộ CLO của đề cương); cập nhật `AssessmentImportServiceImplTest` và `data/import-test/generate_import_test_data.py` | Bỏ chapterCodes khỏi file import bài kiểm tra, tách cloWeight sang sheet CloWeights riêng và điền sẵn CLO thuộc các chương đã chọn khi tải mẫu | `AssessmentController.java`, `AssessmentImportService.java`, `AssessmentImportServiceImpl.java`, `AssessmentImportServiceImplTest.java`, `data/import-test/generate_import_test_data.py`, `logsAI/ai-usage-log.md` | _Chờ sinh viên rà soát_ | `.\mvnw.cmd -B -ntp test "-Dtest=AssessmentImportServiceImplTest,AssessmentIntegrationTest"` đạt 23/23 pass (`AssessmentIntegrationTest` 18/18, `AssessmentImportServiceImplTest` 5/5, 0 failures, 0 errors); `spotless:check` và `pmd:cpd-check` | chưa commit |

## B. Lỗi / ảo giác của AI đã phát hiện (mục tiêu ≥ 5, kèm phân tích nguyên nhân)

| # | Ngày | Mô tả lỗi | Phát hiện bằng cách nào | Nguyên nhân | Commit sửa |
|---|---|---|---|---|---|
| B1 | 2026-10-20 | Suýt viết `spring.data.mongodb.uri` vào file cấu hình mẫu | Chạy thực nghiệm: chỉ `spring.mongodb.uri` có tác dụng ở Spring Boot 4 (host vẫn là localhost nếu dùng key cũ) | API đổi giữa Spring Boot 3 và 4; AI dựa vào trí nhớ thay vì tài liệu/thử nghiệm | PR #1 (sinh viên điền mã) |
| B2 | 2026-10-23 | `rs.initiate` trong entrypoint lỗi khi chạy từ PowerShell; `docker stop` thoát mã 143 thay vì 0 | Chạy thật container: PowerShell làm mất dấu nháy kép trong `--eval`; `trap` không kết thúc đúng | Không tính quy tắc quote của PowerShell; xử lý tín hiệu chưa đúng. Đã chuyển lệnh qua stdin và sửa `trap` | `cbf22ac` |
| B3 | 2026-10-27 | Ghi công thức CLO/PI của `PLO_DB_UPDATE.md` §4 là "tham chiếu, chờ Khoa" và lấy ví dụ 72% làm phản biện; đề xuất làm `POINTS_RATIO` trước | Người dùng chỉ ra "làm theo công thức này"; AI mở lại §4.1–4.2 và viết lại `F06` §4.2 | Quá thận trọng, không hiểu đúng ý định người dùng (công thức trong tài liệu đã là lựa chọn của dự án) | `4377683` |
| B4 | 2026-10-27 | `F06` mục 4.4 ghi `ALL_PIS_PASSED`/`AVERAGE_PIS` "cài được ngay" dù tài liệu không có công thức cấp PLO | Khi liệt kê công thức còn thiếu (CT-04) thấy mâu thuẫn với mục 4.2 | Suy diễn "hiển nhiên" thành đặc tả; vi phạm quy tắc không bịa công thức/ngưỡng | `4377683` |
| B5 | 2026-10-27 | `F01` ghi `username` ≥ 3 ký tự như thể đã nằm trong validator MongoDB | Đối chiếu khối `users` trong `database_import.js`: validator không ép; chỉ `PLO_DB_UPDATE.md` ghi | Lẫn đặc tả với hợp đồng dữ liệu thực tế | `4377683` |
| B6 | 2026-10-27 | `ScopeAuthorizationMatrixIntegrationTest` ban đầu sử dụng chuỗi mock ID `"671dcba5f123456789abcttt"` chứa ký tự `'t'` (không phải hex) và `"prog-001"`, dẫn đến `ConversionFailedException` khi chuyển sang `ObjectId` do `targetType = FieldType.OBJECT_ID` | Chạy thực nghiệm `./mvnw test`: Surefire báo lỗi `Failed to convert from type [java.lang.String] to type [org.bson.types.ObjectId]` | Bỏ quên ràng buộc ObjectId (24 ký tự hex hợp lệ) khi tạo test fixture cho document và UserScope có `targetType = FieldType.OBJECT_ID`. Đã sửa thành các chuỗi 24 ký tự hex hợp lệ | _Chờ sinh viên điền commit_ |
| B7 | 2026-11-02 | Cổng JaCoCo có sẵn trong `pom.xml` không bao giờ fail: mẫu `com/hcmute/.../service/impl/**` đặt trong `<rule><includes>` không khớp gì | Đặt `minimum=0.99`, `haltOnFailure=true` mà build vẫn `BUILD SUCCESS` | Nhầm cú pháp `includes` của rule (tên gói dạng chấm) với `includes` cấp goal (tên tệp `.class`); cổng chưa từng đỏ nên không ai nhận ra | PR #62 |
| B8 | 2026-11-02 | google-java-format 1.37.0 (bản mới nhất lúc chọn) không chạy với Spotless 3.10.4 (`InvocationTargetException`) | Chạy thật trên JDK 25 | Chỉ tra "latest" ở Maven Central, không thử tương thích; đã ghim 1.36.1 | PR #62 |
| B9 | 2026-11-02 | `CorrelationIdFilter` ghi nguyên header client vào response/MDC (response splitting / log injection); không test nào kiểm tra | SpotBugs phát hiện | Tin dữ liệu từ client; đã xác thực ký tự `[A-Za-z0-9._-]{1,128}` và thêm 6 test | PR #62 |
| B10 | 2026-11-02 | Jackson chấp nhận số làm thứ tự enum: `{"contribution": 1}` tạo dòng ma trận `R`, `{"status": 1}` đặt `ACTIVE` (trái US-07/AC-2) | Test hợp đồng DTO mới: 3 ca đỏ trước khi sửa | Cấu hình Jackson mặc định cho phép ordinal; bật `FAIL_ON_NUMBERS_FOR_ENUMS` trong `JacksonConfig` | PR #61 |
| B11 | 2026-11-02 | Agent CI giả định `trivy fs` quét được JAR; thực tế báo "sạch" giả | Chạy thật so sánh với `trivy rootfs` | Giả định hành vi công cụ không kiểm chứng; đổi sang `rootfs` | PR #60 |
| B12 | 2026-11-02 | Agent CI ghi "thiếu JaCoCo trong pom" (sai: đã có nhưng `haltOnFailure=false`); agent tài liệu giả định luồng "tạo CTĐT + ghi audit trong transaction" (không có trong mã) | Tự đối chiếu mã/`grep` trước khi push | Suy từ kế hoạch/trí nhớ trước khi đọc mã; đã sửa ADR/README/sơ đồ | PR #59, #60 |
| B13 | 2026-11-02 | Lệnh lint trong hợp đồng CI (`-DskipTests spotless:check spotbugs:check`) khiến SpotBugs in "No files found" rồi vẫn thành công | Agent static-analysis kiểm chứng sau `clean`; điều phối viên sửa workflow | Thiếu `test-compile`; đã thêm `test-compile` và `pmd:cpd-check` | PR #60 (941bc9c) |
| B14 | 2026-11-02 | UI: regex `runtime-config` chấp nhận `//evil.example.org`; regex nginx `{8}` không đặt trong dấu nháy làm nginx không khởi động; image nền có CVE có bản vá | Test âm; chạy container thật; Trivy | Thiếu ca âm; cú pháp nginx; image nền cũ — đã thêm `apk upgrade` | PR #42 |
| B15 | 2026-11-02 | UI: import sai `NzToolTipModule` (đúng `NzTooltipModule`); regex nhận diện chi tiết nội bộ bỏ sót `MongoSocketException`; giả định chưa kiểm chứng "tỷ lệ là phân số 0–1" | TypeScript, test, và ghi vào điểm cần xác nhận hợp đồng | Nhớ sai tên API; regex quá hẹp; hợp đồng F06/F07 chưa có (TD-26) | PR #41 |
| B16 | 2026-11-04 | Nhầm phương thức getter của `AppException` (`getStatus()` thay vì `getHttpStatus()`) trong bài kiểm thử `TermServiceImplTest` | Trình biên dịch `javac` phát hiện khi chạy `mvnw test-compile` | Dựa vào quán tính API Response thay vì đọc trực tiếp lớp `AppException.java` | PR #74 |
| B17 | 2026-11-05 | Gộp trường `status` (`DRAFT`/`ACTIVE`/`ARCHIVED`) vào `ProgramVersionUpdateRequest` tại `PUT /api/v1/program-versions/{id}`, làm `PROGRAM_MANAGER` có thể tự chuyển `ACTIVE` khi sửa thông tin chung và lệch với thiết kế `f02-ctdt-plo-pi.md` (quy định tách riêng `PUT /api/v1/program-versions/{id}/status`) | Sinh viên phát hiện khi rà soát phân quyền giữa QA duyệt CTĐT và việc chỉnh sửa phiên bản CTĐT | Khi code F02, AI tiện tay gộp cập nhật trạng thái vòng đời vào chung DTO sửa metadata mà không tách endpoint `/status` như các tài nguyên khác (`User`, `Term`, `Syllabus`) | `fix/f02-separate-program-version-status` |
| B18 | 2026-11-05 | Khi tách `updateProgramVersionStatus` trong `ProgramVersionServiceImpl.java`, AI viết lại `getProgramVersions` dùng `PageResponse.builder().items(items)` trong khi `PageResponse` thực tế dùng trường `content` và `PageResponse.of(...)` | Trình biên dịch `javac` báo lỗi `cannot find symbol: method items(...)` khi chạy `mvnw test` | Ảo giác tên phương thức builder của `PageResponse` do không đọc lại phần đầu file `ProgramVersionServiceImpl.java` trước khi ghi file | `fix/f02-separate-program-version-status` |
| B19 | 2026-11-06 | Khi thiết kế ADR 0010 và hiện thực `DepartmentController`, AI chỉ tạo `POST /assign-course` và `/unassign-course` mà bỏ sót API cho Trưởng bộ môn lấy danh sách giảng viên (trong khi `GET /api/v1/users` chỉ mở cho `ADMIN`), đồng thời không kiểm tra phạm vi Khoa/Ngành (`scope.programIds`) giữa Trưởng bộ môn và Giảng viên khiến Trưởng bộ môn có thể thấy hoặc phân công nhầm giảng viên khoa khác | Sinh viên phát hiện khi phản biện kế hoạch F03 ("ê nhưng mà nếu mà làm như này thì bộ môn thấy được tất cả giảng viên để phân công đề cương luôn à") | AI giả định ngầm rằng UI có thể lấy danh sách giảng viên từ API người dùng chung và chỉ kiểm tra `scope.courseIds` trên môn học mà quên kiểm tra phạm vi đơn vị (`scope.programIds`) của giảng viên được phân công | `feat/f03-department-lecturers-scope` |
| B20 | 2026-11-08 | `EnrollmentCsvParser.Result` (record giữ `List`) và hai test `EnrollmentImportIntegrationTest` gọi `.getXxx()` trên kết quả `findById`/`findOne` có thể null; `./mvnw verify` báo 6 lỗi SpotBugs (`EI_EXPOSE_REP`, `EI_EXPOSE_REP2`, `NP_NULL_ON_SOME_PATH_FROM_RETURN_VALUE`) dù 1054 test đã xanh | Chạy `./mvnw -B -ntp verify` trọn vẹn trước khi đẩy mã (chặng `spotbugs:check` trong CI sẽ đỏ) | Chỉ chạy test từng nhóm nên chưa thấy chặng phân tích tĩnh; record công khai list có thể sửa từ ngoài; `assertThat(x).isNotNull()` không làm SpotBugs coi x là khác null. Sửa gốc: `List.copyOf` ở constructor và accessor, `Objects.requireNonNull` trong test (không tắt rule) | _Chờ sinh viên điền commit_ |
| B21 | 2026-11-08 | Test `statusChangeAuthorizationAndValidation` kỳ vọng ID ghi danh sai định dạng (`bad-id`) trả 400 nhưng API trả 403 | Chạy `EnrollmentIntegrationTest`: `Status expected:<400> but was:<403>` | Hiểu sai thứ tự: `@PreAuthorize` (fail-closed) chạy trước validate `@Pattern` ở path; hành vi này của mã đúng và nhất quán với TD-22. Sửa kỳ vọng của test kèm chú thích lý do (không sửa mã) | _Chờ sinh viên điền commit_ |
| B22 | 2026-11-08 | Định nghĩa thêm `canAccessSection(UserPrincipal, CourseSection, AccessType)` cạnh `canAccessSection(UserPrincipal, String, AccessType)`: các test cũ gọi `canAccessSection(principal, null, READ)` sẽ không biên dịch được (lời gọi mơ hồ) | Rà `grep "canAccessSection(.*null"` ở `src/test` trước khi biên dịch | Quên rằng literal `null` khớp cả hai overload. Đổi tên phương thức mới thành `canAccessLoadedSection` để không phải sửa test cũ | _Chờ sinh viên điền commit_ |
| B23 | 2026-11-08 | Hai người cùng duyệt một bài đánh giá: người đến sau nhận HTTP 500 thay vì 409 (AI chỉ tính tới `OptimisticLockingFailureException`) | Viết test đồng thời `AssessmentIntegrationTest#new01_concurrentApprovalHasASingleWinner`: trả 500, log báo MongoDB `WriteConflict` (mã 112) bọc trong `DataIntegrityViolationException` | Trong transaction MongoDB, xung đột ghi cùng document báo lỗi 112 ở máy chủ trước khi kiểm `@Version`; AI giả định chỉ có lỗi khóa lạc quan của Spring. Sửa: `GlobalExceptionHandler` ánh xạ 112 sang 409, thêm `WriteConflictHandlingTest` | `dcb4b2d` |
| B24 | 2026-11-08 | Test tìm nhật ký kiểm toán theo `entity.id` (theo `database_import.js` và mã truy vấn có sẵn) không thấy dòng nào dù đã ghi | Test `new01_ac3_approve` báo 0 dòng; `mongosh` cho thấy dữ liệu nằm ở `entity._id` và là ObjectId | Spring Data đổi thuộc tính tên `id` của đối tượng lồng nhau thành `_id` và đổi chuỗi ObjectId hợp lệ thành ObjectId; AI tin vào tên trường trong tài liệu thay vì dữ liệu thật. Ghi nợ kỹ thuật TD-34 (bộ lọc `entityId` hiện có cũng dùng `entity.id`) | _Chờ sinh viên điền commit_ |
| B25 | 2026-11-08 | Hai test gọi `putAs(..., read(result, "$.id"))` bị `ClassCastException: String cannot be cast to Object[]` | Chạy `AssessmentIntegrationTest` | `read` là phương thức generic `<T> T`, đặt ở vị trí tham số varargs `Object...` thì T bị suy ra là `Object[]`. Sửa: gán ra biến `String id` trước | _Chờ sinh viên điền commit_ |
| B26 | 2026-11-10 | Bản nháp đầu của `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md` vẫn giữ công thức chia điểm câu hỏi theo trọng số `w_{p,k,j}` (`Score = RawScore * w`) và kiểm chứng "bảo toàn tổng điểm môn học" | Sinh viên (`minhat5`) đọc lại tài liệu và phát hiện lệch yêu cầu nghiệp vụ của GVHD | AI bị quán tính từ cấu trúc `outcomeMappings[{cloId, weight}]` và `level = COURSE` của CSDL v0.5 cũ. Đã sửa toàn bộ đặc tả: điểm từng CLO tại từng câu hỏi (kể cả câu có nhiều CLO) đều do giảng viên nhập trực tiếp không qua trọng số, bỏ đo kết quả bài kiểm tra/điểm môn học (`COURSE`), và bổ sung `cloId` vào khóa của `scores` | chưa commit |
| B27 | 2026-11-13 | Record `AssessmentScoreTemplate(String fileName, byte[] content)` trả về và nhận trực tiếp mảng mutable `byte[]`, vi phạm quy tắc an toàn biểu diễn nội bộ của SpotBugs (`EI_EXPOSE_REP`, `EI_EXPOSE_REP2`); đồng thời test fixture thừa field `adminToken` trong `DepartmentIntegrationTest` (`URF_UNREAD_FIELD`) | CI/Local chạy `spotbugs:check` bị fail với 3 bugs | AI dùng canonical record constructor mặc định cho `byte[]` mà không clone mảng dẫn đến nguy cơ lộ tham chiếu mutable; test fixture khai báo biến nhưng không assert. Sửa gốc: defensive copy `.clone()` trong compact constructor và accessor record, xóa field test thừa (tuân thủ quy tắc CLAUDE.md không dùng `@SuppressWarnings`) | `a6dc7e9` |
| B28 | 2026-11-13 | Trùng lặp mã nguồn (CPD 7.17.0): 111 tokens trích xuất `cloCodeMap` từ `AssessmentItem` qua `cloRepository` lặp giữa `AssessmentServiceImpl` và `ImportBatchServiceImpl`; 101 tokens assert MockMvc kiểm tra READ/WRITE bị cấm lặp trong `ScopeAuthorizationMatrixIntegrationTest` | CI/Local chạy `mvnw pmd:cpd-check` fail với `found 2 duplications` | Khi viết tính năng F05b và refactor vai trò QA, AI sao chép đoạn stream ánh xạ CLO thay vì gom vào `AssessmentItemValidator`; trong test copy lại khối `mockMvc.perform` thay vì trích helper method. Sửa: gom logic nghiệp vụ vào `AssessmentItemValidator.resolveCloCodeMap` và thêm helper `expectReadAndWriteForbidden` | _Chờ sinh viên điền commit_ |
| B29 | 2026-11-15 | Mã do multi-agent sinh cho F07 Analytics dù pass toàn bộ unit/integration tests và `spotless:check` nhưng làm đỏ 2 cổng phân tích tĩnh của CI: 5 lỗi SpotBugs (`DLS_DEAD_LOCAL_STORE` biến thừa `totalEvaluated` tại `AnalyticsServiceImpl:1321`; 4 lỗi `URF_UNREAD_FIELD` cho `clo2`, `plo1`, `otherLecturerToken` trong `AnalyticsControllerIntegrationTest` và `qaPrincipal` trong `AnalyticsServiceImplTest`) cùng 7 khối trùng lặp PMD CPD (`>= 100` tokens ở kiểm tra vai trò, dựng `MatrixHeader`, lọc `termId`, chuyển `AggregateResult` sang `MatrixMetricCell` lặp với cả `ReportServiceImpl`, và stub mock trong test) | Chạy `./mvnw -B -ntp test-compile spotbugs:check pmd:cpd-check spotless:check` trước khi tạo commit/PR | Subagent tập trung làm xanh test chức năng và Spotless mà bỏ sót chạy `spotbugs:check` + `pmd:cpd-check` với `includeTests=true`. Sửa tận gốc không dùng `@SuppressWarnings`: xóa biến chết `totalEvaluated`, xóa field fixture thừa và bổ sung unit test cho `qaPrincipal`, trích xuất `RoleFlags`/`resolveRoleFlags`, `toMetricCell`, `matchesTerm`, `toTermHeaders`/`toSectionHeaders`/`toCloHeaders`/`loadPloHeaders`/`loadPiHeaders` và helper `stubCourseSectionsCloScenario` | `e733fff` |
| B30 | 2026-11-15 | `AnalyticsControllerIntegrationTest` pass 18/18 trên DB test trống cục bộ nhưng làm đỏ GitHub Actions CI trên PR #91 do lỗi `Document failed validation` (MongoDB code 121) | Kiểm tra log CI của PR #91 và đối chiếu `$jsonSchema` trong `doc/database_import.js` | Môi trường local chạy test trên DB phụ chưa nạp `doc/database_import.js`, trong khi CI nạp đầy đủ `$jsonSchema` validator v0.7 cho 25 collections; fixture thủ công trong `AnalyticsControllerIntegrationTest` thiếu `syllabusId` trên `course_sections`, thiếu `scope` & `lockKey` trên `calculation_runs`, thiếu `scope` trên `aggregate_results` và sai chuẩn `clos`. Đã sửa tận gốc test fixture bằng `ApiTestFixtures` khớp 100% schema v0.7 (tuyệt đối không sửa schema) | PR #91 |
| B31 | 2026-12-10 | Cộng trùng trọng số bài hiện tại trong `computeSectionCloWeightTotals`: `ownWeight` ra 1.2 thay vì 0.6 vì điều kiện fallback kiểm tra `totalByClo.containsKey(current.getId())` trong khi key của map là `cloId`, nên luôn đúng và cộng thêm lần hai | Unit test `AssessmentCloEnrichmentTest.getCoverage_sectionTotalsComputedByBackend` bắt được (expected 0.6 but was 1.2) | AI lẫn lộn key của hai map khác miền giá trị (assessmentId vs cloId) khi viết nhánh "bài chưa lưu". Sửa: kiểm tra sự hiện diện theo `id` trong danh sách bài của lớp (`anyMatch`) | _Chờ sinh viên điền commit_ |
| B32 | 2026-12-10 | Ba lỗi tự sinh trong cùng phiên: (1) hai overload `cloCodesById` trùng 26 dòng làm đỏ cổng PMD CPD; (2) `Set-Content -Encoding UTF8` trên PowerShell 5.1 ghi BOM + đổi codepage làm hỏng tiếng Việt trong test file thành mojibake; (3) stub Mockito thừa (`chapterRepository`, `termRepository`) bị strict-stubbing từ chối ở 3 test | Chạy `pmd:cpd-check` (fail), `git diff` thấy mojibake, surefire báo `UnnecessaryStubbingException` | AI viết 2 overload copy-paste thay vì một helper; dùng cmdlets PowerShell ghi file Unicode thay vì edit tool; stub trước khi biết nhánh code có chạy hay không. Sửa: gom `collectCloIds`, khôi phục file bằng `git checkout` rồi chèn lại bằng edit tool, bỏ stub thừa | _Chờ sinh viên điền commit_ |
| B33 | 2026-12-10 | (1) `AssessmentScorePageResponse extends PageResponse` với cả hai cùng `@Builder` → compile error "builder() cannot hide" và "cannot find symbol content(...)"; (2) khối faculty-scope trong `getDashboardSummary` sao chép nguyên văn 18 dòng từ `getCalculationRuns` làm đỏ PMD CPD | `mvn compile` và `pmd:cpd-check` trong lint chain | Lombok `@Builder` trên class con không kế thừa trường của cha khi cha cũng dùng `@Builder` (cần `@SuperBuilder` ở cả hai); AI viết mới theo thói quen sao chép thay vì trích helper dùng chung. Sửa: đổi `PageResponse` + class con sang `@SuperBuilder`, trích `resolveFacultyScope`/`FacultyScopeIds` dùng lại ở cả hai đường | _Chờ sinh viên điền commit_ |

## C. Danh sách kiểm soát đầu ra AI đã áp dụng

Mỗi PR có AI hỗ trợ tick các mục: build/lint/test đã chạy thật; API thư viện đã đối chiếu tài liệu chính thức đúng phiên bản; dependency mới có lý do và giấy phép; không có secret/dữ liệu thật; không chép mã ngoài; nghiệp vụ đối chiếu `GiaiThich_CoSoDuLieu.md`.

## D. Nguồn và giấy phép của mã/tài liệu tham khảo

| Ngày | Nội dung | Nguồn (URL) | Giấy phép | Dùng ở đâu |
|---|---|---|---|---|
| 2026-11-02 | Spotless 3.10.4 + google-java-format 1.36.1; SpotBugs 4.10.5; PMD/CPD 7.17.0; JaCoCo 0.8.15; sonar-maven-plugin 5.8.0.7211 | Maven Central | Giấy phép ghi trong ADR 0005 (không đọc được từ POM — **sinh viên kiểm lại**) | `pom.xml` (PR #62) |
| 2026-11-02 | gitleaks 8.30.1, Trivy (binary ghim SHA-256), actions ghim phiên bản | GitHub releases | MIT / Apache-2.0 (kiểm tra lại) | `.github/workflows/ci.yml` (PR #60, UI #42) |
| 2026-11-02 | @playwright/test 1.63.0, playwright-core 1.63.0 (Apache-2.0), @axe-core/playwright 4.13.0 và axe-core 4.13.0 (MPL-2.0), @vitest/coverage-v8 4.1.12 | npm | Đọc từ `node_modules` (theo báo cáo agent) | `package.json` UI (PR #42) |

## E. Để vấn đáp — 4 câu hỏi bảo vệ đồ án tốt nghiệp trước Hội đồng (Dành cho Sinh viên IT và IBS)

Phần này chuẩn bị sẵn câu trả lời khoa học, chuẩn mực cho 4 câu hỏi trọng tâm mà Hội đồng chấm đồ án tốt nghiệp thường chất vấn. Nội dung được biên soạn song song theo hai góc nhìn: **Sinh viên chuyên ngành Công nghệ thông tin (IT)** và **Sinh viên chuyên ngành Kinh doanh số (IBS)**.

---

### Câu hỏi 1: Bạn đã làm gì trong bước này? (What did you do?)

#### Trả lời góc nhìn Sinh viên IT:
- **Kiến trúc mã nguồn 3 tầng chuẩn mực & SOLID:** Tái cấu trúc mã nguồn dự án `LMS-API` theo mô hình Package-by-Layer ở cấp gốc package `com.hcmute.lms.lmsapi`:
  - `controller`: Tiếp nhận HTTP Request, kích hoạt Bean Validation, chuyển đổi và trả về DTO.
  - `dto`: Chứa các lớp truyền dữ liệu (`ErrorResponse`, `FieldErrorDetail`), tách bạch hoàn toàn khỏi tầng exception và document theo nguyên lý Single Responsibility (SRP).
  - `service` (Interface) & `service.impl`: Chứa hợp đồng và logic nghiệp vụ, quản lý giao dịch `@Transactional`, không phụ thuộc vào Servlet HTTP (pure service).
  - `repository` (Interface) & `repository.impl`: Chứa hợp đồng Spring Data `MongoRepository` và triển khai truy vấn động phức tạp bằng `MongoTemplate` (`AuditLogRepositoryCustomImpl`).
  - `document`: Ánh xạ các thực thể CSDL MongoDB và Enum nghiệp vụ khớp với `$jsonSchema`.
  - `mapper` (Interface) & `mapper.impl`: Chuyển đổi dữ liệu và đảm nhiệm khử nhiễm dữ liệu nhạy cảm (`AuditLogMapperImpl`), tách rời khỏi Service theo SRP và DIP.
  - `exception`: Xử lý ngoại lệ tập trung với `GlobalExceptionHandler` và `ErrorCode`.
  - `config` & `filter`: Cấu hình hệ thống và bộ lọc `CorrelationIdFilter`.
- **Triển khai US-40 (Xử lý lỗi tập trung):** Xây dựng `@RestControllerAdvice` duy nhất chuyển đổi mọi ngoại lệ thành cấu trúc JSON chuẩn `{ timestamp, status, code, message, path, fieldErrors }`. Phân định chính xác các mã trạng thái HTTP (400, 401, 403, 404, 409, 422, 500) và che giấu hoàn toàn stack trace khi gặp lỗi 500.
- **Triển khai US-39 (Giám sát & Truy vết):** Tích hợp `spring-boot-starter-actuator` (chỉ mở `health` và `info`), cấu hình `SecurityConfig` mở công khai cho endpoint giám sát, và triển khai bộ lọc `CorrelationIdFilter` quản lý `X-Correlation-Id` cùng SLF4J MDC.
- **Cấu hình MongoDB Replica Set & Transaction:** Kích hoạt `MongoTransactionManager` trên cụm replica set `rs0`, đảm bảo tính nguyên tử cho các giao dịch nhiều collection (ví dụ nạp điểm đồng thời ghi `audit_logs`).
- **Tài liệu Hợp đồng liên repo:** Biên soạn `LMS-UI/doc/API-CONTRACT.md`, thiết lập tiếng nói chung giữa Frontend và Backend.
- **Tự động hóa CI Pipeline:** Cấu hình `.github/workflows/ci.yml` khởi chạy MongoDB 8.0 Replica Set, nạp schema và chạy `./mvnw -B verify` tự động khi tạo Pull Request.

#### Trả lời góc nhìn Sinh viên IBS:
- **Chuẩn hóa quy trình nghiệp vụ số:** Thiết lập nền tảng kỹ thuật bảo đảm tính pháp lý và độ tin cậy của quy trình đo lường chuẩn đầu ra (OBE).
- **Thiết lập quy chế kiểm toán số (Digital Audit Trail):** Quy định rõ 7 loại hành vi bắt buộc phải lưu vết kiểm toán trong `audit_logs` (nhập điểm, cập nhật điểm, duyệt ma trận đề thi, phê duyệt chuẩn đầu ra...). Đặc biệt, bắt buộc phải có trường `reason` (lý do giải trình) khi cập nhật điểm (`SCORE_UPDATE`), ngăn chặn hành vi sửa điểm tùy tiện.
- **Chuẩn hóa trải nghiệm người dùng số (UX Standardization):** Phối hợp xây dựng bảng ánh xạ mã lỗi trong `API-CONTRACT.md`. Chuyển hóa các lỗi kỹ thuật phức tạp thành các thông điệp cảnh báo thân thiện bằng tiếng Việt, giúp giảng viên và sinh viên hiểu rõ lý do bị từ chối (ví dụ: vi phạm quy tắc ma trận đề thi, điểm vượt quá thang điểm, xung đột phiên bản chỉnh sửa).
- **Đảm bảo tính toàn vẹn dữ liệu học thuật:** Đưa ra yêu cầu bắt buộc rằng mọi thao tác cập nhật điểm số phải đi kèm giao dịch (Transaction) để không bao giờ xảy ra tình trạng "điểm đã vào hệ thống nhưng không rõ ai nhập" hoặc "có vết kiểm toán nhưng dữ liệu điểm bị lỗi".

---

### Câu hỏi 2: Vì sao phần này có mặt và đóng vai trò gì trong đề tài đo lường chuẩn đầu ra? (Why in thesis?)

#### Trả lời góc nhìn Sinh viên IT:
- **Ngăn ngừa suy thoái kiến trúc (Architectural Erosion):** Một hệ thống đo lường chuẩn đầu ra đại học có miền nghiệp vụ rất phức tạp (tính toán qua nhiều cấp độ: Câu hỏi → CLO → PI → PLO theo nhiều trọng số). Nếu không áp dụng mô hình 3 tầng và các nguyên lý SOLID ngay từ Bước 00, mã nguồn sẽ nhanh chóng rơi vào tình trạng kết dính chặt (tightly coupled), các hàm nghiệp vụ đo lường bị lẫn lộn vào Controller hoặc truy vấn DB, dẫn đến việc không thể viết Unit Test độc lập và không thể mở rộng ở các bước F06, F07.
- **Bảo đảm tính nguyên tử (Atomicity) trong CSDL NoSQL:** MongoDB là hệ cơ sở dữ liệu Document. Khi thực hiện quy trình nhập điểm cho một lớp học phần hàng trăm sinh viên, hệ thống phải cập nhật song song nhiều collection (`student_results`, `course_sections`, `audit_logs`). Nếu không có Replica Set và `MongoTransactionManager`, bất kỳ sự cố mạng hoặc ngoại lệ nào ở giữa tiến trình sẽ để lại dữ liệu rác mồ côi (orphaned data), phá hủy tính đúng đắn của toàn bộ kết quả đo lường sau đó.
- **An toàn thông tin (Information Exposure Prevention):** Xử lý ngoại lệ tập trung giúp ngăn ngừa rò rỉ mã nguồn, tên class, câu lệnh truy vấn MongoDB hoặc cấu trúc hạ tầng máy chủ ra bên ngoài (tuân thủ tiêu chuẩn an toàn OWASP Top 10 và CWE-209).

#### Trả lời góc nhìn Sinh viên IBS:
- **Đáp ứng các tiêu chuẩn kiểm định giáo dục quốc tế (AUN-QA & ABET):** Trong kiểm định chất lượng đào tạo, minh chứng (Evidence) phải đảm bảo 3 yếu tố: Tính xác thực (Authenticity), Tính toàn vẹn (Integrity) và Khả năng truy xuất nguồn gốc (Traceability). Bước 00 đặt nền móng quản trị (Governance Framework): Mọi số liệu đo lường phục vụ báo cáo kiểm định sau này đều được truy vết nguồn gốc rõ ràng thông qua `audit_logs`.
- **Tối ưu hóa chi phí vận hành và rủi ro triển khai:** Hợp đồng giao tiếp `API-CONTRACT.md` giúp hai nhóm phát triển Frontend và Backend phối hợp ăn khớp, giảm thiểu thời gian kiểm thử tích hợp, tránh tình trạng "lệch pha" giao diện gây lãng phí nguồn lực đồ án.

---

### Câu hỏi 3: Các tham số, cấu hình, thư viện từ đâu mà có? (Where do params/libs come from?)

#### Trả lời góc nhìn Sinh viên IT:
- **`spring-boot-starter-actuator`:** Kế thừa từ bộ khung Spring Boot 4.1.0; phiên bản được quản lý tập trung bởi `spring-boot-starter-parent` nhằm loại trừ rủi ro xung đột thư viện (dependency hell).
- **`spring.mongodb.uri` và tham số `replicaSet=rs0`:** Kế thừa từ quy chuẩn kết nối của Spring Data MongoDB 4.x. Tham số `replicaSet=rs0` tương ứng chính xác với tên cụm Replica Set được khởi tạo trong Docker script `docker/mongo/entrypoint.sh` và service MongoDB của GitHub Actions CI runner.
- **Mã lỗi 121 của MongoDB:** Là mã định danh chuẩn (`Error Code 121: DocumentValidationFailure`) do MongoDB Server phát sinh khi một thao tác ghi tài liệu vi phạm quy tắc kiểm tra schema trong `doc/database_import.js`.
- **Cấu trúc DTO `ErrorResponse` và Header `X-Correlation-Id`:** Tuân thủ chuẩn mực thiết kế REST API (RFC 7231, RFC 7807 Problem Details) và mô hình truy vết phân tán W3C Trace Context, sử dụng SLF4J MDC (Mapped Diagnostic Context) có sẵn trong Logback.
- **Phân tách Package-by-Layer và Interface/Impl:** Căn cứ theo quy định tại `doc/coding-convention.md` §2, `.claude/rules/03-code-quality-and-git.md` và 5 nguyên lý thiết kế phần mềm kinh điển SOLID của Robert C. Martin (Uncle Bob).

#### Trả lời góc nhìn Sinh viên IBS:
- **Danh mục 7 giá trị trong `AuditAction`:** Được trích xuất từ tài liệu phân tích nghiệp vụ quản lý đào tạo `doc/GiaiThich_CoSoDuLieu.md` §4.29 và validator CSDL thực tế trong `doc/database_import.js`.
- **Quy tắc bắt buộc nhập `reason` khi `SCORE_UPDATE`:** Bắt nguồn từ Quy chế đào tạo đại học chính quy của Bộ GD&ĐT và quy trình phúc khảo, sửa điểm của Trường ĐH Sư phạm Kỹ thuật TP.HCM (mọi điều chỉnh điểm sau khi chốt sổ đều bắt buộc phải có căn cứ bằng văn bản).
- **Các quy tắc ánh xạ lỗi trên giao diện:** Dựa trên phương pháp phân tích trải nghiệm người dùng (UX Persona & Journey Mapping), đảm bảo rằng người dùng không bị mất trắng dữ liệu form khi xảy ra lỗi xác thực (400) hoặc lỗi nghiệp vụ (422).

---

### Câu hỏi 4: Nếu bỏ thành phần này đi thì hệ thống hoặc đề tài sẽ bị ảnh hưởng/phá vỡ ra sao? (What breaks if removed?)

#### Trả lời góc nhìn Sinh viên IT:
- **Nếu bỏ kiến trúc 3 tầng và SOLID (viết chung mã phẳng hoặc gọi DB từ Controller):**
  - Vi phạm nguyên lý Đơn trách nhiệm (SRP) và Đảo ngược phụ thuộc (DIP).
  - Controller bị gắn chặt với Mongo Driver; khi cần thay đổi thuật toán tính chuẩn đầu ra hoặc chuyển đổi cấu trúc lưu trữ, lập trình viên buộc phải sửa hàng loạt Controller.
  - Không thể viết Unit Test với Mockito cho tầng Service nếu Controller tự ý truy cập Repository. Dự án sẽ bị đánh trượt hoặc trừ điểm nặng ở Tiêu chí Đánh giá Chất lượng Mã nguồn (TC2.4).
- **Nếu bỏ MongoDB Replica Set `rs0`:**
  - `MongoTransactionManager` của Spring Boot sẽ ném ngoại lệ khi khởi động hoặc khi thực thi `@Transactional` vì MongoDB Standalone không hỗ trợ multi-document transactions.
  - Khi lưu điểm sinh viên thất bại ở sinh viên thứ 50, 49 sinh viên trước đó vẫn nằm lại trong CSDL còn bản ghi `audit_logs` có thể không được tạo, gây bất nhất dữ liệu nghiêm trọng.
- **Nếu bỏ `@RestControllerAdvice` (`GlobalExceptionHandler`):**
  - Mọi lỗi ngoại lệ hệ thống sẽ trả về trang HTML mặc định của Tomcat hoặc HTTP 500 kèm toàn bộ Stack Trace. Kẻ tấn công có thể khai thác thông tin này để tấn công cơ sở dữ liệu. Đồng thời, Frontend Angular sẽ bị lỗi phân tích cú pháp (parse error), làm giao diện bị đơ (crash UI).
- **Nếu bỏ `CorrelationIdFilter`:**
  - Khi có hàng trăm sinh viên và giảng viên đồng thời sử dụng hệ thống, các dòng log ở server sẽ đan xen nhau. Quản trị viên hệ thống hoàn toàn không thể biết dòng lỗi nào thuộc về request nào, gây bế tắc trong khâu điều tra sự cố.

#### Trả lời góc nhìn Sinh viên IBS:
- **Nếu bỏ kiểm toán `audit_logs` và ràng buộc `reason`:**
  - Đề tài mất đi tính minh bạch và độ tin cậy học thuật. Khi có nghi vấn về việc sửa điểm hoặc gian lận kết quả đo lường chuẩn đầu ra, hệ thống không có bằng chứng đối soát. Báo cáo đo lường sẽ bị Hội đồng kiểm định chất lượng từ chối công nhận.
- **Nếu bỏ tài liệu hợp đồng `API-CONTRACT.md`:**
  - Quy trình phát triển phần mềm bị phân rã; Frontend và Backend sẽ liên tục phát sinh lỗi không tương thích, kéo dài thời gian hoàn thành đồ án và gây trải nghiệm tồi tệ cho người dùng cuối.

---

> **Lưu ý hồ sơ vấn đáp phân hệ F01 (US-01, US-02, US-03):**  
> Toàn bộ 4 câu hỏi bảo vệ đồ án tốt nghiệp chuyên sâu cho phân hệ F01 (Xác thực Nimbus Resource Server, Quản lý phiên tokenVersion và Phân quyền phạm vi canAccessSection) theo góc nhìn kép Sinh viên IT và Sinh viên IBS được lưu trữ chi tiết tại:  
> `doc/de-van-dap/f01-xac-thuc-phan-quyen.md`.


---

## Phiên #15 — 2026-11-03: Cập nhật phân quyền khởi tạo danh mục CTĐT cho ADMIN và kích hoạt kiểm tra Scope cho PROGRAM_MANAGER (ADR 0005)

- **Sinh viên yêu cầu:** TinMH (IT) / minhat5
- **Mục tiêu:**
  1. Ban hành ADR 0005: Chuyển quyền tạo/sửa danh mục Ngành đào tạo (`POST/PUT /api/v1/programs`) từ `PROGRAM_MANAGER` sang `ADMIN` để giải quyết dứt điểm nghịch lý "con gà - quả trứng" với `ScopeValidationService` (F01) và bảo vệ Master Data cấp trường.
  2. Bổ sung `canAccessProgramVersion` vào `ScopeAuthorizationService`/`ScopeAuthorizationServiceImpl` và kích hoạt kiểm tra bắt buộc `scope.programIds` (`canAccessProgram` / `canAccessProgramVersion`) cho mọi thao tác ghi của `PROGRAM_MANAGER` trên `ProgramVersion`, `PLO`, `PI`, và ma trận I/R/M (`CoursePiContribution`).
  3. Cập nhật bộ kiểm thử tích hợp `ProgramIntegrationTest`, unit test `ProgramScopeAuthorizationTest`, và đồng bộ toàn bộ tài liệu dự án (`doc/adr/0005-...`, `doc/plan/F02-...`, `doc/sdd/02-...`, `doc/sdd/04-...`, `doc/srs/README.md`, `doc/test-plan.md`, `doc/de-van-dap/f02-...`).
- **Mã nguồn đã chỉnh sửa:**
  - `doc/adr/0005-phan-quyen-khoi-tao-danh-muc-ctdt.md`: Tạo mới ghi nhận quyết định kiến trúc.
  - `ScopeAuthorizationService.java` & `ScopeAuthorizationServiceImpl.java`: Bổ sung `canAccessProgramVersion(principal, programVersionId, accessType)`.
  - `ProgramController.java`: Sửa `@PreAuthorize` của `createProgram` và `updateProgram` sang `hasRole('ADMIN')`.
  - `ProgramVersionController.java`, `PloController.java`, `PiController.java`, `CoursePiContributionController.java`: Bổ sung SpEL `@scopeAuthorizationService.canAccessProgram(...)` và `canAccessProgramVersion(...)` kiểm tra `scope.programIds` cho `PROGRAM_MANAGER`.
  - `ProgramScopeAuthorizationTest.java`: Bổ sung unit test cho `canAccessProgramVersion`.
  - `ProgramIntegrationTest.java`: Cập nhật `ADMIN` tạo `Program` (201), `PROGRAM_MANAGER` tạo `Program` bị từ chối (403); `PROGRAM_MANAGER` tạo `ProgramVersion` ngoài scope bị từ chối (403), đúng scope thành công (201).
  - Cập nhật tài liệu: `doc/plan/F02-ctdt-plo-pi.md`, `doc/sdd/02-component.md`, `doc/sdd/04-sequence.md`, `doc/srs/README.md`, `doc/test-plan.md`, `doc/de-van-dap/f02-ctdt-plo-pi.md`.
- **Kết quả kiểm thử:**
  - `mvn test -Dtest=ProgramIntegrationTest,ProgramScopeAuthorizationTest`: 12/12 tests passed (BUILD SUCCESS).
  - `mvn test -Dtest=ScopeAuthorizationMatrixIntegrationTest,ScopeAuthorizationEmpiricalChallengeTest`: 29/29 tests passed (BUILD SUCCESS).


---

## Phiên #16 — 2026-11-03: Hiện thực hóa phân hệ F03 (US-09) — Quản lý Học phần và Gán học phần vào Phiên bản CTĐT (Issue #20)

- **Sinh viên yêu cầu:** TinMH (IT) / minhat5
- **Mục tiêu:**
  1. Rà soát toàn bộ các GitHub Issues thuộc phân hệ F03 (`#20`, `#21`, `#22`, `#23`).
  2. Đánh giá tính khả thi và dữ kiện đầu vào: Xác định Issue #20 (`[F03] US-09`) có đầy đủ dữ kiện, đặc tả và điều kiện tiên quyết từ F00/F01/F02; các Issue #21 (US-10), #22 (US-11), #23 (US-12) bị vướng các phụ thuộc chưa hoàn thành (F05a `terms`, tài liệu đề cương gốc Q02, ngưỡng CLO Q12, ma trận CLO-PI duyệt từ Khoa Q14).
  3. Hiện thực trọn vẹn US-09 bao gồm:
     - Enums: `CourseType` (`COMPULSORY`, `ELECTIVE`), `CourseCategory` (`FOUNDATION`, `MAJOR_FOUNDATION`, `SPECIALIZED`, `CAPSTONE_PROJECT`, `THESIS`).
     - Entity: `ProgramCourse` (`program_courses`) với compound unique index `{'programVersionId': 1, 'courseId': 1}`.
     - Repositories: `CourseRepository`, `ProgramCourseRepository`, `CoursePiContributionRepository.existsByCourseId`.
     - DTOs & Mappers: `CourseRequest`, `CourseUpdateRequest`, `CourseResponse`, `ProgramCourseRequest`, `ProgramCourseUpdateRequest`, `ProgramCourseResponse`, `CourseMapper`, `ProgramCourseMapper`.
     - Services & Controllers: `CourseServiceImpl`, `ProgramCourseServiceImpl`, `CourseController` (`/api/v1/courses`), `ProgramCourseController` (`/api/v1/program-versions/{programVersionId}/courses`).
     - Kiểm soát truy cập Scope-based Security: tích hợp `@scopeAuthorizationService.canAccessProgramVersion` (ADR 0005) bảo đảm fail-closed cho `PROGRAM_MANAGER`.
     - Toàn vẹn tham chiếu cấp ứng dụng: Kiểm tra học phần tiên quyết `prerequisiteCourseIds` (chặn không tồn tại, chặn tự tham chiếu), cơ chế Restrict Delete (chặn xóa học phần đã được gán vào `program_courses` hoặc `course_pi_contributions`).
  4. Kiểm thử toàn diện:
     - Unit tests: `CourseServiceImplTest` (8 tests), `ProgramCourseServiceImplTest` (9 tests).
     - Validation tests: `CourseValidationTest` (5 tests).
     - MockMvc Integration tests: `CourseIntegrationTest` (10 tests) chạy trên MongoDB Replica Set thật (`rs0`), bao phủ US-09/AC-1 (tạo học phần, 409 trùng code), US-09/AC-2 (gán vào CTĐT, 409 trùng), US-09/AC-3 (422 tiên quyết không hợp lệ), RBAC & Scope Authorization (403), toàn vẹn Restrict Delete (422).
  5. Soạn thảo hồ sơ vấn đáp bảo vệ đồ án tốt nghiệp `doc/de-van-dap/f03-hoc-phan-clo.md` theo góc nhìn bổ trợ IT & IBS.
- **Kết quả kiểm định chất lượng (DoD):**
  - Spotless formatting: Tất cả 216 files tuân thủ google-java-format.
  - SpotBugs analysis: 0 bugs found.
  - PMD CPD duplication check: 0 duplications found.
  - JaCoCo coverage: Vượt ngưỡng kiểm định.
  - Toàn bộ test suite dự án: 870/870 tests passed (0 failures, 0 errors).


---

## Phiên #17 — 2026-11-04: Hiện thực hóa US-04 — API xem nhật ký thao tác `GET /api/v1/audit-logs` (Issue #18)

- **Sinh viên yêu cầu:** TinMH (IT)
- **Công cụ / mô hình:** Claude Code, claude-sonnet-5-5
- **Mục tiêu:** Rà soát F01 trên GitHub Issues, làm US-04 (#18) và hoãn NEW-03 (#19, gắn nhãn `hoãn`).
- **File AI sinh/sửa (chưa commit, nhánh `feat/f01-us04-audit-logs-api`):**
  - Mã: `controller/AuditLogController`, `service/AuditLogQueryService` + `impl/AuditLogQueryServiceImpl`, `dto/AuditLogResponse`; sửa `repository/AuditLogRepositoryCustom` + `impl` (thêm `searchLogs` phân trang, lọc `userId` bằng ObjectId), `mapper/AuditLogMapper` + `impl` (thêm `toResponse`, làm sạch lại `before`/`after` khi đọc).
  - Test: `AuditLogApiIntegrationTest` (15 ca), `AuditLogQueryServiceImplTest` (4), thêm ca vào `AuditLogRepositoryCustomUnitTest` (2) và `AuditLogMapperUnitTest` (1).
  - Tài liệu: `doc/plan/F01-nguoi-dung-phan-quyen.md` (AC US-04/AC-1..5, bảng API, mục 9), `doc/test-plan.md`, và `LMS-UI/doc/API-CONTRACT.md` §5.5 (repo UI, chưa commit).
- **Quyết định của AI cần sinh viên xác nhận:**
  - Chỉ `ADMIN` được đọc (issue ghi "ADMIN và/hoặc QA_OFFICER — hỏi"). Chưa hỏi Khoa/GVHD.
  - Tên tham số lọc `entity` (tên collection) + `entityId` + `userId` + `from`/`to`; đây là lựa chọn của AI bám theo chữ trong issue.
  - Không thêm dependency, không đổi schema CSDL.
- **Kiểm chứng đã làm:**
  - `./mvnw test` cho 4 lớp test liên quan US-04 (`AuditLogApiIntegrationTest`, `AuditLogQueryServiceImplTest`, `AuditLogRepositoryCustomUnitTest`, `AuditLogMapperUnitTest`): 26/26 pass; `spotless:check` và `spotbugs:check` = 0 lỗi.
  - Lượt chạy đầu dùng MongoDB đơn lẻ cổng 27017 (database tạm, đã xóa) vì Docker đang tắt; `ApiContractIntegrationTest#f01ResponsesDoNotLeakSecrets` lỗi ở lượt đó do thiếu transaction.
  - Phát hiện DB Docker cũ (nạp tay bằng `mongo:8.0`) thiếu `previousCourseIds` ở `program_courses` và còn `departmentId`, `ml_experiments` so với `database_import.js` hiện tại; image `lms-mongo` cũng build trước commit `6bec776`. Đã build lại `lms-mongo:latest` và chạy container `lms-mongo-rs0` (cổng 27018, volume mới `lms-mongo-data-v2`); volume và container cũ giữ nguyên, chưa xóa.
  - `./mvnw -B -ntp -o verify` trên `rs0` mới: **895 test, 0 lỗi, 0 skip, BUILD SUCCESS** (gồm spotless, SpotBugs, JaCoCo trong `verify`). Chưa xem lần chạy CI trên GitHub.
- **Lỗi AI tự phát hiện khi làm (để điền bảng B):**
  - Fixture test repository giả lập "trang đầy" sai: `PageableExecutionUtils.getPage` suy tổng từ offset khi trang ngắn nên không gọi `count` (test báo 21 thay vì 41). Sửa fixture, không sửa mã.
  - Assertion giả định `Query.limit(-1).skip(-1)` cho giá trị -1; thực tế `isLimited()` = false. Sửa test theo hành vi thật.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

 PR nên ghi `Closes #18`; sinh viên IBS review.

---

## Phiên #18 — 2026-11-03: Hiện thực hóa phân hệ F03 các nội dung liên quan đến CLO (US-10, US-11, US-12)

- **Sinh viên yêu cầu:** TinMH (IT) / minhat5
- **Mục tiêu:**
  1. Hiện thực hóa các thành phần liên quan đến CLO trong `doc/plan/F03-hoc-phan-clo.md`:
     - Quản lý đề cương môn học theo phiên bản (`syllabi` - US-10).
     - Quản lý chuẩn đầu ra học phần (`clos` - US-11).
     - Quản lý liên kết CLO-PI và ma trận CLO x PI (`clo_pi_links` - US-12).
  2. Xử lý nghiêm ngặt các nội dung chưa được xác nhận để tránh làm sai:
     - Q02: Không tự seed văn bản đề cương từ trí nhớ; `contentOriginal` để trống chuỗi rỗng `""` hoặc nhận từ client.
     - Q12: Không gán giá trị mặc định cho `clos.measurement`; để `null` cho tới khi Khoa xác nhận.
     - Q14: Không tự suy diễn hay gán ma trận CLO-PI giả định.
     - Q22: `weight` trong `clo_pi_links` được phép `null`.
     - F05a: Chưa có `terms` nên chưa so sánh thời gian thực tế `effectiveTo >= effectiveFrom`.
  3. Cài đặt các Entity NoSQL MongoDB:
     - `Syllabus` (`syllabi`) với compound unique index `{'courseId': 1, 'version': 1}`.
     - `Clo` (`clos`) với compound unique index `{'syllabusId': 1, 'code': 1}`.
     - `CloPiLink` (`clo_pi_links`) với compound unique index `{'cloId': 1, 'piId': 1}`.
  4. Cài đặt DTOs, Mappers, Repositories, Services và Controllers cho:
     - `/api/v1/courses/{courseId}/syllabi`, `/api/v1/syllabi/{id}/status`
     - `/api/v1/syllabi/{syllabusId}/clos`, `/api/v1/clos/{id}`
     - `/api/v1/syllabi/{syllabusId}/clo-pi-links`, `/api/v1/clo-pi-links/{id}`, `/api/v1/syllabi/{syllabusId}/clo-pi-matrix`, `/api/v1/clo-pi-links/{id}/verification`
  5. Ràng buộc toàn vẹn và nghiệp vụ:
     - Đề cương `CONFIRMED` đóng băng (freeze) không cho sửa/xóa/thêm CLO (HTTP 422 - US-10/AC-3).
     - Restrict Delete: Chặn xóa CLO khi đã có trong liên kết `clo_pi_links` (HTTP 422).
     - Regex mã CLO: `^CLO[0-9]+$` và bloomLevel 1-6 (HTTP 400).
     - Scope Authorization cho `QA_OFFICER` khi thẩm định liên kết ma trận (HTTP 403 khi out-of-scope).
  6. Kiểm thử tự động:
     - Unit tests: `SyllabusServiceImplTest` (9 tests), `CloServiceImplTest` (10 tests), `CloPiLinkServiceImplTest` (7 tests).
     - Validation tests: `CloValidationTest` (5 tests).
     - MockMvc Integration tests: `CloIntegrationTest` (4 tests) chạy trên MongoDB Replica Set thật `rs0`.
  7. Bổ sung hồ sơ vấn đáp `doc/de-van-dap/f03-hoc-phan-clo.md` giải thích lý do nhận diện CLO bằng `_id`, phiên bản hóa đề cương, và collection `clo_pi_links`.
- **Kết quả kiểm định chất lượng (DoD):**
  - Spotless formatting: 255 files clean.
  - SpotBugs: 0 bugs found.
  - PMD CPD: 0 duplications found.
  - Test suites: 35/35 new tests passed; toàn bộ test suite dự án đạt 100%.


---

## Phiên #19 — 2026-11-04: Hoàn thiện nhánh F03 — sửa SpotBugs, phân quyền theo phạm vi cho đề cương/CLO (ADR 0009), đồng bộ tài liệu

- **Sinh viên yêu cầu:** TinMH (IT)
- **Công cụ / mô hình:** Claude Code, claude-sonnet-5-5 (có dùng subagent cho việc soạn tài liệu và rà soát chéo mã)
- **Mục tiêu:**
  1. Kiểm chứng nhánh `feat/f03-us10-us11-us12-syllabus-clo` bằng `./mvnw verify`: phát hiện `URF_UNREAD_FIELD` (SpotBugs) ở `CloIntegrationTest` (`pmOutOfScopeToken`, `lecturerToken`) và xung đột `logsAI/ai-usage-log.md` khi gộp `main`.
  2. Sửa SpotBugs bằng cách **viết test dùng hai token đó** (không tắt công cụ, không xóa field để qua mặt).
  3. Phát hiện endpoint ghi của `syllabi`/`clos`/`clo_pi_links` không kiểm `scope.programIds` của `PROGRAM_MANAGER` (trái ADR 0005 §3.2). Sinh viên chọn **phương án A**: suy phạm vi qua `program_courses` (ADR 0009, đề xuất, chờ GVHD/Khoa xác nhận).
  4. Gộp `main` vào nhánh, gộp tay log (đánh lại số phiên #17/#18), đồng bộ tài liệu F03/F05a và `LMS-UI/doc/API-CONTRACT.md`.
- **File AI sinh/sửa (chưa commit):**
  - Mã: `ScopeAuthorizationService` + `ScopeAuthorizationServiceImpl` (thêm `canAccessCourse/Syllabus/Clo/CloPiLink`); `SyllabusController`, `CloController`, `CloPiLinkController` (SpEL kiểm scope cho thao tác ghi).
  - Test: `CloIntegrationTest` (+6 ca scope: US-10/AC-4 ×3, US-11/AC-5, US-12/AC-6 ×2; fixture gán học phần vào CTĐT), `CourseScopeAuthorizationTest` (15 ca unit), `ApiTestFixtures.programCourse` + dọn `program_courses`.
  - Tài liệu: `doc/adr/0009-phan-quyen-pham-vi-de-cuong-clo.md`, `doc/plan/F03-hoc-phan-clo.md`, `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `doc/de-van-dap/f03-hoc-phan-clo.md`, `doc/sdd/02-component.md`, `doc/sdd/04-sequence.md`, `doc/srs/README.md`, `doc/test-plan.md`; repo UI: `doc/API-CONTRACT.md` (§6.2, §6.4.1).
- **Quyết định của AI cần sinh viên xác nhận:**
  - PM đọc/ghi: học phần chưa thuộc CTĐT nào thì **chỉ ADMIN ghi được** (hệ quả: ADMIN tạo học phần và gán vào CTĐT trước khi PM soạn đề cương).
  - Tài nguyên không tồn tại: PM nhận 403 (không phải 404), nhất quán `canAccessProgramVersion`.
  - Quyền ghi `courses`/`terms` vẫn `ADMIN`/`PROGRAM_MANAGER` không kiểm scope (ngoài phạm vi ADR 0009).
  - US-18/AC-2 (từ chối nhập điểm khi `SCORE_LOCKED`) **chờ F05b**; Issue #28 chưa đủ điều kiện đóng.
  - Quy tắc 6 plan F03 (không xóa CLO/liên kết đã được `outcomeMappings`/`student_results` tham chiếu) **chờ F06**.
- **Kiểm chứng đã làm:**
  - `./mvnw -B verify` trên worktree nhánh F03 + `main` gộp: 972 test, 0 lỗi, 0 skip, BUILD SUCCESS (gồm Spotless, SpotBugs, JaCoCo, CPD). Trước khi sửa: 929 test pass nhưng SpotBugs báo 2 lỗi.
  - Chạy trên MongoDB replica set `rs0` cổng 27018.
  - Công cụ agy (Antigravity) không dùng được trong phiên này (quota 429), nên không có ý kiến từ agy; phản biện do AI tự thực hiện và một subagent rà soát độc lập.
- **Lỗi AI tự phát hiện khi làm (để điền bảng B):**
  - Lượt chạy test đầu của `us11_ac5_cloWriteIsScoped` fail 400 thay vì 403 do `CloUpdateRequest` bắt buộc `code`; sửa dữ liệu test (không sửa mã).
  - Subagent rà soát độc lập phát hiện `canAccessCourse` cộng dồn quyền QA_OFFICER (ngành khác) thành quyền GHI; đã sửa (chỉ tính `PROGRAM_MANAGER`/`ADMIN`) và thêm test hồi quy. Các phát hiện còn lại chưa sửa vì cần quyết định thiết kế, đã ghi `doc/tech-debt.md` TD-27…TD-29 và ADR 0009 §4.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.
 PR nên ghi `Closes #21`, `Closes #22`, `Closes #23`; **không** ghi `Closes #28` (chờ F05b). Sinh viên IBS review.

---

## Phiên #20 — 2026-11-04: Tiếp nhận dữ liệu CTĐT Fintech và 2 đề cương chi tiết học phần thử nghiệm, đối chiếu yêu cầu và cập nhật tiến độ

- **Sinh viên yêu cầu:** TinMH (IT)
- **Công cụ / mô hình:** Antigravity, Gemini 3.8 Flash
- **Mục tiêu:**
  1. Rà soát cấu trúc nội dung của 3 tài liệu mới được chuyển vào `doc/`:
     - `doc/Biểu mẫu 09_CTĐT ngành FINTECH v2.md` (CTĐT ngành Công nghệ tài chính 2024, mã 7340205, 9 ELO, 27 PI, 132 tín chỉ, kế hoạch 8 học kỳ).
     - `doc/11. APCM220307 - TIN HỌC ỨNG DỤNG_0001.md` (Đề cương chi tiết học phần Tin học ứng dụng: 3 CLO, ánh xạ PI1.2, PI2.3, PI3.1, PI5.2, kế hoạch kiểm tra 4 bài thực hành + thi cuối kỳ).
     - `doc/47. ABDA433708 - ỨNG DỤNG PHÂN TÍCH DỮ LIỆU LỚN TRONG KINH DOANH_0001.md` (Đề cương chi tiết học phần Ứng dụng phân tích Big Data trong kinh doanh: 4 CLO, ánh xạ PI1.3, PI2.3, PI3.3, PI6.2, rubric thuyết trình & project nhóm).
  2. Đối chiếu với các yêu cầu và rủi ro trong tài liệu đồ án:
     - Thỏa mãn minh chứng gốc **MC01** (thêm CTĐT thứ 2) và **MC02** (đề cương chi tiết học phần thử nghiệm) trong `doc/BS.md`.
     - Giải quyết câu hỏi còn nợ **Q02** (đề cương chính thức) và **Q14** (ánh xạ CLO–PI đã duyệt) trong `doc/GiaiThich_CoSoDuLieu.md` §8.
     - Hạ cấp mức độ rủi ro **R1** (từ **Cao** xuống **Trung bình**) và tháo gỡ điểm nghẽn cho Cột mốc **K1** trong `doc/ke-hoach-xay-dung.md`.
     - Cung cấp dữ liệu thực tế cho các User Story thuộc F02 (`programs`, `program_versions`, `plos`, `pis`), F03 (`courses`, `program_courses`, `syllabi`, `clos`, `clo_pi_links`) và F04 (`assessments`, rubric).
  3. Cập nhật tiến độ vào `doc/cam-ket-san-pham-metric.md`, `doc/ke-hoach-xay-dung.md`, `doc/rubric-checklist.md`.
- **File AI sinh/sửa:**
  - Tài liệu: `doc/cam-ket-san-pham-metric.md`, `doc/ke-hoach-xay-dung.md`, `doc/rubric-checklist.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đọc và đối chiếu toàn bộ các trường dữ liệu, chuẩn đầu ra ELO/PI/CLO, trọng số đánh giá giữa 3 file dữ liệu gốc và schema CSDL MongoDB v0.5.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #21 — 2026-11-11: Chốt đặc tả nghiệp vụ mới (ADR 0013), cập nhật Schema MongoDB v0.6 (26 collections) và toàn bộ tài liệu + kế hoạch sửa đổi codebase

- **Sinh viên yêu cầu:** TinMH (IT)
- **Công cụ / mô hình:** Antigravity, Gemini 3.1 Pro
- **Mục tiêu:**
  1. Soạn bản đặc tả nghiệp vụ và toán học độc lập gửi GVHD xem xét (`doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md`) theo đúng 5 quyết định của sinh viên:
     - **Phương án R1 (Import CSV CTĐT & Đề cương kèm sẵn Trọng số $\sum = 100\%$ và Ngưỡng đạt):** Một vai trò Quản lý học vụ (`PROGRAM_MANAGER` / `ADMIN`) import tệp CSV CTĐT và Đề cương (bao gồm sẵn ngưỡng đạt `PassThreshold` của từng `CLO`, `PI`, `PLO`, trọng số đóng góp `CLO -> PI` với tổng mỗi PI = $100\%$, và trọng số đóng góp `PI -> PLO` với tổng mỗi PLO = $100\%$). Khi vừa Import, dữ liệu lưu ở trạng thái `UNVERIFIED` để hiển thị lên giao diện kiểm tra (nếu sai thì sửa tệp CSV rồi Import lại), bấm Lưu mới chuyển sang `VERIFIED`.
     - **Bảo mật đề thi:** Không lưu ngân hàng câu hỏi và không lưu nội dung đề thi (xoá 3 collections `question_banks`, `question_categories`, `questions` $\to$ từ 29 xuống 26 collections).
     - **Giảng viên tự khóa ma trận đề thi:** Bỏ luồng Tổ trưởng Bộ môn duyệt đề (`SUBMITTED / APPROVED / REJECTED`); giảng viên tự khóa/mở khóa (`DRAFT -> LOCKED -> SCORE_ENTERED`).
     - **Nhập điểm CLO trực tiếp qua tệp CSV mẫu sinh từ ma trận đề đã khóa (Vắng thi = `0` điểm):** Mỗi câu hỏi ánh xạ vào 1 hoặc nhiều CLO với điểm tối đa `maxScore` trực tiếp trên từng CLO (`outcomeMappings: [{ cloId, maxScore }]`); hệ thống sinh tệp CSV mẫu từ ma trận đề đã khóa để giảng viên nhập điểm (sinh viên vắng thi hoặc bỏ trống tính `0` điểm, hiển thị trên giao diện kiểm tra — nếu sai thì sửa CSV import lại — và bấm Lưu thẳng vào `scores`).
     - **Chỉ đo lường chuẩn đầu ra & Đồng nhất công thức tổng hợp $\sum (\text{Trọng số} \times \text{Mức đạt})$ ở cả 4 cấp độ:** Không đo điểm bài kiểm tra hay điểm tổng kết học phần (`COURSE`). Tính mức đạt xuyên suốt 4 cấp độ: (1) CLO trên từng bài kiểm tra ($CLO_{s,p,j} = Score_{s,p,j} / MaxScore_{p,j}$), (2) CLO toàn học phần ($Value(CLO_{s,j}) = \sum_{p} W_{p,j} \times CLO_{s,p,j}$ với $\sum_{p} W_{p,j} = 100\%$), (3) PI từ các CLO ($Value(PI_{s,m}) = \sum_{j} W_{CLO_j \to PI_m} \times Value(CLO_{s,j})$ với $\sum_{j} W_{CLO_j \to PI_m} = 100\%$), và (4) PLO từ các PI ($Value(PLO_{s,q}) = \sum_{m} W_{PI_m \to PLO_q} \times Value(PI_{s,m})$ với $\sum_{m} W_{PI_m \to PLO_q} = 100\%$), đối chiếu với ngưỡng đạt đã Import ở từng cấp.
  2. Cập nhật toàn bộ tài liệu kiến trúc, SRS, SDD, Test Plan, Feature Plans và dọn sạch các collections/fields không cần thiết trong `doc/database_import.js` (nâng lên v0.6 — 26 collections).
  3. Lập kế hoạch sửa đổi codebase (`src/main` và `src/test`) chi tiết theo 4 Phase trong `doc/ke-hoach-sua-doi-theo-nghiep-vu-moi.md`.
- **File AI sinh/sửa:**
  - Đặc tả & ADR: `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md`, `doc/adr/0013-import-ctdt-de-cuong-va-nhap-diem-clo-truc-tiep.md`, `doc/adr/0001-duyet-ma-tran-de-thi.md`, `doc/adr/0010-phan-quyen-de-cuong-theo-bo-mon-va-giang-vien.md`, `doc/adr/0011-pi-suy-ra-tu-clo.md`.
  - Schema & Giải thích CSDL (v0.6): `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/PLO_DB_UPDATE.md`.
  - Quy tắc & Quản lý dự án: `CLAUDE.md`, `.claude/rules/02-domain-invariants.md`, `doc/chot-feature-do-an.md`, `doc/cam-ket-san-pham-metric.md`, `doc/ke-hoach-xay-dung.md`, `doc/tom-tat-du-an-de-thao-luan.md`, `doc/tech-debt.md`.
  - SRS / SDD / Test Plan: `doc/srs/README.md`, `doc/sdd/02-component.md`, `doc/sdd/03-erd-collection.md`, `doc/sdd/04-sequence.md`, `doc/test-plan.md`.
  - Kế hoạch Feature & Refactoring: `doc/plan/README.md`, `doc/plan/F02-ctdt-plo-pi.md`, `doc/plan/F03-hoc-phan-clo.md`, `doc/plan/F04-bai-danh-gia.md`, `doc/plan/F05b-nhap-diem.md`, `doc/plan/F06-do-luong.md`, `doc/plan/F07-bao-cao-truy-vet.md`, `doc/ke-hoach-sua-doi-theo-nghiep-vu-moi.md`.
- **Kiểm chứng đã làm:**
  - Rà soát tính nhất quán giữa `$jsonSchema` trong `doc/database_import.js`, công thức toán học 4 cấp độ (`ASSESSMENT_CLO`, `CLO`, `PI`, `PLO` kèm chuẩn hóa mẫu số $\text{Evaluated}$, lấy lần học gần nhất `LATEST`, tách $N_{\text{section}}$ và $N_{\text{cohort}}$, `PassThreshold` bắt buộc) trong `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md`, và danh sách class/file thực tế `com.hcmute.lms.lmsapi` trong `doc/ke-hoach-sua-doi-theo-nghiep-vu-moi.md`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** commit `df0a673` trên nhánh `docs/v0.7-adr0014-obe-4-levels` (sẵn sàng mở PR vào `main`).

---

## Phiên #31 — 2026-11-13: Hoàn thiện F05b (Phase 3) — API xuất CSV mẫu và tự động nhận diện cột điểm từ header

- **Sinh viên yêu cầu:** TinMH (IT) & IBS
- **Công cụ / mô hình:** Antigravity, Gemini 3.1 Pro
- **Mục tiêu:**
  1. Xây dựng API xuất tệp CSV mẫu nhập điểm `GET /api/v1/assessments/{id}/scores/template-csv`:
     - Kiểm tra bài đánh giá ở trạng thái `LOCKED` hoặc `SCORE_ENTERED`, phạm vi lớp `SECTION` và đã có câu hỏi/ma trận `OutcomeMapping`.
     - Sinh tiêu đề cột dạng `MaSV,HoTen,<item.code> - <clo.code> (Max: <mapping.maxScore>)` kèm UTF-8 BOM (`\uFEFF`) để Excel trên Windows hiển thị đúng font tiếng Việt.
     - Tự động điền danh sách sinh viên `ENROLLED` trong lớp (mã sinh viên `studentRef`, họ và tên `fullName`) và để trống các ô điểm.
  2. Tích hợp cơ chế tự động nhận diện cột điểm (`autoDetectMapping`):
     - Khi người dùng tải tệp CSV mẫu lên `POST /sections/{sectionId}/assessments/{assessmentId}/import-batches` mà không gửi `columnMapping`, hệ thống tự động đối sánh header:
       - Cột sinh viên: nhận diện `MaSV`, `MSSV`, `studentRef`,...
       - Bỏ qua các cột thông tin sinh viên phụ như `HoTen`, `STT`,...
       - Cột điểm: trích xuất `item.code` và `clo.code` đối chiếu với ma trận bài đánh giá.
     - Tự động fallback về cấu hình lô trước nếu tệp không phải định dạng mẫu.
  3. Bổ sung trường `fullName` trong `Student.java` (đã có sẵn trong MongoDB validator schema).
  4. Viết integration test toàn diện:
     - `AssessmentIntegrationTest`: test xuất template CSV (LOCKED, DRAFT 422, SYLLABUS_TEMPLATE 422, 403 khác lớp).
     - `ImportBatchUploadIntegrationTest`: test tự động nhận diện header tệp mẫu và nhập điểm thành công khi `columnMapping = null`.
- **File AI sinh/sửa:**
  - Backend: `src/main/java/com/hcmute/lms/lmsapi/controller/AssessmentController.java`, `src/main/java/com/hcmute/lms/lmsapi/service/AssessmentService.java`, `src/main/java/com/hcmute/lms/lmsapi/service/impl/AssessmentServiceImpl.java`, `src/main/java/com/hcmute/lms/lmsapi/service/impl/ImportBatchServiceImpl.java`, `src/main/java/com/hcmute/lms/lmsapi/document/Student.java`, `src/main/java/com/hcmute/lms/lmsapi/dto/AssessmentScoreTemplate.java`.
  - Tests: `src/test/java/com/hcmute/lms/lmsapi/controller/AssessmentIntegrationTest.java`, `src/test/java/com/hcmute/lms/lmsapi/controller/ImportBatchUploadIntegrationTest.java`, `src/test/java/com/hcmute/lms/lmsapi/service/impl/ImportBatchServiceImplTest.java`.
  - Tài liệu: `doc/plan/F05b-nhap-diem.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `./mvnw test "-Dtest=AssessmentIntegrationTest"` pass 18/18 test (100%).
  - `./mvnw test "-Dtest=ImportBatchUploadIntegrationTest"` pass 18/18 test (100%).
  - `./mvnw test "-Dtest=*Import*,*Score*"` pass 79/79 test (100%).
  - `./mvnw spotless:apply` đạt BUILD SUCCESS trên toàn bộ 392 files.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** _sẵn sàng commit_

---

## Phiên #34 — 2026-11-15: Triển khai động cơ báo cáo phân tích đa chiều 5 chiều & xuất CSV ma trận (F07 / US-36, US-35)

- **Sinh viên yêu cầu:** TinMH (IT)
- **Công cụ / mô hình:** Antigravity (Gemini + Teamwork Multi-Agent)
- **Mục tiêu:**
  1. Xây dựng động cơ tổng hợp báo cáo phân tích đa chiều 2D (`GET /api/v1/reports/analytics`) và xuất CSV ma trận (`GET /api/v1/reports/analytics/export`) trên nền kiến trúc CSDL v0.7 hiện hữu (**0 thay đổi collection/schema MongoDB**, **0 dependency Maven mới**).
  2. Hỗ trợ trọn vẹn 5 chiều phân tích (`AnalyticsDimension`):
     - `TIME_TERM`: Xu hướng chuẩn đầu ra (`CLO`, `PI`, `PLO`) qua các học kỳ.
     - `COURSE_SECTIONS`: Đối sánh các lớp học phần song song của cùng môn học trên từng `CLO`.
     - `COHORT`: Đối sánh mức đạt `PLO` / `PI` giữa các khóa tuyển sinh (`K23`, `K24`, ...).
     - `ASSESSMENT_COMPONENT`: Phân rã mức đạt `CLO` theo loại bài đánh giá (`QUIZ`, `PRACTICAL`, `PROJECT`, `MIDTERM`, `FINAL`, `OTHER`) từ cấp `ASSESSMENT_CLO`.
     - `CURRICULUM_CLASSIFICATION`: Phân loại theo `PLO_CATEGORY` (`GENERAL`/`SPECIALIZED`/`UNSPECIFIED`), `COURSE_TYPE` (`COMPULSORY`/`ELECTIVE`), và `BLOOM_LEVEL` (`1..6`, chỉ gom nhóm, không biến đổi điểm số).
  3. Bảo đảm toàn bộ bất biến miền và bảo mật:
     - Chỉ đọc từ lượt tính `calculation_runs` có `status = SUCCESS`.
     - Đủ 10 chỉ số trên mỗi `MatrixMetricCell`, xử lý an toàn mẫu số bằng 0 (`evaluated == 0 -> passRate = null, mean = null`; `enrolled == 0 -> passRateOfEnrolled = null`).
     - Kiểm soát phạm vi fail-closed cho 4 vai trò (`ADMIN`, `QA`, `PROGRAM_MANAGER`, `LECTURER`), chặn IDOR qua `runId` và `sectionIds`.
     - Xuất CSV RFC 4180 kèm UTF-8 BOM (`\uFEFF`) và vô hiệu hóa CSV Formula Injection (CWE-1236).
  4. Khắc phục triệt để 5 cảnh báo SpotBugs và 7 khối trùng lặp PMD CPD phát hiện trước khi mở PR (ghi nhận tại `B29`), đồng thời cập nhật `doc/plan/F07-bao-cao-truy-vet.md`, `doc/sdd/02-component.md` và `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`.
- **File AI sinh/sửa:**
  - Backend: `src/main/java/com/hcmute/lms/lmsapi/controller/AnalyticsController.java`, `src/main/java/com/hcmute/lms/lmsapi/service/AnalyticsService.java`, `src/main/java/com/hcmute/lms/lmsapi/service/impl/AnalyticsServiceImpl.java`, `src/main/java/com/hcmute/lms/lmsapi/exporter/MatrixCsvExporter.java`, `src/main/java/com/hcmute/lms/lmsapi/dto/analytics/{AnalyticsMatrixResponse,AnalyticsQueryRequest,MatrixHeader,MatrixMetricCell}.java`, `src/main/java/com/hcmute/lms/lmsapi/enums/{AnalyticsDimension,CurriculumClassificationType}.java`.
  - Tests: `src/test/java/com/hcmute/lms/lmsapi/service/AnalyticsServiceImplTest.java`, `src/test/java/com/hcmute/lms/lmsapi/controller/AnalyticsControllerIntegrationTest.java`.
  - Tài liệu: `doc/plan/F07-bao-cao-truy-vet.md`, `doc/sdd/02-component.md`, `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `./mvnw -B -ntp test-compile spotbugs:check pmd:cpd-check spotless:check` đạt BUILD SUCCESS (`BugInstance size is 0`, `0 CPD duplications`, `421 files clean`).
  - Chạy bộ 74/74 unit & integration tests (`AnalyticsServiceImplTest` 31/31, `AnalyticsControllerIntegrationTest` 18/18, `ScopeAuthorizationServiceImplTest` 25/25) trên MongoDB thật đạt pass 100%.
  - Đo độ phủ dòng lệnh JaCoCo: `AnalyticsController` 100.0% (15/15), `MatrixCsvExporter` 96.9% (126/130), `AnalyticsServiceImpl` 88.3% (650/736) — vượt xa ngưỡng cổng CI 70%.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** nhánh `feat/f07-multi-dimensional-analytics` (PR #91: `e733fff`, `598de96`).


---

## Phiên #35 — 2026-11-15: Bổ sung 2 chiều phân tích (`COURSE_LECTURER`, `STUDENT`) & Khắc phục lỗi `$jsonSchema` CI trên PR #91

- **Sinh viên yêu cầu:** TinMH (IT)
- **Công cụ / mô hình:** Antigravity (Gemini + Teamwork Multi-Agent)
- **Mục tiêu:**
  1. Bổ sung 2 chiều phân tích mới vào `AnalyticsDimension` nâng tổng số lên **7 chiều**:
     - `COURSE_LECTURER`: Đánh giá hiệu quả giảng dạy học phần theo từng giảng viên (`courseId` × `lecturerId`/`lecturerIds`; Dòng = `CLO`, Cột = Giảng viên phụ trách lớp học phần, tổng hợp gia quyền các lớp của giảng viên đó).
     - `STUDENT`: Phân tích kết quả chuẩn đầu ra chi tiết của từng sinh viên (`studentId`/`studentIds`; Dòng = `CLO` hoặc `PI`/`PLO`, Cột = Sinh viên theo `studentRef`, đọc từ `student_results` với phân biệt `COMPUTED` và `insufficientData`).
  2. Bảo đảm phân quyền RBAC fail-closed: `LECTURER` chỉ được xem kết quả của chính mình ở `COURSE_LECTURER` và sinh viên thuộc lớp mình dạy ở `STUDENT` (chặn `403` ngoài phạm vi); hỗ trợ trọn vẹn xuất CSV (`GET /api/v1/reports/analytics/export`).
  3. Khắc phục triệt để lỗi CI trên PR #91 (ghi nhận tại `B30`): chuẩn hóa test fixture trong `AnalyticsControllerIntegrationTest` khớp 100% với `$jsonSchema` validator v0.7 (`syllabusId`, `calculation_runs.scope`/`lockKey`, `aggregate_results.scope`, `clos`) mà không sửa đổi schema CSDL.
- **File AI sinh/sửa:**
  - Backend: `src/main/java/com/hcmute/lms/lmsapi/enums/AnalyticsDimension.java`, `src/main/java/com/hcmute/lms/lmsapi/dto/analytics/AnalyticsQueryRequest.java`, `src/main/java/com/hcmute/lms/lmsapi/repository/EnrollmentRepository.java`, `src/main/java/com/hcmute/lms/lmsapi/service/impl/AnalyticsServiceImpl.java`.
  - Tests: `src/test/java/com/hcmute/lms/lmsapi/service/AnalyticsServiceImplTest.java`, `src/test/java/com/hcmute/lms/lmsapi/controller/AnalyticsControllerIntegrationTest.java`.
  - Tài liệu: `doc/plan/F07-bao-cao-truy-vet.md`, `doc/sdd/02-component.md`, `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `./mvnw -B -ntp spotless:check test-compile spotbugs:check pmd:cpd-check` đạt BUILD SUCCESS (`0 SpotBugs`, `0 CPD duplications`, `421 files clean`).
  - `AnalyticsServiceImplTest` đạt **39/39 PASS**; `AnalyticsControllerIntegrationTest` đạt **22/22 PASS** trên MongoDB có nạp `$jsonSchema` validator v0.7.
  - Độ phủ dòng lệnh JaCoCo: `AnalyticsController` **100%**, `MatrixCsvExporter` **98.46%**, `AnalyticsServiceImpl` **87.44%**.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** cập nhật trên nhánh `feat/f07-multi-dimensional-analytics` (PR #91).

---

## Phiên #36 — 2026-11-17: Lọc kết quả theo chuẩn/Đạt–Chưa đạt/sinh viên và kiểm tra độ bám sát đề thi

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`; chưa xác nhận là IBS hay IT)
- **Công cụ / mô hình:** Antigravity (Claude Sonnet)
- **Mục tiêu:** đáp ứng yêu cầu của giảng viên: (1) lọc đích danh PLO/PI/CLO và lọc Đạt/Chưa đạt; (2) lọc kết quả theo sinh viên; (3) hiển thị ngưỡng đạt cạnh kết quả; (4) kiểm tra bộ đề của lớp có bám sát CLO (kèm Bloom, tỷ trọng, liên kết PI/PLO).
- **File AI sinh/sửa:**
  - `dto/analytics/AnalyticsQueryRequest.java` (+`subjectIds`, `passed`), `dto/analytics/MatrixHeader.java` (+`passThreshold`), `service/impl/AnalyticsServiceImpl.java` (`applyResultFilters`, ngưỡng đạt ở header).
  - `CalculationController`/`CalculationService`/`CalculationServiceImpl`: `student-results` thêm lọc `studentId`, `subjectId`, `passed`.
  - Mới: `SectionAlignmentController` (`GET /api/v1/sections/{sectionId}/assessment-alignment`), `AssessmentAlignmentService(+Impl)`, `AssessmentAlignmentResponse`.
  - Test mới: `AnalyticsResultFilterTest`, `AssessmentAlignmentServiceImplTest`.
- **Lưu ý:** cảnh báo `BLOOM_BELOW_CLO` (mức Bloom cao nhất của câu hỏi < mức Bloom của CLO) là quy tắc đề xuất, chưa được GVHD xác nhận; Bloom chỉ để thống kê, không quy đổi ra điểm.
- **Kiểm chứng đã làm:** `AnalyticsResultFilterTest`, `AssessmentAlignmentServiceImplTest`, `AnalyticsServiceImplTest` chạy qua (sau `clean`). Chưa chạy toàn bộ test suite và chưa có integration test cho endpoint mới.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #37 — 2026-11-17: Phân trang danh sách đo lường và báo cáo

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Công cụ / mô hình:** Antigravity (Claude Sonnet)
- **Mục tiêu:** các API danh sách trả mảng thô khiến giao diện bị dài; chuyển sang `PageResponse` chuẩn của hệ thống (`page` từ 0, `size` 1–100, mặc định 20).
- **File AI sinh/sửa:** `dto/PageResponse.java` (+`slice`), `CalculationController`/`CalculationService`/`CalculationServiceImpl` (`GET /calculation-runs`, `/{id}/student-results`, `/{id}/aggregate-results`), `ReportController`/`ReportService`/`ReportServiceImpl` (`GET /reports`), test `PageResponseSliceTest`, cập nhật `CalculationAndReportIntegrationTest`.
- **Thay đổi phá vỡ tương thích:** 4 endpoint trên đổi từ mảng `[...]` sang `{content, page, size, totalElements, totalPages, last}`. Repo `LMS-UI` phải đổi theo (chưa sửa).
- **Kiểm chứng đã làm:** `PageResponseSliceTest` 6/6, `CalculationAndReportIntegrationTest` 1/1, `AnalyticsResultFilterTest` 7/7, `AssessmentAlignmentServiceImplTest` 5/5 đạt; `spotless:apply` đã chạy. Chưa chạy toàn bộ test suite.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #38 — 2026-11-17: Cập nhật doc/ban-cam-ket-buoc-3-metric.md

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Công cụ / mô hình:** Antigravity (Gemini)
- **Mục tiêu:** bổ sung các chức năng mới hoàn thiện (kiểm tra độ bám sát đề thi theo lớp học phần, lọc kết quả đo lường theo chuẩn/đạt-chưa đạt/sinh viên, kèm `passThreshold`, và phân trang chuẩn `PageResponse` cho danh sách đo lường/báo cáo) vào `doc/ban-cam-ket-buoc-3-metric.md`.
- **File AI sinh/sửa:** `doc/ban-cam-ket-buoc-3-metric.md`.
- **Kiểm chứng đã làm:** đối chiếu trực tiếp nội dung mô tả với các endpoint và DTO vừa triển khai ở Phiên #36 và #37 (`SectionAlignmentController`, `AnalyticsQueryRequest`, `MatrixHeader`, `CalculationController`, `ReportController`).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #39 — 2026-11-18: Bắt buộc đổi mật khẩu lần đầu cho tài khoản Admin tạo (API)

- **Sinh viên yêu cầu:** TinMH (theo `git config user.name`)
- **Công cụ / mô hình:** Claude Code, Claude Sonnet 5.5
- **Mục tiêu:** tài khoản Admin tạo (thủ công hoặc import CSV) đang dùng mật khẩu Admin biết; bắt người dùng tự đổi ở lần đăng nhập đầu. Thứ tự làm đã thống nhất với sinh viên: đổi mật khẩu lần đầu → trang profile → xlsx → OAuth2.
- **Nhánh:** `feat/force-password-change`.
- **File AI sinh/sửa:** `document/User` (+`mustChangePassword`), `dto/UserPrincipal`, `dto/UserProfileResponse`, `dto/ChangePasswordRequest` (mới), `service/AuthService` + `AuthServiceImpl` (`changePassword`, tách `issueLoginResponse`), `controller/AuthController` (`POST /auth/change-password`), `filter/MustChangePasswordFilter` (mới, chặn API khác bằng 403), `config/SecurityConfig` (đăng ký filter), `service/impl/UserServiceImpl` (tạo user/import CSV bật cờ), `doc/database_import.js` (thêm `mustChangePassword: BOOL` vào validator `users`). Test mới: `AuthServiceChangePasswordTest` (3), `MustChangePasswordFilterTest` (5).
- **Quyết định thiết kế cần sinh viên nắm:** (1) chặn ở server bằng filter, không chỉ cờ ở UI, vì gọi thẳng API bằng token vẫn lách được cờ UI; (2) đổi mật khẩu tăng `tokenVersion` rồi cấp token mới, nên token cũ mất hiệu lực nhưng người dùng không bị đăng xuất; (3) sai mật khẩu hiện tại trả 422, không trả 401, để interceptor UI không tự đăng xuất; (4) tài khoản cũ không có trường → `false`, không cần migration; `InitialAdminSeeder`/`DemoDataSeeder` không bật cờ.
- **Kiểm chứng đã làm:** `./mvnw compile` và `test-compile` qua; `spotless:apply` đã chạy; `AuthServiceChangePasswordTest` 3/3, `MustChangePasswordFilterTest` 5/5, `TimingAttackDefenseTest` 5/5, `AuthSessionServiceImplTest` 9/9 đạt. **Chưa chạy** các integration test (`AuthIntegrationTest`, `UserIntegrationTest`...) vì Docker không chạy và cổng 27018 không có MongoDB; **chưa có integration test** cho `/auth/change-password`. Chưa chạy toàn bộ test suite.
- **Lỗi/ảo giác AI tự phát hiện:** lần đầu thêm `ErrorCode.PASSWORD_CHANGE_REQUIRED`; `ErrorCodeAndResponseChallengerTest` khẳng định đúng 7 mã lỗi theo hợp đồng nên đã **hoàn tác**, filter dùng `ErrorCode.FORBIDDEN` kèm thông điệp riêng. Nguyên nhân: không kiểm tra test ràng buộc enum trước khi thêm mã. Commit sửa: cùng commit `feat(auth)` của nhánh `feat/force-password-change`.
- **Việc còn lại:** viết integration test (cần MongoDB replica set), nhắc nhở đóng gói tài liệu sơ đồ nếu có sequence đăng nhập.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** một commit `feat(auth): require password change on first login` trên nhánh `feat/force-password-change` (xem `git log`; chưa mở PR).

---

## Phiên #40 — 2026-11-18: Trang Tài khoản của tôi — API tự sửa họ tên

- **Sinh viên yêu cầu:** TinMH (theo `git config user.name`)
- **Công cụ / mô hình:** Claude Code, Claude Sonnet 5.5
- **Mục tiêu:** bước 2 trong thứ tự đã thống nhất (đổi mật khẩu lần đầu → trang profile → xlsx → OAuth2). Trang profile cần tự sửa hồ sơ.
- **Nhánh:** `feat/profile-page`, tách từ `feat/force-password-change` (cần commit của Phiên #39).
- **File AI sinh/sửa:** `dto/UpdateProfileRequest` (mới), `service/AuthService` + `AuthServiceImpl` (`updateProfile`), `controller/AuthController` (`PUT /auth/me`), `filter/MustChangePasswordFilter` (`/me` chỉ cho GET khi còn cờ). Test mới `AuthServiceUpdateProfileTest` (2); sửa `MustChangePasswordFilterTest` (nay 6 ca, vì hành vi `/me` đổi: trước đó POST `/me` được cho qua).
- **Quyết định thiết kế cần sinh viên nắm:** (1) chỉ cho sửa **họ tên**; email dùng để định danh/liên kết tài khoản (sẽ quan trọng khi làm OAuth2), vai trò/khoa/trạng thái do Admin quản lý; muốn cho sửa email phải cân nhắc lại cùng OAuth2. (2) Không đổi `tokenVersion` khi sửa họ tên. (3) Tài khoản còn cờ đổi mật khẩu không sửa được hồ sơ.
- **Kiểm chứng đã làm:** `spotless:apply` đã chạy; `AuthServiceUpdateProfileTest` 2/2, `AuthServiceChangePasswordTest` 3/3, `MustChangePasswordFilterTest` 6/6, `TimingAttackDefenseTest` 5/5, `AuthSessionServiceImplTest` 9/9 đạt. Vẫn **chưa chạy integration test** (không có MongoDB test) và **chưa có integration test** cho `PUT /auth/me`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** một commit `feat(profile): let users edit their full name` trên nhánh `feat/profile-page` (xem `git log`; chưa mở PR).
## Phiên #41 — 2026-11-18: Nhập tệp Excel `.xlsx` cho mọi chức năng nhập (ADR 0015, TD-32)

- **Sinh viên yêu cầu:** TinMH (theo `git config user.name`)
- **Công cụ / mô hình:** Claude Code, Claude Sonnet 5.5
- **Mục tiêu:** bước 3 trong thứ tự đã thống nhất. Sinh viên chọn qua câu hỏi: nhận `.xlsx` ở **tất cả** chỗ nhập; dùng **Apache POI poi-ooxml 6.0.0**; màn nhập điểm lấy tên cột qua **endpoint của API**; tệp mẫu có **thêm bản `.xlsx`**.
- **Nhánh:** `feat/xlsx-import` (tách từ `main`).
- **Dependency mới:** `org.apache.poi:poi-ooxml:6.0.0` (Apache-2.0), kéo theo 12 jar (poi, poi-ooxml-lite, xmlbeans, commons-compress/-io/-lang3/-codec/-math3/-collections4, log4j-api, curvesapi, SparseBitSet). Phương án khác (FastExcel Reader, viết bộ đọc riêng, đọc ở trình duyệt) và lý do loại ở `doc/adr/0015-nhap-tep-excel-xlsx.md`. Đã chạy `dependency:tree`, phiên bản log4j-api khớp bản Spring Boot quản lý (2.25.5).
- **Thiết kế cần sinh viên nắm:** `.xlsx` được đổi sang CSV UTF-8 rồi đi qua đúng các bộ đọc CSV sẵn có (`XlsxCsvConverter`, `ImportFiles`), nên 9 chức năng nhập không phải viết lại bộ đọc và hai định dạng luôn cùng quy tắc. Dòng thứ n của Excel là dòng thứ n của CSV (dòng trống giữ chỗ) để số dòng trong báo lỗi khớp. Ô công thức lấy giá trị đã tính, không thực thi công thức. Tệp gốc `.xlsx` của nhập điểm được lưu nguyên trạng (`<batchId>.xlsx`), checksum tính trên tệp gốc.
- **File AI sinh/sửa:** mới `util/XlsxCsvConverter`, `util/ImportFiles`, `util/ImportTemplateResponses`, `dto/ImportFilePreviewResponse`, `doc/adr/0015-nhap-tep-excel-xlsx.md`; sửa `pom.xml`, `CsvTextParser`, `CourseServiceImpl`, `EnrollmentController`, `ImportBatchController` (+`POST .../import-batches/preview`), `ImportBatchService(Impl)`, `ImportFileStorage` + `LocalImportFileStorage` (`save` nhận thêm đuôi), 9 controller có tải mẫu (thêm `?format=xlsx`), `ImportSourceSystem` (javadoc), `doc/tech-debt.md` (TD-32), `doc/adr/0013` (ghi chú). Test mới: `XlsxCsvConverterTest` (15), `ImportTemplateResponsesTest` (3), `CsvTextParserXlsxTest` (4), thêm ca vào `ImportBatchServiceImplTest` (+5), `LocalImportFileStorageTest` (+1), `CourseServiceImplTest` (+2, đổi 1 ca cũ dùng `.xlsx` giả sang `.pdf`).
- **Kiểm chứng đã làm:** `spotless:check` đạt; chạy 77 lớp test không dùng `@SpringBootTest`: 703 test, 0 lỗi logic, 206 lỗi đều là lớp cần khởi tạo Spring context/MongoDB (không có MongoDB test ở máy này, Docker không chạy). **Chưa chạy** các integration test (kể cả `ImportBatchUploadIntegrationTest`, `CourseIntegrationTest`), nên **chưa có bằng chứng chạy thật** cho luồng upload `.xlsx` qua HTTP. Chưa thử tệp `.xlsx` thật do Excel/WPS tạo, chỉ tệp do POI tạo trong test.
- **Lỗi/ảo giác AI tự phát hiện:** (1) lần đầu thông báo lỗi "Nguồn EXCEL cần tệp có đuôi .xlsx" không chứa chữ "Excel" mà `ImportBatchUploadIntegrationTest` (đang kỳ vọng `containsString("Excel")`) kiểm tra — phát hiện khi đọc lại các test cũ, chưa phải khi chạy; đã đổi thông báo, không sửa test. (2) Nhiều lần viết sai ký tự thoát (`\n`, `\|`) khi sinh mã bằng script, bị trình biên dịch/`spotless` báo ngay; đã sửa tay.
- **Rủi ro còn lại:** POI nạp cả tệp vào bộ nhớ (giới hạn 20.000 dòng, 200 cột, giới hạn upload Spring); ô phần trăm/ngày lấy đúng như hiển thị; chỉ đọc trang tính đầu tiên.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** một commit `feat(import): accept .xlsx files in every import` trên nhánh `feat/xlsx-import`, PR vào `main` (xem `git log`).


---

## Phiên #42 — 2026-11-18: Đăng nhập bằng Google (ADR 0016)

- **Sinh viên yêu cầu:** TinMH (theo `git config user.name`)
- **Công cụ / mô hình:** Claude Code, Claude Sonnet 5.5
- **Mục tiêu:** bước 4 trong thứ tự đã thống nhất (đổi mật khẩu lần đầu → profile → xlsx → OAuth2). Sinh viên chọn qua câu hỏi: **chỉ khớp email có sẵn** (không tự tạo tài khoản); **giữ cờ `mustChangePassword`**; luồng **UI lấy ID token, API xác minh**.
- **Nhánh:** `feat/google-login` (từ `main`).
- **Không thêm dependency:** dùng `NimbusJwtDecoder` đã có trong `spring-boot-starter-oauth2-resource-server` để kiểm tra ID token bằng JWKS của Google. Không cần client secret.
- **Thiết kế cần sinh viên nắm:** `POST /api/v1/auth/google {idToken}` (công khai) → `GoogleIdTokenVerifierImpl` kiểm tra chữ ký RS256, hạn, `iss` (`https://accounts.google.com` hoặc `accounts.google.com`), `aud` = `GOOGLE_CLIENT_ID`, có `email` và `email_verified` → `AuthServiceImpl.loginWithGoogle` chuẩn hóa email, tìm user, từ chối nếu không có/bị khóa, ghi audit `LOGIN`, cấp JWT hệ thống bằng chính `issueLoginResponse` của đăng nhập mật khẩu. `GOOGLE_CLIENT_ID` rỗng = tắt (422 "chưa được cấu hình"). Verifier là interface nên service kiểm thử không gọi Google.
- **File AI sinh/sửa:** mới `service/GoogleIdTokenVerifier`, `service/impl/GoogleIdTokenVerifierImpl`, `dto/GoogleLoginRequest`, `doc/adr/0016-dang-nhap-google.md`; sửa `AuthService`, `AuthServiceImpl`, `AuthController`, `SecurityConfig` (permitAll cho `/auth/google` ở cả filter chain và bộ giải quyết Bearer), `application.properties(.example)`, `deploy/staging/{docker-compose.yml,.env.example}`, `doc/deploy/staging.md`. Test mới: `GoogleIdTokenVerifierImplTest` (11, token ký bằng khóa RSA sinh trong test), `AuthServiceGoogleLoginTest` (6).
- **Kiểm chứng đã làm:** `spotless:check` đạt; chạy 77 lớp test không dùng `@SpringBootTest`: 731 test, 0 lỗi logic, 206 lỗi đều là lớp cần Spring context/MongoDB (giống trước). **Chưa chạy** integration test nên chưa kiểm chứng bean `GoogleIdTokenVerifierImpl` khởi tạo được trong context thật và `permitAll` của `/auth/google` qua HTTP. **Chưa thử với ID token thật của Google** (chưa có OAuth client ID; không có mạng/credential để thử).
- **Rủi ro còn lại:** (1) Người chỉ đăng nhập Google vẫn phải biết mật khẩu ban đầu để qua bước đổi mật khẩu lần đầu (quyết định 4 của ADR). (2) Email trong hệ thống phải trùng email Google. (3) API cần ra Internet để lấy khóa công khai của Google.
- **Lỗi/ảo giác AI tự phát hiện:** lúc đầu dùng `jwt.getIssuer()` (kiểu URL) để so `iss`; Google có khi gửi `accounts.google.com` (không phải URL hợp lệ) nên đổi sang `getClaimAsString("iss")` và thêm test cho dạng này. Phát hiện khi đọc lại đặc tả `iss`, trước khi chạy test.
- **Lỗi CI sau khi mở PR #99:** SpotBugs (job Lint và Test) báo "Possible null pointer dereference" ở bộ kiểm tra `aud`; đọc lại thấy cả bộ kiểm tra `iss` cũng có lỗi thật: `List.of(...).contains(null)` ném NullPointerException nên token thiếu `iss`/`aud` sẽ thành lỗi 500 thay vì 401. Đã sửa (kiểm tra null trước) và thêm test `missingIssuerOrAudience`. Nguyên nhân: không chạy `spotbugs:check` cục bộ trước khi mở PR (chỉ chạy `spotless:check` và test). Từ nay chạy đúng lệnh lint của CI (`test-compile spotless:check spotbugs:check pmd:cpd-check`).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** một commit `feat(auth): add Google sign-in with ID token` trên nhánh `feat/google-login`, PR vào `main` (xem `git log`).

---

## Phiên #43 — 2026-11-24: Bỏ cột trạng thái khi import Khoa và Người dùng, mặc định luôn hoạt động

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** loại bỏ cột trạng thái khỏi template và luồng import Khoa (`isActive`) và Người dùng (`status`), luôn khởi tạo bản ghi import ở trạng thái hoạt động (`isActive = true` cho Khoa, `UserStatus.ACTIVE` cho Người dùng); bỏ qua cột trạng thái nếu tệp cũ vẫn còn truyền.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/FacultyServiceImpl.java` (`generateTemplateCsv`, `importFaculties`)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/UserServiceImpl.java` (`generateTemplateCsv`, `importUsers`)
  - `src/test/java/com/hcmute/lms/lmsapi/controller/AdminAndFacultyCsvImportIntegrationTest.java`
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/UserServiceImplTest.java`
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/FacultyServiceImplTest.java` (mới)
  - `doc/data/faculties_hcmute.csv`, `doc/data/lecturers_fe.csv`, `doc/data/lecturers_fit.csv`, `doc/data/lecturers_hcmute.csv`
  - `doc/ban-cam-ket-buoc-3-metric.md`
  - `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=FacultyServiceImplTest,UserServiceImplTest"`: `BUILD SUCCESS`, 0 lỗi Spotless / SpotBugs / PMD-CPD, 22/22 unit test đạt (`FacultyServiceImplTest` 4/4, `UserServiceImplTest` 18/18).
  - `.\mvnw.cmd test "-Dtest=AdminAndFacultyCsvImportIntegrationTest"`: `BUILD SUCCESS`, 3/3 integration test đạt trên MongoDB replica set (`localhost:27018`).
- **Lỗi/ảo giác AI tự phát hiện:** (1) Ban đầu viết `template.filename()` trong test mới thay vì `template.fileName()` của record `AssessmentScoreTemplate`, bị `testCompile` báo lỗi và đã sửa ngay. (2) PMD-CPD báo trùng lặp 11–12 dòng giữa các test case import mới; đã tách helper `importValidFaculties` và `importValidUsers` để đạt 0 lỗi CPD.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** nhánh `feat/import-default-active-and-xlsx-data` (PR vào `main`, xem `git log`; lưu ý kiểm tra và đồng bộ hiển thị danh sách cột import trên repo `LMS-UI` nếu có).

---

## Phiên #44 — 2026-11-24: Bổ sung 12 tệp dữ liệu mẫu Excel (.xlsx) trong `doc/data/`

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** tạo 12 tệp `.xlsx` trong `doc/data/` có nội dung giống hệt 12 tệp `.csv` hiện có để phục vụ kiểm thử chức năng import bằng Excel (`.xlsx`), đồng thời thêm test tự động đối chiếu 12 cặp `.csv`/`.xlsx`.
- **File AI sinh/sửa:**
  - Tạo mới 12 tệp trong `doc/data/`: `courses_cntt.xlsx`, `courses_fintech.xlsx`, `enrollments_fintech_2026_hk1.xlsx`, `faculties_hcmute.xlsx`, `lecturers_fe.xlsx`, `lecturers_fit.xlsx`, `lecturers_hcmute.xlsx`, `program_courses_fintech.xlsx`, `program_version_fintech.xlsx`, `sections_fintech_2026_hk1.xlsx`, `syllabus_abda433708.xlsx`, `syllabus_apcm220307.xlsx` (sinh trực tiếp qua `XlsxCsvConverter.fromCsv` từ 12 tệp `.csv` tương ứng)
  - Sửa `src/test/java/com/hcmute/lms/lmsapi/util/XlsxCsvConverterTest.java` (thêm test `docDataXlsxMatchesCsvFiles`)
  - Cập nhật `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=XlsxCsvConverterTest,CsvUtilsTest"`: `BUILD SUCCESS`, 0 lỗi Spotless / SpotBugs / PMD-CPD, 23/23 test đạt (`CsvUtilsTest` 7/7, `XlsxCsvConverterTest` 16/16, gồm `docDataXlsxMatchesCsvFiles` đối chiếu toàn bộ 12 cặp `.csv`–`.xlsx`).
- **Lỗi/ảo giác AI tự phát hiện:** (1) Dùng nhầm `existsDirectory()` / `existsRegularFile()` thay vì `isDirectory()` / `isRegularFile()` của AssertJ `AbstractPathAssert`, được `testCompile` phát hiện và sửa ngay. (2) SpotBugs báo 2 cảnh báo `NP_NULL_ON_SOME_PATH_FROM_RETURN_VALUE` cho `Path.getFileName().toString()`; đã đổi sang `String.valueOf(path.getFileName())` để đạt 0 bug SpotBugs.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** nhánh `feat/import-default-active-and-xlsx-data` (PR vào `main`, xem `git log`).

---

## Phiên #45 — 2026-11-24: Bổ sung endpoint `GET /api/v1/sections/lecturers` tra cứu giảng viên mở lớp học phần

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** thay thế endpoint cũ `GET /api/v1/departments/lecturers` (đã xóa khi bỏ `DEPARTMENT_HEAD` theo ADR 0014) bằng `GET /api/v1/sections/lecturers` (tùy chọn `?facultyId=...`) để `ADMIN` và `PROGRAM_MANAGER` lấy danh sách giảng viên đang hoạt động (`Role.LECTURER`, `UserStatus.ACTIVE`) khi tạo/sửa lớp học phần mà vẫn giữ `/api/v1/users/**` độc quyền cho `ADMIN`.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/service/SectionService.java` (`getActiveLecturers`)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/SectionServiceImpl.java` (`getActiveLecturers`, lọc theo `facultyId`, sắp xếp theo `fullName`/`username`)
  - `src/main/java/com/hcmute/lms/lmsapi/controller/SectionController.java` (`GET /api/v1/sections/lecturers`)
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/SectionServiceImplTest.java`
  - `src/test/java/com/hcmute/lms/lmsapi/controller/SectionIntegrationTest.java`
  - `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=SectionServiceImplTest,SectionIntegrationTest"`: `BUILD SUCCESS`, 0 lỗi Spotless / SpotBugs / PMD-CPD, 28/28 test đạt (`SectionIntegrationTest` 15/15 trên MongoDB replica set `localhost:27018`, `SectionServiceImplTest` 13/13).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** nhánh `feat/section-active-lecturers-endpoint` (PR vào `main`, xem `git log`; lưu ý đổi URL trong `LMS-UI` `list-sections.component.ts` từ `/api/v1/departments/lecturers` sang `/api/v1/sections/lecturers`).

---

## Phiên #46 — 2026-11-25: Bổ sung danh sách tóm tắt giảng viên (`lecturers`) trong `SectionResponse`

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** trả kèm danh sách tóm tắt `lecturers: [{ id, username, fullName }]` trong `SectionResponse` bằng 1 truy vấn batch `userRepository.findAllById(...)`, giúp mọi vai trò xem danh sách lớp học phần hiển thị được tên giảng viên (kể cả giảng viên đã bị `LOCKED` ở học kỳ cũ) mà không cần gọi thêm `/api/v1/users` (giữ `GET /api/v1/users` độc quyền `ADMIN`) hay mở `/api/v1/sections/lecturers` cho toàn trường.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/dto/SectionResponse.java` (thêm `lecturers` và `LecturerSummary`)
  - `src/main/java/com/hcmute/lms/lmsapi/mapper/SectionMapper.java`, `mapper/impl/SectionMapperImpl.java` (nạp `LecturerSummary` theo đúng thứ tự `lecturerIds`)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/SectionServiceImpl.java` (`loadLecturersById` batch + tái sử dụng map ở `createSection` / `updateLecturers`)
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/SectionServiceImplTest.java`
  - `src/test/java/com/hcmute/lms/lmsapi/controller/SectionIntegrationTest.java`
  - `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=SectionServiceImplTest,SectionIntegrationTest"`: `BUILD SUCCESS`, 0 lỗi Spotless / SpotBugs / PMD-CPD, 30/30 test đạt (`SectionIntegrationTest` 16/16 trên MongoDB replica set `localhost:27018`, `SectionServiceImplTest` 14/14).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (lưu ý cập nhật `LMS-UI` đọc `section.lecturers` để hiện tên giảng viên và chỉ gọi `/api/v1/sections/lecturers` khi user có vai trò `ADMIN` hoặc `PROGRAM_MANAGER`).

---

## Phiên #47 — 2026-11-25: Bổ sung import sinh viên cho ADMIN và chặn tự tạo sinh viên khi ghi danh

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** bổ sung chức năng import danh sách sinh viên hàng loạt (`CSV` và `.xlsx`) cho vai trò `ADMIN` (`GET /api/v1/students/import-template`, `POST /api/v1/students/import`), đồng thời cập nhật nghiệp vụ import ghi danh (`POST /api/v1/sections/{sectionId}/enrollments/import` và `POST /api/v1/enrollments/import`) để báo lỗi và từ chối ghi danh khi `studentCode` chưa tồn tại trong hệ thống thay vì tự động tạo mới `Student`.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/repository/StudentRepository.java` (thêm `existsByStudentCode`, `findByStudentCode`)
  - `src/main/java/com/hcmute/lms/lmsapi/service/StudentService.java`, `src/main/java/com/hcmute/lms/lmsapi/service/impl/StudentServiceImpl.java` (mẫu `studentCode,fullName,cohort`, mặc định `StudentStatus.ACTIVE`, kiểm tra từng dòng best-effort và ghi `audit_logs`)
  - `src/main/java/com/hcmute/lms/lmsapi/controller/StudentController.java` (`@PreAuthorize("hasRole('ADMIN')")`)
  - `src/main/java/com/hcmute/lms/lmsapi/service/EnrollmentService.java`, `src/main/java/com/hcmute/lms/lmsapi/service/impl/EnrollmentServiceImpl.java` (báo lỗi theo dòng nếu `studentCode` chưa có trong `students`, không tự tạo `Student`)
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/StudentServiceImplTest.java`, `src/test/java/com/hcmute/lms/lmsapi/controller/StudentImportIntegrationTest.java`
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/EnrollmentServiceImplTest.java`, `src/test/java/com/hcmute/lms/lmsapi/controller/EnrollmentImportIntegrationTest.java`
  - `doc/ban-cam-ket-buoc-3-metric.md`, `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=StudentServiceImplTest,StudentImportIntegrationTest,EnrollmentServiceImplTest,EnrollmentImportIntegrationTest,EnrollmentCsvParserTest,XlsxCsvConverterTest"`: `BUILD SUCCESS`, 0 lỗi Spotless / SpotBugs / PMD-CPD, 61/61 test đạt (`EnrollmentImportIntegrationTest` 13/13 và `StudentImportIntegrationTest` 4/4 chạy trên MongoDB replica set `localhost:27018`; `EnrollmentServiceImplTest` 12/12; `StudentServiceImplTest` 5/5; `EnrollmentCsvParserTest` 11/11; `XlsxCsvConverterTest` 16/16).
- **Lỗi/ảo giác AI tự phát hiện:** trong lượt `testCompile` đầu tiên dùng nhầm getter `getRowNumber()`/`getStudentCode()` thay vì `getRow()`/`getKey()` của `CsvImportResultResponse.RowError`; đã sửa lại và chạy vượt qua toàn bộ kiểm tra.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (lưu ý cập nhật `LMS-UI` để bổ sung màn hình/nút import sinh viên cho `ADMIN` gọi `/api/v1/students/import` và cập nhật thông báo hướng dẫn khi import ghi danh báo lỗi mã sinh viên chưa tồn tại).

---

## Phiên #48 — 2026-11-25: Bổ sung cập nhật trạng thái sinh viên hàng loạt (JSON + CSV/XLSX Import) và chặn ghi danh sinh viên khác `ACTIVE`

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** bổ sung API cho `ADMIN` tra cứu danh sách sinh viên có lọc/phân trang, đổi trạng thái đơn lẻ hoặc nhiều sinh viên cùng lúc (`JSON` API + import `.csv`/`.xlsx` với cột `studentCode,status`), đồng thời chặn ghi danh (import 1 lớp, import nhiều lớp và ghi danh lại từ `WITHDRAWN`) khi sinh viên không ở trạng thái `ACTIVE`.
- **File AI sinh/sửa:**
  - DTO mới: `StudentResponse.java`, `StudentStatusUpdateRequest.java`, `StudentBatchStatusUpdateRequest.java`, `StudentBatchStatusUpdateResponse.java`
  - Repository: `StudentRepositoryCustom.java`, `StudentRepositoryCustomImpl.java`, `StudentRepository.java`
  - Service & Controller: `StudentService.java`, `StudentServiceImpl.java`, `StudentController.java` (`GET /api/v1/students`, `PUT /api/v1/students/{id}/status`, `PUT /api/v1/students/status`, `GET /api/v1/students/status-import-template`, `POST /api/v1/students/status-import`)
  - Chặn ghi danh: `EnrollmentServiceImpl.java` (`validateRows`, `importEnrollmentsBulk`, `updateStatus`)
  - Tests & Docs: `StudentServiceImplTest.java`, `StudentImportIntegrationTest.java`, `EnrollmentServiceImplTest.java`, `EnrollmentImportIntegrationTest.java`, `doc/ban-cam-ket-buoc-3-metric.md`, `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=StudentServiceImplTest,StudentImportIntegrationTest,EnrollmentServiceImplTest,EnrollmentImportIntegrationTest,EnrollmentCsvParserTest,XlsxCsvConverterTest"`: `BUILD SUCCESS`, 0 lỗi Spotless / SpotBugs / PMD-CPD, 70/70 test đạt (`EnrollmentImportIntegrationTest` 14/14 và `StudentImportIntegrationTest` 7/7 trên MongoDB replica set `localhost:27018`; `EnrollmentServiceImplTest` 13/13; `StudentServiceImplTest` 9/9; `EnrollmentCsvParserTest` 11/11; `XlsxCsvConverterTest` 16/16).
- **Lỗi/ảo giác AI tự phát hiện:** trong test tích hợp `EnrollmentImportIntegrationTest.nonActiveStudentsAreRejectedFromEnrollment`, ban đầu assert `$.code == "STUDENT_NOT_ACTIVE"` trong khi `GlobalExceptionHandler` chuẩn hóa mã JSON cho `BusinessRuleViolationException` là `BUSINESS_RULE_VIOLATION` kèm chi tiết trong `message`; đã sửa lại assertion kiểm tra `BUSINESS_RULE_VIOLATION` + `message` chứa `DROPPED_OUT` và chạy lại đạt 70/70.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (lưu ý cập nhật `LMS-UI` màn hình quản lý sinh viên cho `ADMIN`: bảng lọc/chọn nhiều sinh viên gọi `GET /api/v1/students`, `PUT /api/v1/students/status`, và tải/import file trạng thái qua `/api/v1/students/status-import`).

---

## Phiên #49 — 2026-11-25: Bắt buộc `fullName` và `cohort` cho sinh viên, bổ sung dữ liệu mẫu CSV/Excel và cập nhật Docker `lms-mongo`

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** siết bắt buộc hai trường `fullName` và `cohort` khi import và lưu document `students` (cả Java service lẫn `$jsonSchema` MongoDB validator), tạo tệp dữ liệu mẫu `doc/data/students_fintech.csv` + `.xlsx` cho 25 sinh viên Fintech, và cập nhật trực tiếp 25 bản ghi sinh viên + validator trong container Docker `lms-mongo`.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/document/Student.java` (cập nhật Javadoc bắt buộc)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/StudentServiceImpl.java` (`CsvTextParser.requireColumns(..., "studentCode", "fullName", "cohort")` và kiểm tra không được để trống từng dòng)
  - `doc/database_import.js` (`schema(['studentCode', 'fullName', 'cohort'], ...)` với `fullName: STR, cohort: STR`)
  - `doc/data/students_fintech.csv`, `doc/data/students_fintech.xlsx` (25 sinh viên K24 và K22 khớp `enrollments_fintech_2026_hk1.csv`)
  - `src/test/java/com/hcmute/lms/lmsapi/util/XlsxCsvConverterTest.java` (13 cặp CSV/XLSX), `ApiTestFixtures.java`, `CalculationAndReportIntegrationTest.java`, `ImportBatchPerformanceIntegrationTest.java`, `StudentServiceImplTest.java`, `StudentImportIntegrationTest.java`, `EnrollmentImportIntegrationTest.java`
  - `doc/ban-cam-ket-buoc-3-metric.md`, `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - Cập nhật `lms-mongo` cổng `27018`: `UPDATED=25`, `TOTAL=25`, `MISSING=0`, chạy lại `/opt/loms/database_import.js` cập nhật validator `required: ["studentCode","fullName","cohort"]`.
  - `.\mvnw.cmd spotless:apply test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=StudentServiceImplTest,StudentImportIntegrationTest,EnrollmentServiceImplTest,EnrollmentImportIntegrationTest,CalculationAndReportIntegrationTest,XlsxCsvConverterTest"`: `BUILD SUCCESS`, 0 lỗi Spotless / SpotBugs / PMD-CPD, 60/60 test đạt (`CalculationAndReportIntegrationTest` 1/1, `EnrollmentImportIntegrationTest` 14/14, `StudentImportIntegrationTest` 7/7 trên `lms-mongo` cổng `27018` bật validator mới; `EnrollmentServiceImplTest` 13/13; `StudentServiceImplTest` 9/9; `XlsxCsvConverterTest` 16/16 đối chiếu 13 cặp `.csv`/`.xlsx` trong `doc/data/`).
- **Lỗi/ảo giác AI tự phát hiện:** trong câu lệnh PowerShell kiểm tra `$or` trong `mongosh`, quên thoát chuỗi dấu nháy kép khiến PowerShell diễn giải nhầm `$or` là biến; đã chuyển sang here-string nháy đơn `@'...'@` và chạy thành công.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (lưu ý cập nhật ghi chú phía `LMS-UI` để thể hiện cả 3 cột `studentCode`, `fullName`, `cohort` đều bắt buộc khi import sinh viên).

---

## Phiên #50 — 2026-11-26: Bổ sung phân trang chuẩn (`PageResponse`) kèm tìm kiếm & xuất CSV/XLSX bảng điểm cho 6 endpoint danh sách/báo cáo

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** bổ sung phân trang server-side (`page`, `size`, `totalElements`, `totalPages`, `last` với `PageableValidationUtils`) và tham số `search` cho 6 endpoint ưu tiên cao/trung bình (`GET /api/v1/sections`, `GET /api/v1/assessments/{id}/scores` & `/sections/{sectionId}/assessments/{assessmentId}/scores`, `GET /api/v1/sections/{sectionId}/enrollments`, `GET /api/v1/reports/analytics` với `dimension=STUDENT`, `GET /api/v1/program-versions/{pvId}/courses`, `GET /api/v1/terms`), kèm endpoint xuất toàn bộ bảng điểm `GET /api/v1/assessments/{id}/scores/export` (và `/sections/{sectionId}/assessments/{assessmentId}/scores/export`, hỗ trợ `format=csv|xlsx`).
- **File AI sinh/sửa:**
  - `SectionService.java`, `SectionServiceImpl.java`, `SectionController.java` (`GET /api/v1/sections`: `PageResponse<SectionResponse>` + `search`, `page`, `size`; chỉ tải batch giảng viên cho trang hiện tại)
  - `AssessmentService.java`, `AssessmentServiceImpl.java`, `AssessmentController.java` (`GET /assessments/{id}/scores` & `/sections/{sectionId}/assessments/{assessmentId}/scores`: phân trang theo nhóm sinh viên + `search`, tách helper dựng header CSV dùng chung với `template-csv`, thêm `/scores/export` qua `ImportTemplateResponses.of`)
  - `EnrollmentListResponse.java`, `EnrollmentService.java`, `EnrollmentServiceImpl.java`, `EnrollmentController.java` (giữ nguyên tổng `enrolled`/`withdrawn` toàn lớp, thêm `search`, `page`, `size` và metadata phân trang vào `EnrollmentListResponse`, không lộ `fullName` ở `EnrollmentResponse`)
  - `AnalyticsQueryRequest.java`, `AnalyticsMatrixResponse.java`, `AnalyticsServiceImpl.java` (thêm `page`, `size`, `search` cho `dimension=STUDENT` cắt theo trục `columns[]` + từng hàng `matrix`, `exportAnalyticsMatrixCsv` gọi `buildFilteredMatrix` không cắt trang)
  - `ProgramCourseService.java`, `ProgramCourseServiceImpl.java`, `ProgramCourseController.java` (`PageResponse<ProgramCourseResponse>` + `page`, `size`)
  - `TermService.java`, `TermServiceImpl.java`, `TermController.java` (`PageResponse<TermResponse>` + `search`, `status`, `page`, `size`)
  - Tests & Docs: `SectionServiceImplTest.java`, `SectionIntegrationTest.java`, `ImportBatchUploadIntegrationTest.java`, `EnrollmentServiceImplTest.java`, `EnrollmentIntegrationTest.java`, `AnalyticsServiceImplTest.java`, `AnalyticsControllerIntegrationTest.java`, `ProgramCourseServiceImplTest.java`, `CourseIntegrationTest.java`, `ProgramAndSyllabusImportIntegrationTest.java`, `PublicHomepageCatalogIntegrationTest.java`, `TermServiceImplTest.java`, `TermIntegrationTest.java`, `doc/tech-debt.md` (TD-30), `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=SectionServiceImplTest,SectionIntegrationTest,AssessmentIntegrationTest,ImportBatchUploadIntegrationTest,EnrollmentServiceImplTest,EnrollmentIntegrationTest,EnrollmentImportIntegrationTest,AnalyticsServiceImplTest,AnalyticsControllerIntegrationTest,ProgramCourseServiceImplTest,CourseIntegrationTest,ProgramAndSyllabusImportIntegrationTest,PublicHomepageCatalogIntegrationTest,TermServiceImplTest,TermIntegrationTest"`: `BUILD SUCCESS`, 0 lỗi Spotless / SpotBugs / PMD-CPD, 199/199 test đạt trên MongoDB replica set `localhost:27018` (`AnalyticsControllerIntegrationTest` 22, `AssessmentIntegrationTest` 18, `CourseIntegrationTest` 7, `EnrollmentImportIntegrationTest` 14, `EnrollmentIntegrationTest` 6, `ImportBatchUploadIntegrationTest` 19, `ProgramAndSyllabusImportIntegrationTest` 2, `PublicHomepageCatalogIntegrationTest` 2, `SectionIntegrationTest` 16, `TermIntegrationTest` 4, `AnalyticsServiceImplTest` 39, `EnrollmentServiceImplTest` 13, `ProgramCourseServiceImplTest` 13, `SectionServiceImplTest` 14, `TermServiceImplTest` 10).
- **Lỗi/ảo giác AI tự phát hiện:** trong lần chạy đầu (197/199), `AssessmentIntegrationTest.templateCsv_syllabusTemplate_returns422` lỗi khớp chuỗi thông báo do gộp helper kiểm tra phạm vi lớp; đã cho phép truyền thông báo riêng từng ngữ cảnh, đồng thời bổ sung `courseId` vào request phân trang trong `AnalyticsServiceImplTest.testStudentHappyPathCloLevel` để tránh thiếu stub `courseSectionRepository.findById` khi tách `pagedReq`; chạy lại đạt 199/199.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (lưu ý cập nhật `LMS-UI` đọc `.content` ở 5 endpoint dùng `PageResponse`, đọc `enrollments` kèm `totalElements`/`page`/`size` ở `/enrollments`, cập nhật bảng ma trận `STUDENT` đọc `totalElements`/`page`/`size` ở `/reports/analytics`, và gọi `/scores/export` khi xuất CSV/XLSX bảng điểm).

---

## Phiên #51 — 2026-11-26: Bổ sung xuất Excel (`.xlsx`) cho Báo cáo và Phân tích đa chiều (F07)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** bổ sung xuất tệp Excel `.xlsx` song song với CSV mặc định cho cả hai API xuất báo cáo (`POST /api/v1/reports/{id}/export?format=csv|xlsx`) và xuất ma trận phân tích đa chiều (`GET /api/v1/reports/analytics/export?format=csv|xlsx`), tái sử dụng `org.apache.poi:poi-ooxml:6.0.0` (ADR 0015), bảo toàn quy tắc mẫu số bằng `0` (ô `null` giữ trống) và chống Formula Injection (CWE-1236).
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/exporter/ExcelExportSupport.java` (mới: chuẩn hóa `format=csv|xlsx`, từ chối định dạng lạ bằng `400 VALIDATION_ERROR`, chống CWE-1236 `sanitizeFormulaText`, `WorkbookStyles` đóng gói style, ghi ô số nguyên/số thực giữ trống khi `null`, tính độ rộng cột theo ký tự không dùng `autoSizeColumn`)
  - `src/main/java/com/hcmute/lms/lmsapi/exporter/ReportExcelExporter.java` (mới: xuất sheet `BaoCao` cho cả 4 loại báo cáo `SECTION_CLO`, `COURSE_PI`, `PROGRAM_PLO`, `DATA_COMPLETENESS`)
  - `src/main/java/com/hcmute/lms/lmsapi/exporter/MatrixExcelExporter.java` (mới: xuất 2 sheet `MaTranPhanTich` và `DuLieuChiTiet` với đủ 10 chỉ số)
  - `src/main/java/com/hcmute/lms/lmsapi/service/ReportService.java`, `ReportServiceImpl.java`, `ReportController.java` (thêm `exportReportXlsx`, chia sẻ `loadAuthorizedReport` & `recordExport`, hỗ trợ `?format=csv|xlsx` và ghi nhận vào `reports.exports[]`)
  - `src/main/java/com/hcmute/lms/lmsapi/service/AnalyticsService.java`, `AnalyticsServiceImpl.java`, `AnalyticsController.java` (thêm `exportAnalyticsMatrixXlsx`, hỗ trợ `?format=csv|xlsx`)
  - Tests & Docs: `src/test/java/com/hcmute/lms/lmsapi/exporter/ExcelExportersTest.java` (mới), `AnalyticsServiceImplTest.java`, `CalculationAndReportIntegrationTest.java`, `AnalyticsControllerIntegrationTest.java`, `doc/plan/F07-bao-cao-truy-vet.md`, `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply` và `.\mvnw.cmd test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=ExcelExportersTest,AnalyticsServiceImplTest,AnalyticsResultFilterTest,CalculationAndReportIntegrationTest,AnalyticsControllerIntegrationTest"`: `BUILD SUCCESS`, 0 lỗi Spotless (462 files), 0 lỗi SpotBugs (`BugInstance size is 0`), 0 trùng lặp PMD-CPD, **75/75 test đạt** (0 failures, 0 errors, 0 skipped) trên MongoDB replica set `localhost:27018` (`AnalyticsControllerIntegrationTest` 24, `CalculationAndReportIntegrationTest` 1, `ExcelExportersTest` 4, `AnalyticsServiceImplTest` 39, `AnalyticsResultFilterTest` 7).
- **Lỗi/ảo giác AI tự phát hiện:**
  - Lần chạy SpotBugs đầu báo 15 cảnh báo (`EI_EXPOSE_REP`/`EI_EXPOSE_REP2` do `record WorkbookStyles` giữ tham chiếu `CellStyle` mutable, và `URF_UNREAD_FIELD` trên `@Spy matrixExcelExporter`); đã đóng gói `CellStyle` nội bộ bằng `StyleRole` trong `WorkbookStyles` và thêm `verify(matrixExcelExporter).exportToXlsx(any())` trong test.
  - Lần chạy CPD đầu báo trùng lặp 16 dòng giữa hai helper `findRow` trong `AnalyticsControllerIntegrationTest` và `ExcelExportersTest`; đã tách cách viết gọn bằng `StreamSupport`/helper riêng từng test.
  - Lần chạy test tích hợp đầu `AnalyticsControllerIntegrationTest` gặp 3 lỗi do `setUpTestData()` gán `startedAt(Instant.now().minusSeconds(3600))` cũ hơn `calculation_runs` thủ công đang có sẵn trên MongoDB dev `localhost:27018`; đã cập nhật `setUpTestData()` dùng `Instant.now()`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (lưu ý phía `LMS-UI` có thể truyền `?format=xlsx` vào `POST /api/v1/reports/{id}/export` và `GET /api/v1/reports/analytics/export` để tải file `.xlsx`).

---

## Phiên #52 — 2026-11-26: Tối ưu hiệu năng `GET /api/v1/calculation-runs` và `GET /api/v1/calculation-runs/{id}` (F06)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** khắc phục tình trạng `GET /api/v1/calculation-runs` và `GET /api/v1/calculation-runs/{id}` tải toàn bộ hàng chục nghìn document `student_results` và `aggregate_results` về RAM JVM chỉ để gọi `.size()` và phân trang in-memory.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/repository/StudentResultRepository.java` & `AggregateResultRepository.java` (thêm `countByRunId(String runId)`)
  - `src/main/java/com/hcmute/lms/lmsapi/repository/CalculationRunRepository.java` (thêm `findAllByOrderByStartedAtDesc(Pageable)` và `findByProgramVersionIdOrderByStartedAtDesc(String, Pageable)`)
  - `src/main/java/com/hcmute/lms/lmsapi/document/CalculationRun.java` (thêm `@CompoundIndex` cho `{'startedAt': -1}` và `{'programVersionId': 1, 'startedAt': -1}`)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/CalculationServiceImpl.java` (dùng phân trang DB qua `Pageable`, batch-count theo trang qua `MongoTemplate.aggregate` `$match` + `$group` trên `runId` `ObjectId` cho `getCalculationRuns`, và `countByRunId` cho `getCalculationRun`)
  - `src/test/java/com/hcmute/lms/lmsapi/controller/CalculationAndReportIntegrationTest.java` (bổ sung kiểm chứng `GET /api/v1/calculation-runs` và `GET /api/v1/calculation-runs/{id}` trả đúng `studentResultCount`, `aggregateResultCount`, `totalElements` và từ chối `size=0` với 400)
  - `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply` và `.\mvnw.cmd test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=CalculationAndReportIntegrationTest,AnalyticsControllerIntegrationTest,AnalyticsServiceImplTest"`: `BUILD SUCCESS`, 0 lỗi Spotless (462 files), 0 lỗi SpotBugs (`BugInstance size is 0`), 0 trùng lặp PMD-CPD, **64/64 test đạt** (0 failures, 0 errors, 0 skipped) trên MongoDB replica set `localhost:27018` (`CalculationAndReportIntegrationTest` 1, `AnalyticsControllerIntegrationTest` 24, `AnalyticsServiceImplTest` 39).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #53 — 2026-11-26: Nâng cấp 10 DTO phản hồi loại bỏ N+1 và tra cứu danh mục lớn phía Frontend

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** bổ sung trực tiếp mã/tên ngữ cảnh và số đếm dẫn xuất vào 10 DTO phản hồi (`SectionResponse`, `ProgramVersionResponse`, `CalculationRunResponse`, `AggregateResultResponse`, `StudentResultResponse`, `AuditLogResponse`, `SyllabusResponse`, `CloPiLinkResponse`, `ProgramCourseResponse`, `UserResponse`) bằng truy vấn gộp (`findAllById` và MongoDB aggregation `$group`) ở tầng service/mapper, giúp Frontend xóa bỏ các chuỗi N+1 và tải danh mục `size=100` dư thừa.
- **File AI sinh/sửa:**
  - Utility & Repos: `src/main/java/com/hcmute/lms/lmsapi/util/MongoCountUtils.java` (mới: đếm batch theo khóa `ObjectId`), `PloRepository.java`, `PiRepository.java` (thêm `countByProgramVersionId`).
  - DTOs: `SectionResponse.java`, `ProgramVersionResponse.java`, `CalculationRunResponse.java`, `AggregateResultResponse.java`, `StudentResultResponse.java`, `AuditLogResponse.java`, `SyllabusResponse.java`, `CloPiLinkResponse.java`, `ProgramCourseResponse.java`, `UserResponse.java`.
  - Mappers: `SectionMapper(.java, impl/SectionMapperImpl.java)`, `ProgramVersionMapper(.java, impl/ProgramVersionMapperImpl.java)`, `AuditLogMapper(.java, impl/AuditLogMapperImpl.java)`, `SyllabusMapper(.java, impl/SyllabusMapperImpl.java)`, `CloPiLinkMapper(.java, impl/CloPiLinkMapperImpl.java)`, `ProgramCourseMapper(.java, impl/ProgramCourseMapperImpl.java)`, `UserMapper(.java, impl/UserMapperImpl.java)` (giữ nguyên chữ ký cũ, bổ sung overload nhận ngữ cảnh đã nạp).
  - Services: `SectionServiceImpl.java`, `ProgramVersionServiceImpl.java`, `CalculationServiceImpl.java`, `AuditLogQueryServiceImpl.java`, `AuditServiceImpl.java` (trích `UserPrincipal.getId()` khi ghi audit log), `SyllabusServiceImpl.java`, `CloPiLinkServiceImpl.java`, `SyllabusImportServiceImpl.java`, `ProgramCourseServiceImpl.java`, `UserServiceImpl.java`, `FacultyServiceImpl.java`.
  - Docs & Tests: `doc/plan/F02-ctdt-plo-pi.md`, `ApiContractIntegrationTest.java`, `AuditServiceUnitTest.java`, `SectionServiceImplTest.java`, `ProgramVersionServiceImplTest.java`, `SyllabusServiceImplTest.java`, `AuditLogQueryServiceImplTest.java`, `UserServiceImplTest.java`, `AdminGuardsEmpiricalChallengeTest.java`, `ProgramCourseServiceImplTest.java`, `CloPiLinkServiceImplTest.java`, `SectionIntegrationTest.java`, `ProgramIntegrationTest.java`, `CourseIntegrationTest.java`, `ProgramAndSyllabusImportIntegrationTest.java`, `AuditLogApiIntegrationTest.java`, `FacultyAndDecentralizedRbacIntegrationTest.java`, `CalculationAndReportIntegrationTest.java`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply` và `.\mvnw.cmd test-compile spotless:check spotbugs:check pmd:cpd-check test`: `BUILD SUCCESS`, Spotless giữ sạch 463/463 file, SpotBugs `BugInstance size is 0`, PMD-CPD 0 trùng lặp, **929/929 test đạt** (`Tests run: 929, Failures: 0, Errors: 0, Skipped: 0`) trên MongoDB replica set `localhost:27018`.
- **Lỗi/ảo giác AI tự phát hiện:**
  - Lần chạy PMD-CPD đầu báo trùng lặp 11 dòng giữa `CloPiLinkServiceImpl` và `SyllabusImportServiceImpl` khi gom `piIds` tra `PiRepository`; đã tách thành helper dùng chung `CloPiLinkServiceImpl.toEnrichedResponses(...)`.
  - Lần chạy test đầu gặp `NullPointerException` tại `ImmutableCollections$MapN.get` vì trả `Map.of()` khi tập ID rỗng nhưng lại gọi `.get(nullableId)`; đã đổi sang `Collections.emptyMap()` kèm kiểm tra khác `null` trước khi tra cứu ở toàn bộ service/mapper.
  - Phát hiện `AuditServiceImpl.resolveCurrentUserId()` chỉ kiểm tra `authentication.getName()` (trả về `username` của `UserPrincipal` thay vì ObjectId 24 hex) khiến `audit_logs.userId` bị `null` ở các thao tác CRUD thật; đã kiểm tra `UserPrincipal.getId()` trước `authentication.getName()` và bổ sung unit test.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #54 — 2026-11-26: Sửa lỗi `TermIntegrationTest` xóa sạch collection `terms` sau mỗi test

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** loại bỏ phương thức `@AfterEach cleanUpTerms()` gọi `mongo().remove(new Query(), "terms")` trong `TermIntegrationTest.java` (gây mất toàn bộ dữ liệu học kỳ trong MongoDB cục bộ mỗi khi chạy test), đồng thời cập nhật assertion không giả định DB trống.
- **File AI sinh/sửa:**
  - `src/test/java/com/hcmute/lms/lmsapi/controller/TermIntegrationTest.java` (xóa `cleanUpTerms()`, xóa import thừa `AfterEach` và `Query`, cập nhật kiểm tra `GET /api/v1/terms` theo `id` và lọc theo `search={code}` khi kiểm tra `status=CLOSED`)
  - `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply` và `.\mvnw.cmd test-compile spotless:check spotbugs:check pmd:cpd-check test "-Dtest=TermIntegrationTest"`: `BUILD SUCCESS`, Spotless giữ sạch 463/463 file, SpotBugs `BugInstance size is 0`, PMD-CPD 0 trùng lặp, **4/4 test trong `TermIntegrationTest` đạt** (`Tests run: 4, Failures: 0, Errors: 0, Skipped: 0`) trên MongoDB replica set `localhost:27018`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #55 — 2026-11-26: Bỏ quyền ADMIN quản lý CTĐT, chỉ cho `PROGRAM_MANAGER` thuộc Khoa thực hiện

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** loại bỏ quyền ghi/import/khóa/chuyển trạng thái của `ADMIN` trên danh mục CTĐT (`programs`), phiên bản CTĐT (`program_versions`) và khung học phần (`program_courses`); chỉ cho phép `PROGRAM_MANAGER` đúng Khoa (`facultyId`) được giao thao tác ghi, trong khi vẫn giữ nguyên quyền đọc (`GET`) cho `ADMIN` và các vai trò hợp lệ phục vụ báo cáo/thống kê.
- **File AI sinh/sửa:**
  - Controllers: `ProgramController.java` (gỡ `hasRole('ADMIN')` khỏi `@PreAuthorize` của `POST`/`PUT`, luôn bắt buộc `principal.getFacultyId()` và không cho chuyển Khoa chủ quản), `ProgramVersionController.java` (chỉ còn `PROGRAM_MANAGER` cho `/import-template`, `/import`, `/import/preview`, `/{id}/confirm-import`, `/{id}/lock`, `/{id}/status`), `ProgramCourseController.java` (chỉ còn `PROGRAM_MANAGER` cho `/import-template`, `/import`).
  - Authorization Service: `ScopeAuthorizationServiceImpl.java` (`canManageProgram` bỏ nhánh bypass `ADMIN` bằng cách tham số hóa `allowAdmin=false` trên `canManageFacultyResource`; `checkProgramRole` đổi `case ADMIN` thành `accessType == AccessType.READ`).
  - Tests & Docs: `ProgramApiIntegrationTest.java`, `ProgramIntegrationTest.java`, `ProgramAndSyllabusImportIntegrationTest.java`, `doc/plan/F02-ctdt-plo-pi.md`, `doc/adr/0005-phan-quyen-khoi-tao-danh-muc-ctdt.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd spotless:apply` và `.\mvnw.cmd test-compile spotless:check spotbugs:check pmd:cpd-check test`: `BUILD SUCCESS`, Spotless giữ sạch 463/463 file, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD 0 trùng lặp, **929/929 test đạt** (`Tests run: 929, Failures: 0, Errors: 0, Skipped: 0`) trên MongoDB replica set `localhost:27018`.
- **Lỗi/ảo giác AI tự phát hiện:**
  - Khi sửa `ScopeAuthorizationServiceImpl.java`, lệnh thay thế ngắn `case ADMIN -> true;` khớp cả `checkCourseRole` và `checkRoleForSection`, khiến 2 test `EnrollmentImportIntegrationTest.us20_rbac` và `EnrollmentIntegrationTest.withdrawAndReEnrollRecountsTheDenominator` báo `403` khi chạy full suite; đã khôi phục `case ADMIN -> true;` cho học phần và lớp học phần, chỉ giữ `accessType == AccessType.READ` trong `checkProgramRole`.
  - Khi bỏ `ADMIN` khỏi `PUT /api/v1/programs/{id}`, `@PreAuthorize` (`canManageProgram`) chạy trước ràng buộc `@Pattern` nên path `id` sai định dạng trả về `403` fail-closed (thay vì `400`), đã cập nhật kỳ vọng trong `ProgramApiIntegrationTest.malformedId`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #56 — 2026-11-27: Phân quyền phạm vi nghiêm ngặt cho Engine tính toán, Báo cáo và Phân tích đa chiều (Phương án A cho LECTURER, ADMIN toàn quyền tính toán, PM theo Khoa)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:**
  - Thiết lập cơ chế kiểm soát phạm vi truy cập (Scope-based Authorization) cho các phân hệ Tính toán đo lường (F06), Báo cáo & Truy vết (F07), và Phân tích đa chiều 7 chiều theo Phương án A đã thống nhất:
    1. **ADMIN**: Giữ toàn quyền chạy tính toán đo lường (`ALL`, `SECTION`, `COHORT`, `PROGRAM`), xem kết quả và báo cáo trên toàn hệ thống.
    2. **PROGRAM_MANAGER**: Kiểm soát theo Khoa chủ quản (`facultyId == principal.facultyId`). Chạy `SECTION` phải thuộc các môn của Khoa; chạy `COHORT`/`PROGRAM` bắt buộc có `programVersionId` thuộc Khoa. Engine nạp đúng các lớp học phần thuộc các môn trong `program_courses` của phiên bản CTĐT đó. Chỉ xem kết quả và báo cáo thuộc Khoa mình.
    3. **LECTURER (Phương án A)**:
       - `POST /api/v1/calculation-runs`: Chỉ được chạy `scope = SECTION`, mọi `sectionId` phải do mình trực tiếp giảng dạy (`CourseSection.lecturerIds.contains(userId)`), nghiêm cấm truyền `programVersionId` hoặc chọn `scope = COHORT | PROGRAM` (trả về HTTP 403 `AccessDeniedException`).
       - `GET /api/v1/calculation-runs`: Chỉ thấy các lượt tính có `scope = SECTION` và chứa ít nhất một lớp do mình dạy. Ẩn toàn bộ lượt tính `COHORT` và `PROGRAM`.
       - `GET /api/v1/calculation-runs/{id}/student-results` và `/aggregate-results`: Chỉ xem được kết quả cấp 1–2 (`ASSESSMENT_CLO`, `CLO`) của lớp mình phụ trách. Cố tình truy vấn cấp 3–4 (`PI`, `PLO`) hoặc lớp khác bị từ chối 403. Nếu không truyền `sectionId`, hệ thống tự động lọc theo các lớp mình phụ trách.
       - `POST /api/v1/reports`: Chỉ được sinh/xem báo cáo `SECTION_CLO` và `DATA_COMPLETENESS` với `sectionId` của lớp mình. Cố tình chọn `COURSE_PI`, `PROGRAM_PLO` hoặc lớp khác bị từ chối 403.
       - `GET /api/v1/reports`: Tự động lọc danh sách chỉ hiển thị báo cáo của các lớp mình phụ trách.
       - `POST /api/v1/trace`: Giảng viên truy vết kết quả cấp CTĐT không có `sectionId` hoặc không thuộc lớp mình bị từ chối 403.
       - `GET /api/v1/reports/analytics`: Tự động kiểm tra quyền trên lượt tính nguồn (`canAccessCalculationRun`). Chặn Giảng viên truy cập chiều `COHORT` và phân loại `PLO_CATEGORY`. Ở các chiều `TIME_TERM`, `ASSESSMENT_COMPONENT`, `BLOOM_LEVEL` chỉ gom dữ liệu lớp mình phụ trách. Ở chiều `STUDENT` chỉ cho phép xem sinh viên thuộc lớp mình phụ trách (loại bỏ tham số `studentIds`/`studentId` ngoài phạm vi).
- **File AI sinh/sửa:**
  - Repositories: `CourseRepository.java` (thêm `findByFacultyId`), `CourseSectionRepository.java` (thêm `findByCourseIdIn`, `findByLecturerIdsContaining`), `ProgramVersionRepository.java` (thêm `findByProgramIdIn`).
  - Authorization Services: `ScopeAuthorizationService.java` và `ScopeAuthorizationServiceImpl.java` (khai báo và hiện thực `canAccessCalculationRun`, `canAccessReport`).
  - Services: `CalculationServiceImpl.java` (kiểm soát phân trang, phân quyền chạy, nạp môn liên khoa qua `program_courses`, validate kết quả truy cập), `ReportServiceImpl.java` (kiểm soát sinh và lọc danh sách báo cáo theo lớp/Khoa), `TraceServiceImpl.java` (kiểm soát truy vết cấp kết quả sinh viên), `AnalyticsServiceImpl.java` (truyền `principal` vào ma trận, lọc aggregates và students theo quyền lớp).
  - Tests: `CalculationAndReportIntegrationTest.java` (thêm kịch bản test tích hợp toàn diện phân quyền LECTURER Phương án A và PM theo Khoa), `AnalyticsServiceImplTest.java` (cập nhật lenient stubbing `canAccessCalculationRun`).
  - Docs: `doc/plan/F06-do-luong.md`, `doc/plan/F07-bao-cao-truy-vet.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd test-compile spotless:apply spotless:check spotbugs:check pmd:cpd-check`: `BUILD SUCCESS`, Spotless 463/463 file sạch, SpotBugs `BugInstance size is 0`, PMD-CPD 0 trùng lặp.
  - `.\mvnw.cmd test`: Toàn bộ test suite **930/930 test đạt** (0 failures, 0 errors, 0 skipped) trên MongoDB replica set `localhost:27018`.
- **Lỗi/ảo giác AI tự phát hiện:**
  - Ban đầu `AnalyticsServiceImplTest` bị `UnnecessaryStubbingException` tại `shouldAllowQaWithStrictEmptyScopeAccess` vì phương thức `canAccessCalculationRun` trên mock service trả về `false` mặc định khiến `resolveCalculationRun` trả về null; đã cấu hình `lenient().when(...).thenReturn(true)` trong `setUp()`.
  - Ban đầu trong `CalculationAndReportIntegrationTest`, MongoDB ném lỗi mã 121 Schema Validation do `CourseSection` thiếu `syllabusId` bắt buộc; đã tạo `Syllabus` và liên kết đúng schema.
  - SpotBugs phát hiện biến `lec2Token` không được sử dụng (`DLS_DEAD_LOCAL_STORE`); đã bổ sung assertion đối xứng kiểm chứng `lecturer2` chỉ thấy lượt tính của lớp mình và không thấy lượt tính của `lecturer1`.
  - PMD-CPD phát hiện trùng lặp mã giữa `getStudentResults` và `getAggregateResults` trong `CalculationServiceImpl.java` (48 dòng) và giữa các chiều phân tích trong `AnalyticsServiceImpl.java` (21 dòng); đã trích xuất thành các helper method dùng chung `validateResultsAccess` và `filterAggregatesByAccessAndSections`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #57 — 2026-11-29: Tự động dọn dữ liệu phát sinh trong test ở tầng MongoDB Driver và bảo toàn 100% dữ liệu có sẵn

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon
- **Mục tiêu:** Đảm bảo mọi bản ghi MongoDB phát sinh trong lúc chạy integration test (tạo qua `ApiTestFixtures`, `Repository`, `MongoTemplate`, HTTP API, `AuditService`, `CalculationService`, `ReportService`, hay `BulkOperations`, kể cả khi test thất bại) đều tự động bị xóa sạch ngay sau mỗi test/context, đồng thời tuyệt đối không xóa dữ liệu đã tồn tại sẵn trong CSDL từ trước.
- **File AI sinh/sửa:**
  - Test Infrastructure (`src/test/`):
    - `MongoTestInsertTracker.java` (mới): Cài đặt `CommandListener` ở tầng MongoDB Driver theo dõi các lệnh ghi tạo mới thực sự (`insert` thành công không thuộc `writeErrors`, `update` có `upserted`, `findAndModify` có `lastErrorObject.upserted`), tách biệt 2 phạm vi `methodScope` và `contextScope`; tuyệt đối bỏ qua dữ liệu cũ cập nhật tại chỗ hoặc chèn trùng khóa.
    - `MongoTestCleanupConfiguration.java` (mới): Đăng ký bean `MongoTestInsertTracker`, `MongoClientSettingsBuilderCustomizer` (`org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer`) và `DisposableBean` dọn `contextScope` khi đóng `ApplicationContext`.
    - `MongoTestDataCleanupListener.java` (mới) & `src/test/resources/META-INF/spring.factories` (mới): Đăng ký toàn cục `TestExecutionListener` với `Ordered.LOWEST_PRECEDENCE` cho mọi `@SpringBootTest`, bật `beginMethodScope` trước `@BeforeEach` và gọi `cleanupMethodScope` ngay sau `@AfterEach`.
    - `ApiTestFixtures.java` (sửa `cleanUp()`): Bổ sung dọn `clo_pi_links`, `assessments` theo `sectionId`, và dây chuyền `reports`/`student_results`/`aggregate_results`/`calculation_runs` gắn với `programVersionId` hoặc `scopeRef.sectionIds` của fixture.
  - Tests & Logs:
    - `MongoTestDataCleanupIntegrationTest.java` (mới): Kiểm chứng trực tiếp trên MongoDB replica set thật việc dọn sạch mọi kiểu ghi (`insert`, `save`, `upsert`, `findAndModify` upsert), an toàn trước `DuplicateKeyException`, cập nhật document có sẵn và bảo toàn nguyên vẹn 100% bản ghi tồn tại từ trước.
    - `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd test-compile spotless:apply spotless:check spotbugs:check pmd:cpd-check test`: `BUILD SUCCESS`, Spotless giữ sạch 467/467 file Java, SpotBugs `BugInstance size is 0`, PMD-CPD 0 trùng lặp, **931/931 test đạt** (`Tests run: 931, Failures: 0, Errors: 0, Skipped: 0`) trên MongoDB replica set `localhost:27018`.
  - Đối chiếu số lượng document trong toàn bộ 25 collections của DB `learning_outcomes` trước và sau khi chạy 931 test: không có bất kỳ bản ghi test nào bị rò rỉ trong DB và toàn bộ dữ liệu sẵn có (kể cả 1 lượt tính `calculation_runs` và 3 `audit_logs` từ phiên dev localhost `0:0:0:0:0:0:0:1` chạy song song trong thời gian test) được giữ nguyên vẹn 100%.
- **Lỗi/ảo giác AI tự phát hiện:**
  - Khi chạy `test-compile` trước `spotbugs:check`, SpotBugs phát hiện cảnh báo `RCN_REDUNDANT_NULLCHECK_OF_NONNULL_VALUE` tại kiểm tra `cmd == null` trong `MongoTestInsertTracker.commandStarted`; đã gỡ bỏ phép kiểm tra thừa và xác minh lại `BugInstance size is 0`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #58 — 2026-11-29: Gỡ bỏ hoàn toàn loại báo cáo độ đầy đủ dữ liệu (`DATA_COMPLETENESS`)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon
- **Mục tiêu:** Loại bỏ loại báo cáo riêng `DATA_COMPLETENESS` khỏi Backend, Excel exporter, phân quyền, kiểm thử, schema MongoDB (`database_import.js` và collection `reports` cục bộ) và tài liệu liên quan; giữ lại 3 loại báo cáo chuẩn đầu ra (`SECTION_CLO`, `COURSE_PI`, `PROGRAM_PLO` vốn đã hiển thị sẵn `insufficientData`, `dataCompleteness` và cảnh báo `limitations`).
- **File AI sinh/sửa:**
  - Code & Exporters: `ReportType.java` (xóa `DATA_COMPLETENESS`), `ReportServiceImpl.java` (xóa nhánh `DATA_COMPLETENESS`, method `buildCompletenessSummary`, field/import thừa `studentResultRepository`, `studentRepository`), `ScopeAuthorizationServiceImpl.java` (`canAccessReport` chỉ giữ `SECTION_CLO` cho `LECTURER`), `ReportExcelExporter.java` (xóa nhánh `DATA_COMPLETENESS`, `writeCompletenessSection`, `writeStatRow`).
  - Tests: `CalculationAndReportIntegrationTest.java` (bỏ đoạn sinh & xuất Excel `DATA_COMPLETENESS`), `ExcelExportersTest.java` (đổi sang `reportExcelExporter_emptySummary`).
  - Schema, DB & Docs: `doc/database_import.js`, `doc/plan/F07-bao-cao-truy-vet.md`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`, `doc/ban-cam-ket-buoc-3-metric.md`, `logsAI/ai-usage-log.md`; cập nhật schema validator `reports` và xóa bản ghi `type: 'DATA_COMPLETENESS'` trên MongoDB `learning_outcomes`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd test-compile spotless:apply spotless:check spotbugs:check pmd:cpd-check test "-Dtest=CalculationAndReportIntegrationTest,ExcelExportersTest,AnalyticsControllerIntegrationTest,ScopeAuthorizationServiceImplTest"`.
  - Kiểm tra MongoDB `learning_outcomes`: `reports.countDocuments({type: 'DATA_COMPLETENESS'}) == 0` và enum schema `['SECTION_CLO', 'COURSE_PI', 'PROGRAM_PLO']`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #59 — 2026-11-29: Tối ưu tốc độ tính toán đo lường 4 cấp độ & bổ sung API sửa điểm thủ công cho giảng viên

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon
- **Mục tiêu:**
  1. Tối ưu tốc độ tính toán đo lường 4 cấp độ (`CalculationServiceImpl`) cho phạm vi lớn (toàn CTĐT/khóa) bằng batch-preloading `$in`, nạp điểm theo chunk 25 lớp, pre-index $O(1)$ ở cấp `ASSESSMENT_CLO`, tái sử dụng query `pis`, và pre-generate `ObjectId` + `MongoTemplate.bulkOps(UNORDERED)` theo lô 2.000 document.
  2. Bổ sung tính năng xem/sửa điểm thủ công cho giảng viên (`GET`/`PUT /api/v1/scores/{id}`), bắt buộc nêu `reason`, kiểm tra đồng nhất trạng thái khóa (`SectionStatus.LOCKED`, `TermStatus.SCORE_LOCKED`/`CLOSED`, `AssessmentStatus`, `SyllabusStatus.ARCHIVED`, `ProgramVersionStatus.ARCHIVED`) và khung thời gian học kỳ (`Term.startDate..Term.endDate`), ghi `audit_logs` (`SCORE_UPDATE`) và tự động đánh dấu `calculation_runs` bị ảnh hưởng `isStale = true` trong cùng `@Transactional`.
- **File AI sinh/sửa:**
  - Optimization: `CloRepository.java`, `AssessmentRepository.java`, `ScoreRepository.java`, `CalculationServiceImpl.java`.
  - Score Editing: `ScoreUpdateRequest.java` (mới), `ScoreModificationGuard.java` (mới, dùng chung với `ImportBatchServiceImpl.java`), `AssessmentScoreItemResponse.java` (thêm factory `from(...)`), `AssessmentServiceImpl.java` (dùng chung `AssessmentScoreItemResponse.from(...)`), `ScoreService.java` (mới), `ScoreServiceImpl.java` (mới), `ScoreController.java` (mới).
  - Tests & Docs: `ScoreUpdateIntegrationTest.java` (mới, 11 test case tích hợp trên replica set), `doc/plan/F05b-nhap-diem.md`, `doc/plan/F06-do-luong.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd test-compile spotless:apply spotless:check spotbugs:check pmd:cpd-check test`: `BUILD SUCCESS`, Spotless giữ sạch 473/473 file Java, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD 0 trùng lặp, **942/942 test đạt** (`Tests run: 942, Failures: 0, Errors: 0, Skipped: 0`) trên MongoDB replica set `localhost:27018`.
- **Lỗi/ảo giác AI tự phát hiện:**
  - `ScoreUpdateIntegrationTest` ban đầu dùng nhầm hằng enum `ProgramVersionStatus.PUBLISHED`/`SyllabusStatus.ACTIVE` thay vì `ProgramVersionStatus.ACTIVE`/`SyllabusStatus.CONFIRMED` và gọi `containsEntry` trực tiếp trên `Object` (`AuditLog.getBefore()`/`getAfter()`); đã sửa khớp enum thật và kiểm tra `Map<?, ?>`.
  - PMD-CPD phát hiện trùng lặp 12 dòng dựng `AssessmentScoreItemResponse` giữa `AssessmentServiceImpl.java` và `ScoreServiceImpl.java`; đã trích xuất `AssessmentScoreItemResponse.from(score, student, item, cloCode)` dùng chung cho cả hai service.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #60 — 2026-11-29: Chuyển sửa điểm về duy nhất luồng import (`OVERWRITE` bắt buộc `reason`) và gỡ API sửa điểm trên giao diện

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`) — chỉnh lại yêu cầu từ giao diện sang chỉ cho phép sửa điểm qua nhập tệp CSV/Excel.
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon
- **Mục tiêu:** Gỡ bỏ API sửa điểm đơn lẻ trên giao diện (`GET`/`PUT /api/v1/scores/{id}`), chuyển toàn bộ nghiệp vụ sửa điểm về chính sách `reimportPolicy = OVERWRITE` của luồng `import-batches` với tham số `reason` bắt buộc, giữ kiểm tra trạng thái (`SectionStatus.LOCKED`, `TermStatus.OPEN`, `AssessmentStatus`, `SyllabusStatus`, `ProgramVersionStatus` — không chặn theo `Term.startDate`/`endDate` vì giảng viên có thể nhập/sửa trễ sau kết thúc lịch học khi kỳ chưa `SCORE_LOCKED`/`CLOSED`), ghi `audit_logs` (`IMPORT_CONFIRM` + `SCORE_UPDATE`) và tự động đánh dấu `calculation_runs` bị ảnh hưởng là `isStale = true` trong cùng `@Transactional` (cùng tối ưu `CalculationServiceImpl` từ Phiên #59).
- **File AI sinh/sửa:**
  - Xóa khỏi repo: `ScoreController.java`, `ScoreService.java`, `ScoreServiceImpl.java`, `ScoreUpdateRequest.java`, `ScoreUpdateIntegrationTest.java`.
  - Models, Mapper, Validator, Controller & Schema: `ImportBatch.java` (thêm `reason`), `ImportBatchCreateRequest.java`, `ImportBatchResponse.java`, `ImportBatchMapperImpl.java`, `ReimportPolicy.java`, `ImportBatchController.java` (nhận `@RequestParam("reason")`), `ScoreRowValidator.java` (overload nhận `ReimportPolicy` cho phép ghi đè khóa DB nhưng vẫn chặn trùng trong cùng tệp), `doc/database_import.js` (`reason: STR_N`).
  - Service: `ImportBatchServiceImpl.java` (cho phép `REJECT_ON_CONFLICT` và `OVERWRITE`, bắt buộc `reason` khi `OVERWRITE`, kiểm tra `ScoreModificationGuard`, cập nhật điểm cũ tại chỗ + chèn điểm mới trong `@Transactional`, ghi `AuditAction.SCORE_UPDATE` và đánh dấu `calculation_runs` `isStale = true`).
  - Tests & Docs: `ImportBatchOverwriteIntegrationTest.java` (mới, 10 test tích hợp), `ImportBatchUploadIntegrationTest.java`, `ScoreRowValidatorTest.java`, `ImportBatchServiceImplTest.java`, `doc/plan/F05b-nhap-diem.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd test-compile spotless:apply spotless:check spotbugs:check pmd:cpd-check test`: `BUILD SUCCESS` (05:05 phút), Spotless giữ sạch 469/469 file Java, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD 0 trùng lặp, **942/942 test đạt** trên MongoDB replica set `localhost:27018`.
  - Sau khi điều chỉnh [ScoreModificationGuard.java](src/main/java/com/hcmute/lms/lmsapi/service/impl/ScoreModificationGuard.java) chỉ kiểm tra `Term.status == OPEN` (cho phép nhập/ghi đè sau `endDate` khi kỳ chưa khóa), chạy lại `.\mvnw.cmd test-compile spotless:apply spotless:check spotbugs:check pmd:cpd-check test "-Dtest=ImportBatchOverwriteIntegrationTest,ImportBatchUploadIntegrationTest,ImportBatchValidateIntegrationTest,ImportBatchConfirmIntegrationTest,ImportBatchServiceImplTest,ScoreRowValidatorTest"`: `BUILD SUCCESS` (02:56 phút), 0 Spotless, 0 SpotBugs, 0 PMD-CPD, **68/68 test F05b đạt** (bao gồm `overwrite_afterTermEndDateWhileTermStillOpen_isAllowed`).
- **Lỗi/ảo giác AI tự phát hiện:**
  - Khi chạy `ImportBatchOverwriteIntegrationTest`, lần xác nhận đầu (`confirm`) ở `@BeforeEach` làm `assessments.status` chuyển `LOCKED -> SCORE_ENTERED` và tăng `@Version` trong CSDL, khiến test `overwrite_lockedParents_return422` lưu lại biến `assessment` cũ bị `OptimisticLockingFailureException`; đã nạp lại `assessment` ngay sau `confirm` ở `setUp`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.


---

## Phiên #61 — 2026-11-29: Sửa CI PR #104 đỏ ở chặng đóng gói Docker (Maven Central trả HTTP 429)

- **Sinh viên yêu cầu:** TinMH (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Claude Code, claude-sonnet-5-5
- **Mục tiêu:** Xử lý lỗi CI của PR #104 rồi push lại lên nhánh của PR. Run `pull_request` 46246726725 lỗi ở chặng 5: `wget: server returned error: HTTP/1.1 429 Too Many Requests` khi tải `apache-maven-3.9.16-bin.zip`; run `push` 46246709102 của cùng commit `bfd3a33` thì đạt.
- **Nguyên nhân:** `Dockerfile` giữ `/root/.m2` trong `--mount=type=cache`. Nội dung cache mount không được lưu vào cache GHA, nên trên runner mới bước `package` phải tải lại Maven từ Maven Central. Bỏ cache mount để Maven và phụ thuộc nằm trong lớp của tầng `build` (tầng này không đi vào image chạy).
- **File AI sinh/sửa:** `Dockerfile`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `docker build -t lms-api:pr104 .` trên máy cục bộ (Docker 29.2.1): thành công.
  - Trong image tầng `build`, chạy `./mvnw -o -B -ntp -DskipTests clean package` với `--network none`: `BUILD SUCCESS`.
  - Không chạy `./mvnw verify` cục bộ (không đổi mã Java); không quét gitleaks cục bộ (máy chưa cài), dựa vào chặng 4a của CI.
- **Giới hạn:** lần build đầu sau khi đổi `pom.xml`, `mvnw` hoặc `.mvn` (hoặc khi mất cache GHA) vẫn tải từ Maven Central nên vẫn có thể gặp 429. Đổi lại, build cục bộ sau khi đổi `pom.xml` phải tải lại toàn bộ phụ thuộc.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** PR #104, commit `fix(docker): keep Maven repository in build layer`.


---

## Phiên #62 — 2026-12-01: Khắc phục triệt để lỗi Maven Central HTTP 429 trên CI (`lint`, cache Maven, `Dockerfile`)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon
- **Mục tiêu:** Xử lý triệt để lỗi job `lint` trên GitHub Actions gặp `HTTP 429 Too Many Requests` từ `repo.maven.apache.org/maven2` dẫn tới `No plugin found for prefix 'spotless'` khi chạy `./mvnw -B -ntp -DskipTests test-compile spotless:check spotbugs:check pmd:cpd-check`.
- **Nguyên nhân:**
  1. `build`, `lint`, `test` dùng chung cache key Maven của `actions/setup-java@v6`: `build` chỉ chạy `package` nên lưu cache thiếu `spotless`, `spotbugs`, `pmd`, làm `lint` và `test` trúng key chính của `build` và không bao giờ lưu lại các plugin này vào cache.
  2. Lệnh ở job `lint` dùng prefix ngắn (`spotless:check spotbugs:check pmd:cpd-check`) buộc Maven quét descriptor/metadata qua nhiều plugin group lên Central khi gặp 429.
  3. IP runner GitHub Actions dùng chung bị Maven Central giới hạn tần suất (cả tải `apache-maven-3.9.16-bin.zip` qua `mvnw` lẫn tải artifact), và tầng `build` của `Dockerfile` chưa có tùy chọn mirror/retry.
- **File AI sinh/sửa:**
  - `.github/actions/setup-maven/action.yml` (mới): tách cache `~/.m2/repository` + `~/.m2/wrapper` theo `cache-scope` (`build`, `lint`, `test`) với `restore-keys` kế thừa từ `build`; cấu hình `~/.m2/settings.xml` ưu tiên Google Maven Central mirror (`https://maven-central.storage-download.googleapis.com/maven2`, vẫn fallback về `central` nếu thiếu); đặt `MVNW_REPOURL` và `MAVEN_ARGS` (`downstreamThreads=2`, `retryHandler.count=5`, `retryHandler.interval=5000`); `chmod +x mvnw`.
  - `.github/workflows/ci.yml`: thay bước setup Java/Maven ở `build`, `lint`, `test` bằng `./.github/actions/setup-maven`; đổi bước `Spotless, SpotBugs and CPD` sang tọa độ plugin đầy đủ (`com.diffplug.spotless:spotless-maven-plugin:check`, `com.github.spotbugs:spotbugs-maven-plugin:check`, `org.apache.maven.plugins:maven-pmd-plugin:cpd-check`); truyền `MAVEN_MIRROR_URL` giống nhau cho cả `Build image` và `Push image to GHCR`.
  - `Dockerfile`: thêm `ARG MAVEN_MIRROR_URL=""`, `ENV MVNW_REPOURL` + `ENV MAVEN_ARGS` trong riêng tầng `build`, và tạo `/root/.m2/settings.xml` khi `MAVEN_MIRROR_URL` khác rỗng.
  - `doc/adr/0006-ci-cd-va-staging.md` (thêm QĐ-9 và kết quả kiểm chứng cục bộ), `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Kiểm tra cú pháp YAML (`yaml.safe_load`) cho `.github/actions/setup-maven/action.yml`, `.github/workflows/ci.yml` và XML (`xml.etree.ElementTree.fromstring`) cho mẫu `settings.xml`: hợp lệ.
  - Chạy `.\mvnw.cmd` với file tạm `settings.xml` mirror GCS + 3 tham số Resolver + `test-compile` + 3 tọa độ plugin đầy đủ: `BUILD SUCCESS` (03:01 phút; Spotless 469 file sạch, SpotBugs `BugInstance size is 0`, PMD-CPD đạt).
  - Chạy `docker build --build-arg MAVEN_MIRROR_URL=https://maven-central.storage-download.googleapis.com/maven2 -t lms-api:ci-mirror-test .` (Docker 29.7.2): thành công (`BUILD SUCCESS`, bước `package` 56.003 s); đã xóa image tạm.
  - **Chưa kiểm chứng:** chạy thật trên GitHub Actions (chưa commit/push) và `actionlint` (máy cục bộ chưa cài).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (nhánh `fix/ci-maven-cache-429`).

---

## Phiên #63 — 2026-12-03: Bổ sung trường `studentName` vào `EnrollmentResponse` và ánh xạ trong `EnrollmentMapperImpl`

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Bổ sung `private String studentName;` vào `EnrollmentResponse` (đồng nhất cách đặt tên với `AssessmentScoreItemResponse.studentName`) và ánh xạ `student != null ? student.getFullName() : null` trong `EnrollmentMapperImpl.toResponse(enrollment, student)`.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/dto/EnrollmentResponse.java` (thêm `private String studentName;` sau `studentCode`).
  - `src/main/java/com/hcmute/lms/lmsapi/mapper/impl/EnrollmentMapperImpl.java` (thêm `.studentName(student != null ? student.getFullName() : null)` trong `toResponse`).
  - `src/test/java/com/hcmute/lms/lmsapi/mapper/EnrollmentMapperImplTest.java` (mới, 4 ca unit test cho `toResponse`: `enrollment == null`, `student` đầy đủ, `student == null`, `student.fullName == null`).
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/EnrollmentServiceImplTest.java` (cập nhật assertion `studentName` ở `withdraw_recountsEnrolled`, `reEnroll_setsEnrolledAt`, `getEnrollments_countsAndFilters`).
  - `src/test/java/com/hcmute/lms/lmsapi/controller/EnrollmentIntegrationTest.java` (bổ sung assertion `$.enrollments[*].studentName` và giữ kiểm tra không lộ raw `fullName`/`email`).
  - `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd -B -ntp test-compile spotless:apply spotless:check spotbugs:check pmd:cpd-check test "-Dtest=EnrollmentMapperImplTest,EnrollmentServiceImplTest"`: `BUILD SUCCESS`, Spotless giữ sạch 488/488 file Java, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD 0 trùng lặp, **17/17 unit test đạt** (`EnrollmentMapperImplTest` 4/4, `EnrollmentServiceImplTest` 13/13).
  - `.\mvnw.cmd -B -ntp test "-Dtest=EnrollmentIntegrationTest"` trên MongoDB replica set `localhost:27018`: `BUILD SUCCESS`, **6/6 integration test đạt**.
  - **Chưa kiểm chứng:** chưa chạy toàn bộ test suite (`mvnw verify`) cho các phân hệ không liên quan.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #64 — 2026-12-04: Tạo tài liệu Markdown liệt kê các chức năng hiện có trong mã nguồn

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Tạo tệp Markdown liệt kê chỉ các chức năng hiện có trong mã nguồn backend (`doc/danh-sach-chuc-nang-hien-co.md`).
- **File AI sinh/sửa:**
  - `doc/danh-sach-chuc-nang-hien-co.md` (mới): liệt kê 17 nhóm chức năng thực tế hiện có trong `src/main/java/com/hcmute/lms/lmsapi/` (25 controller, filter bảo mật và seeder).
  - `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đối chiếu toàn bộ 25 controller, các enum, filter (`CorrelationIdFilter`, `MustChangePasswordFilter`), `SecurityConfig`, `ScopeAuthorizationService` và các seeder (`InitialAdminSeeder`, `DemoDataSeeder`).
  - Đọc lại toàn bộ `doc/danh-sach-chuc-nang-hien-co.md` để kiểm tra định dạng Markdown, tiếng Việt UTF-8 và phạm vi chỉ gồm chức năng đã cài đặt.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #65 — 2026-12-04: Bổ sung điều chỉnh dự kiến vào danh sách chức năng (`ProgramVersion` & `CLO–PI` liên khoa)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Cập nhật `doc/danh-sach-chuc-nang-hien-co.md` bổ sung 2 điều chỉnh dự kiến đã chốt (import CTĐT `.xlsx` 2 sheet / `.csv` kế thừa PLO; tách đề cương độc lập và ánh xạ `CLO – PI` liên khoa theo `programVersionId`).
- **File AI sinh/sửa:**
  - `doc/danh-sach-chuc-nang-hien-co.md`: cập nhật phần mở đầu, Mục 4 và Mục 6 với nhãn `[Dự kiến cập nhật]`.
  - `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đọc lại các đoạn đã sửa trong `doc/danh-sach-chuc-nang-hien-co.md` và `logsAI/ai-usage-log.md` để kiểm tra nội dung, nhãn `[Dự kiến cập nhật]` và encoding UTF-8.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #66 — 2026-12-04: Lập kế hoạch cập nhật phân quyền theo `doc/phan-quyen.md` và cải tiến Import CTĐT / CLO–PI liên khoa

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Đối chiếu `doc/phan-quyen.md` với mã nguồn hiện tại và tạo tệp kế hoạch chi tiết (`doc/ke-hoach-cap-nhat-phan-quyen-va-import.md`) cho 3 hạng mục: đồng bộ phân quyền (`ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`), cải tiến import phiên bản CTĐT (`.xlsx` 2 sheet `PLOs`/`PIs` + `.csv` Phương án A), và tách đề cương/liên kết `CLO–PI` liên khoa (Cách 1).
- **File AI sinh/sửa:**
  - `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` (mới): bảng đối chiếu 16 nhóm chức năng, thay đổi schema (`users`, `students`, `audit_logs`, `courses`), kế hoạch sửa controller/service, lộ trình 5 đợt, kế hoạch kiểm thử và 5 điểm chờ xác nhận.
  - `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đối chiếu trực tiếp `doc/phan-quyen.md`, `doc/database_import.js`, các document (`User`, `Student`, `AuditLog`, `Course`, `CourseSection`, `CloPiLink`, `Syllabus`), các controller và `ScopeAuthorizationServiceImpl`, `ProgramImportServiceImpl`, `SyllabusImportServiceImpl`, `XlsxCsvConverter`, `CloPiLinkServiceImpl`, `TraceServiceImpl`, `AuditLogQueryServiceImpl`.
  - Đọc lại toàn bộ `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` và phần cuối `logsAI/ai-usage-log.md` để kiểm tra nội dung và encoding UTF-8.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #67 — 2026-12-04: Chốt thiết kế bỏ `programVersionId` khi import đề cương và import CSV/XLSX `clo-pi-links`

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Cập nhật `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` theo quyết định mới: bỏ hẳn `programVersionId` (và cột PI) khi import đề cương, đồng thời gán `clo-pi-links` hoàn toàn qua luồng import CSV/XLSX (`import-template`, `import/preview`, `import`) theo `programVersionId`, không mở API gán tay.
- **File AI sinh/sửa:**
  - `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md`: cập nhật phần mở đầu, bảng Gap Analysis mục 6, toàn bộ Mục 6, Mục 7.1 Đợt 4 và Mục 8 điểm số 4 (`[ĐÃ CHỐT]`).
  - `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đọc lại các đoạn đã sửa ở `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` và `logsAI/ai-usage-log.md` để kiểm tra tính nhất quán và encoding UTF-8 (ghi nhận `doc/danh-sach-chuc-nang-hien-co.md` không còn tồn tại trên đĩa nên bỏ qua cập nhật tệp này).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #68 — 2026-12-04: Chốt toàn bộ 5 quyết định trong kế hoạch phân quyền và cải tiến Import

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Cập nhật `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` theo 5 quyết định đã chốt của sinh viên (`Course.assignedLecturerIds` do ADMIN/Khoa chỉ định, đổi đường dẫn `/managers` trên `FacultyController`, migration `PROGRAM_MANAGER -> DEAN` và xóa hẳn tài khoản `QA`, bỏ `programVersionId` ở import đề cương + import CSV/XLSX `clo-pi-links`, lập ADR 0017).
- **File AI sinh/sửa:**
  - `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md`: cập nhật Mục 2, Mục 3, Mục 4, Mục 7.1 và Mục 8 (`Tổng hợp các quyết định đã chốt`).
  - `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đọc lại các phần đã sửa trong `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` và phần cuối `logsAI/ai-usage-log.md` để kiểm tra tính nhất quán, không còn mục `[CHỜ XÁC NHẬN]` và encoding UTF-8.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #69 — 2026-12-04: Chốt yêu cầu điền sẵn `cloCode` vào tệp mẫu import `clo-pi-links` (Mục 6.2)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Chốt yêu cầu bắt buộc điền sẵn toàn bộ danh sách `cloCode` của `syllabusId` (sắp xếp tăng dần, để trống `piCode` và `linkWeight`) trong tệp mẫu `GET /api/v1/syllabi/{syllabusId}/clo-pi-links/import-template` ở Mục 6.2 của `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md`.
- **File AI sinh/sửa:**
  - `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` (Mục 6.2).
  - `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đọc lại Mục 6.2 của `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` và phần cuối `logsAI/ai-usage-log.md` để kiểm tra nội dung và encoding UTF-8.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #70 — 2026-12-04: Triển khai BE phân quyền 4 vai trò, Import CTĐT 2 sheet / Phương án A, và tách Đề cương ↔ Import CLO-PI liên khoa

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Claude Sonnet 4 / Gemini 4 Neon
- **Mục tiêu:** Hiện thực toàn bộ kế hoạch backend trong `doc/ke-hoach-cap-nhat-phan-quyen-va-import.md` gồm: (A) đổi 4 vai trò sang `ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER` theo `doc/phan-quyen.md` (`Course.assignedLecturerIds` + `PUT /api/v1/courses/{id}/syllabus-lecturers`, đổi đường dẫn `FacultyController` sang `/managers` và `/transfer-manager`, thêm `Student.facultyId` và `AuditLog.facultyId`, cập nhật `ScopeAuthorizationServiceImpl` và 16 nhóm chức năng); (B) Import Phiên bản CTĐT `.xlsx` 2 sheet (`PLOs` / `PIs`, hỗ trợ fallback 1 sheet) + `.csv` Phương án A kế thừa dòng PLO và báo lỗi 422 nếu lệch; (C) Bỏ `programVersionId` khỏi import Đề cương, bảo toàn/remap `clo_pi_links` khi re-import, mở luồng Import CSV/XLSX `clo-pi-links` (tệp mẫu điền sẵn danh sách `cloCode` tăng dần) trên `CloPiLinkController`; bổ sung script migration DB, ADR 0017, cập nhật ADR 0015 và `doc/GiaiThich_CoSoDuLieu.md`.
- **File AI sinh/sửa:**
  - `src/main/java/.../enums/Role.java`, `document/{User,Course,Student,AuditLog}.java`, `dto/{UserPrincipal,UserResponse,CourseResponse,StudentResponse,CourseSyllabusLecturersRequest,CloPiLinkImportResponse}.java`, `mapper/impl/CourseMapperImpl.java`
  - `repository/{UserRepository,StudentRepositoryCustom,StudentRepositoryCustomImpl,AuditLogRepositoryCustom,AuditLogRepositoryCustomImpl,CloPiLinkRepository}.java`
  - `service/{ScopeAuthorizationService,CourseService,StudentService,AuditLogQueryService,ProgramImportService,SyllabusImportService,CloPiLinkService}.java` và các class `*Impl.java` tương ứng (`ScopeAuthorizationServiceImpl`, `CourseServiceImpl`, `FacultyServiceImpl`, `UserServiceImpl`, `StudentServiceImpl`, `AuditServiceImpl`, `AuditLogQueryServiceImpl`, `ProgramImportServiceImpl`, `SyllabusImportServiceImpl`, `CloPiLinkServiceImpl`, `CalculationServiceImpl`, `ReportServiceImpl`, `AnalyticsServiceImpl`, `TraceServiceImpl`), `config/DemoDataSeeder.java`
  - Controllers: `FacultyController`, `CourseController`, `StudentController`, `AuditLogController`, `ProgramController`, `ProgramVersionController`, `ProgramCourseController`, `SectionController`, `EnrollmentController`, `SyllabusChapterController`, `SyllabusController`, `AssessmentController`, `ImportBatchController`, `CalculationController`, `ReportController`, `AnalyticsController`, `CloPiLinkController`, cùng `util/XlsxCsvConverter.java`
  - Tests: tạo mới `ProgramImportServiceImplTest`, `SyllabusImportServiceImplTest`, `ScopeAuthorizationServiceImplTest`; cập nhật và mở rộng `CloPiLinkServiceImplTest`, `CourseServiceImplTest`, `StudentServiceImplTest`, `AuditLogQueryServiceImplTest` và các bài unit/integration test liên quan
  - Tài liệu & DB: `doc/database_import.js`, `doc/migrations/migrate-roles-dean-vicedean.js`, `doc/adr/0015-nhap-tep-excel-xlsx.md`, `doc/adr/0017-phan-quyen-4-vai-tro-dean-vicedean-va-tach-clo-pi-lien-khoa.md`, `doc/GiaiThich_CoSoDuLieu.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Chạy `mongosh "mongodb://localhost:27018/?replicaSet=rs0" --file doc/database_import.js` và `mongosh "mongodb://localhost:27018/?replicaSet=rs0" --file doc/migrations/migrate-roles-dean-vicedean.js` trên DB `learning_outcomes` thành công (cập nhật 26 collection validator, 55 index; xóa 1 tài khoản `QA`, chuyển 1 `PROGRAM_MANAGER -> DEAN`, khởi tạo `assignedLecturerIds` cho 150 học phần).
  - Chạy `.\mvnw.cmd -B -ntp spotless:check spotbugs:check pmd:cpd-check test`: Spotless 493 file sạch, SpotBugs `BugInstance size is 0`, PMD-CPD không trùng lặp, Surefire đạt `Tests run: 993, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #71 — 2026-12-07: Lập kế hoạch tái cấu trúc rút gọn các `*ServiceImpl` theo 5 pha

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon / Claude
- **Mục tiêu:** Khảo sát độ dài và trách nhiệm hiện tại của 10 `*ServiceImpl` dài nhất trên nhánh `main` (`CalculationServiceImpl` 1.853 dòng, `AnalyticsServiceImpl` 1.809 dòng, `ImportBatchServiceImpl` 964 dòng, `AssessmentServiceImpl` 742 dòng, cùng nhóm 6 CRUD service 496–655 dòng) và lập lộ trình tái cấu trúc theo 5 pha tại `doc/ke-hoach-tai-cau-truc-rut-gon-service.md` (chưa sửa mã nguồn Java).
- **File AI sinh/sửa:**
  - `doc/ke-hoach-tai-cau-truc-rut-gon-service.md` (tạo mới).
  - `logsAI/ai-usage-log.md` (bổ sung Phiên #71).
- **Kiểm chứng đã làm:**
  - Đối chiếu số dòng, số dependency inject và danh sách file test liên quan trực tiếp trên mã nguồn nhánh `main`.
  - Đọc lại toàn bộ `doc/ke-hoach-tai-cau-truc-rut-gon-service.md` và phần cuối `logsAI/ai-usage-log.md` để kiểm tra định dạng Markdown và tiếng Việt UTF-8.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit.

---

## Phiên #72 — 2026-12-07: Triển khai Pha 0 và Pha 1 tái cấu trúc rút gọn 6 CRUD Service

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon / Claude
- **Mục tiêu:** Thực hiện Pha 0 (bổ sung `escapeCsv`, `sanitizeFileName` vào `CsvUtils`, tạo `CsvBestEffortImportSupport`) và Pha 1 (tách phần sinh tệp mẫu và import CSV/XLSX của 6 CRUD service sang các `@Component` package-private `*ImportHelper`) trên nhánh `refactor/service-pha-0-1` theo `doc/ke-hoach-tai-cau-truc-rut-gon-service.md`.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/util/CsvUtils.java` (125 → 147 dòng)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/CsvBestEffortImportSupport.java` (tạo mới, 50 dòng)
  - Tạo mới 6 helper trong `src/main/java/com/hcmute/lms/lmsapi/service/impl/`: `StudentImportHelper.java` (314 dòng), `CourseImportHelper.java` (341 dòng), `ProgramCourseImportHelper.java` (276 dòng), `SectionImportHelper.java` (203 dòng), `EnrollmentImportHelper.java` (378 dòng), `UserImportHelper.java` (194 dòng)
  - Cập nhật ủy quyền trong 6 service: `StudentServiceImpl.java` (579 → 318 dòng), `CourseServiceImpl.java` (655 → 364 dòng), `ProgramCourseServiceImpl.java` (598 → 373 dòng), `SectionServiceImpl.java` (579 → 424 dòng), `EnrollmentServiceImpl.java` (527 → 206 dòng), `UserServiceImpl.java` (496 → 347 dòng)
  - Cập nhật khởi tạo helper trong 6 unit test: `CourseServiceImplTest.java`, `ProgramCourseServiceImplTest.java`, `SectionServiceImplTest.java`, `EnrollmentServiceImplTest.java`, `UserServiceImplTest.java`, `AdminGuardsEmpiricalChallengeTest.java`
  - Tài liệu: `doc/ke-hoach-tai-cau-truc-rut-gon-service.md` (cập nhật Section 6), `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Chạy `mongosh "mongodb://localhost:27018/?replicaSet=rs0" --file doc/database_import.js` và `doc/migrations/migrate-roles-dean-vicedean.js` để đồng bộ validator `$jsonSchema` 4 vai trò trên DB cục bộ `learning_outcomes`.
  - Chạy `.\mvnw.cmd -B -ntp test-compile spotless:check spotbugs:check pmd:cpd-check test`: Spotless 500 file sạch, SpotBugs `BugInstance size is 0`, PMD-CPD không trùng lặp, Surefire đạt `Tests run: 993, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (đang ở nhánh `refactor/service-pha-0-1`).

---

## Phiên #73 — 2026-12-07: Triển khai Pha 2 tách `AssessmentServiceImpl` và `ImportBatchServiceImpl`

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon / Claude
- **Mục tiêu:** Thực hiện Pha 2 theo `doc/ke-hoach-tai-cau-truc-rut-gon-service.md` trên nhánh `refactor/service-pha-0-1`: tách phần sinh mẫu CSV/truy vấn/xuất bảng điểm khỏi `AssessmentServiceImpl` và tách phần preview/tự nhận diện ánh xạ cột cùng phần xác nhận ghi điểm + đánh dấu stale khỏi `ImportBatchServiceImpl`.
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/AssessmentScoreQueryHelper.java` (tạo mới, 320 dòng)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/AssessmentServiceImpl.java` (742 → 467 dòng)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/ImportColumnMappingResolver.java` (tạo mới, 328 dòng)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/ImportBatchConfirmProcessor.java` (tạo mới, 260 dòng)
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/ImportBatchServiceImpl.java` (964 → 466 dòng)
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/ImportBatchServiceImplTest.java` (khởi tạo 2 helper mới trong `@BeforeEach`)
  - `doc/ke-hoach-tai-cau-truc-rut-gon-service.md` (cập nhật Section 6), `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Chạy `.\mvnw.cmd -B -ntp test-compile spotless:check spotbugs:check pmd:cpd-check test`: Spotless 503 file sạch, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD 0 trùng lặp, Surefire đạt `Tests run: 993, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (đang ở nhánh `refactor/service-pha-0-1`).

---

## Phiên #74 — 2026-12-07: Triển khai Pha 3 (`CalculationServiceImpl`) và Pha 4 (`AnalyticsServiceImpl`)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon / Claude
- **Mục tiêu:** Hoàn tất 2 pha cuối theo `doc/ke-hoach-tai-cau-truc-rut-gon-service.md` trên nhánh `refactor/service-pha-0-1`: tách `CalculationServiceImpl` (1.853 → 512 dòng) thành 5 class rõ vai trò (tính Cấp 1–2, tính Cấp 3–4, truy vấn phân trang, lắp ghép DTO) và tách `AnalyticsServiceImpl` (1.809 → 127 dòng) thành 5 class rõ vai trò (xác thực scope/lượt tính, helper ma trận dùng chung, 2 builder cho 7 chiều phân tích), kèm rà soát `doc/sdd/02-component.md`.
- **File AI sinh/sửa:**
  - Pha 3: tạo mới `CourseCloCalculationEngine.java` (410 dòng), `ProgramOutcomeCalculationEngine.java` (375 dòng), `CalculationQueryHelper.java` (327 dòng), `CalculationResponseAssembler.java` (424 dòng); rút gọn `CalculationServiceImpl.java` (1.853 → 512 dòng).
  - Pha 4: tạo mới `AnalyticsScopeResolver.java` (326 dòng), `AnalyticsMatrixSupport.java` (391 dòng), `ProgramAnalyticsMatrixBuilder.java` (513 dòng), `CourseAnalyticsMatrixBuilder.java` (604 dòng); rút gọn `AnalyticsServiceImpl.java` (1.809 → 127 dòng); cập nhật `src/test/java/com/hcmute/lms/lmsapi/service/AnalyticsServiceImplTest.java` (khởi tạo 4 helper từ các `@Mock`/`@Spy` trong `@BeforeEach`).
  - Tài liệu: `doc/ke-hoach-tai-cau-truc-rut-gon-service.md` (hoàn tất bảng Section 6), `doc/sdd/02-component.md` (bổ sung Mục 4), `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Chạy `.\mvnw.cmd -B -ntp test-compile spotless:check spotbugs:check pmd:cpd-check test`: Spotless 511 file sạch, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD 0 trùng lặp, Surefire đạt `Tests run: 993, Failures: 0, Errors: 0, Skipped: 0`, JaCoCo phân tích 219 class, `BUILD SUCCESS`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (đang ở nhánh `refactor/service-pha-0-1`).


---

## Phiên #75 — 2026-12-07: Cải tiến quản lý học kỳ theo Năm học (tự sinh 3 kỳ, bỏ `startDate`/`endDate`, phân cấp lọc)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon
- **Mục tiêu:** Thực hiện ADR 0018 trên nhánh `feat/academic-year-terms`: giữ collection `terms` phẳng (25 collections), bỏ hẳn `startDate`/`endDate`, bổ sung `semester` (`1|2|3`) và `sortOrder`, chuyển luồng tạo học kỳ sang tạo theo Năm học tự sinh 3 kỳ (`YYYY-(YYYY+1)-HK1|HK2|HK3`), bổ sung API phân cấp `GET /api/v1/terms/grouped` và lọc `academicYear` cho `GET /api/v1/terms` & `GET /api/v1/sections`, đồng thời dọn dữ liệu `terms` cũ và cập nhật validator/index trên MongoDB cục bộ.
- **File AI sinh/sửa:**
  - Nguồn chính: `Term.java`, `TermOrderingUtils.java` (mới), `AcademicYearCreateRequest.java` (mới), `AcademicYearGroupResponse.java` (mới), `TermResponse.java`, `TermMapper.java`, `TermMapperImpl.java`, `TermRepository.java`, `TermService.java`, `TermServiceImpl.java`, `TermController.java`, `ProgramOutcomeCalculationEngine.java`, `SyllabusServiceImpl.java`, `ProgramAnalyticsMatrixBuilder.java`, `AnalyticsMatrixSupport.java`, `CourseSectionRepository.java`, `SectionController.java`, `SectionService.java`, `SectionServiceImpl.java`; xóa `TermRequest.java`, `TermUpdateRequest.java`.
  - Test: `TermOrderingUtilsTest.java` (mới), `TermValidationTest.java`, `TermServiceImplTest.java`, `TermIntegrationTest.java`, `SyllabusServiceImplTest.java`, `ImportBatchOverwriteIntegrationTest.java`, `AnalyticsServiceImplTest.java`, `SectionServiceImplTest.java`.
  - Tài liệu & CSDL: `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/adr/0018-nam-hoc-tu-sinh-3-hoc-ky-va-bo-start-end-date.md` (mới), `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - MongoDB cục bộ (`localhost:27018/learning_outcomes?replicaSet=rs0`): xóa sạch dữ liệu `terms` cũ (`deletedCount: 1`), chạy `doc/database_import.js` (`tạo mới 0, cập nhật validator 26 · index: 57`), kiểm chứng validator không còn `startDate`/`endDate`, có `semester`/`sortOrder` và 3 index (`code_1`, `academic_year_semester_unique_idx`, `sort_order_desc_idx`).
  - Chạy `.\mvnw.cmd -B -ntp test-compile spotless:check spotbugs:check pmd:cpd-check test`: Spotless 512 file sạch, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD 0 trùng lặp, Surefire đạt `Tests run: 996, Failures: 0, Errors: 0, Skipped: 0`, JaCoCo phân tích 220 class, `BUILD SUCCESS`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** đã commit và push nhánh `feat/academic-year-terms`, chờ mở PR về `main`.

---

## Phiên #76 — 2026-12-07: Bổ sung lọc `lecturerIds` trên `GET /api/v1/sections` và rà soát phân quyền đa vai trò

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon
- **Mục tiêu:** Bổ sung tham số lọc `lecturerIds` cho `GET /api/v1/sections` (hỗ trợ nhiều ObjectId, lọc giao kết hợp `AND` và phân trang server-side), chặn `LECTURER` thuần lọc giảng viên khác (`403`), bảo đảm user đã gỡ role `LECTURER` nhưng vẫn còn trong `section.lecturerIds` giữ quyền `READ` lớp cũ, đồng thời giữ nguyên toàn bộ quy tắc khóa/mở khóa ma trận bài đánh giá, nhập điểm và gán giảng viên mới cho tài khoản đa vai trò trên nhánh `feat/academic-year-terms`.
- **File AI sinh/sửa:**
  - Nguồn chính: `ScopeAuthorizationServiceImpl.java` (`canAccessLoadedSection` cho phép `AccessType.READ` khi còn trong `section.lecturerIds`), `CourseSectionRepository.java` (`findByLecturerIdsIn`), `SectionController.java`, `SectionService.java`, `SectionServiceImpl.java` (`lecturerIds`, `normalizeLecturerIds`, chặn `LECTURER` thuần lọc GV khác).
  - Test: `ScopeAuthorizationServiceImplTest.java`, `SectionServiceImplTest.java`, `SectionIntegrationTest.java` (đủ 6 kịch bản a–f).
  - Tài liệu: `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Chạy `.\mvnw.cmd -B -ntp test-compile spotless:check spotbugs:check pmd:cpd-check test`: Spotless 512 file sạch, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD pass, Surefire đạt `Tests run: 1004, Failures: 0, Errors: 0, Skipped: 0`, JaCoCo phân tích 220 class, `BUILD SUCCESS`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** đã commit và push nhánh `feat/academic-year-terms`, chờ mở PR về `main`.

---

## Phiên #77 — 2026-12-08: Sửa lỗi tra cứu khóa tuyển sinh trong phân tích đa chiều (`COHORT` & `PLO_CATEGORY`)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon
- **Mục tiêu:** Khắc phục lỗi chiều phân tích `COHORT` (và nhánh `PLO_CATEGORY` của `CURRICULUM_CLASSIFICATION`) trả về ô rỗng/"không đủ dữ liệu" khi lượt tính là `PROGRAM` hoặc gộp nhiều khóa (`scope.cohort` là `null` hoặc `"K22,K24"`), do `AnalyticsMatrixSupport#buildStudentToCohortMap` truy vấn `students.programVersionId` vốn không tồn tại trên document `Student`. Đồng thời tự phát hiện các khóa thực tế từ `student_results`, sửa `level` trả về cho `PLO_CATEGORY` thành `ResultLevel.PLO`, và ưu tiên chọn lượt tính `PROGRAM`/`COHORT` phủ đúng khóa đang lọc khi không truyền `runId`.
- **File AI sinh/sửa:**
  - Nguồn chính: `AnalyticsMatrixSupport.java` (thay `buildStudentToCohortMap` bằng `buildStudentToCohortMapByIds` qua `StudentRepository.findAllById`), `ProgramAnalyticsMatrixBuilder.java` (dùng chung `resolveCohortColumns`, `discoverCohortsFromRun`, `summarizeStudentResults` cho `COHORT` và `PLO_CATEGORY`; fallback sang `student_results`; trả `ResultLevel.PLO` cho `PLO_CATEGORY`), `AnalyticsScopeResolver.java` (bổ sung `selectBestRunForRequest` và `coversRequestedCohorts`).
  - Test: `AnalyticsServiceImplTest.java` (cập nhật stub và thêm 3 unit test mới), `AnalyticsControllerIntegrationTest.java` (thêm integration test trên MongoDB thật cho `COHORT`).
  - Tài liệu: `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đồng bộ schema validator MongoDB cục bộ (`localhost:27018/learning_outcomes?replicaSet=rs0`) bằng `doc/database_import.js` (`tạo mới 0, cập nhật validator 26 · index: 57`) để khớp schema `plos` hiện hành (không còn trường `displayOrder`).
  - Chạy `.\mvnw.cmd -B -ntp test-compile spotless:check spotbugs:check pmd:cpd-check test`: Spotless 512 file sạch, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD đạt (0 trùng lặp), Surefire đạt `Tests run: 1008, Failures: 0, Errors: 0, Skipped: 0`, JaCoCo phân tích 220 class, `BUILD SUCCESS`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** đã commit và push nhánh `fix/cohort-analytics-aggregation`, chờ mở PR về `main`.

---

## Phiên #78 — 2026-12-08: Nhúng biểu đồ Excel thật (`XSSFChart`) khi xuất `.xlsx` Phân tích đa chiều khớp giao diện web

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Bổ sung sheet đầu tiên `BieuDo` chứa biểu đồ thanh ngang nhóm chuẩn Excel (`XSSFChart` / `XDDFBarChartData`, tham chiếu trực tiếp vùng ô của `MaTranPhanTich`) khi xuất Excel phân tích đa chiều `GET /api/v1/reports/analytics/export?format=xlsx`, khớp 1-1 với biểu đồ trên giao diện web `LMS-UI` (bảng màu 8 chuỗi mù màu, tối đa 8 chuỗi/biểu đồ, trục giá trị `0%..100%` bước `25%` kèm lưới dọc `#E2E8F0`, trục danh mục đảo `MAX_MIN` từ trên xuống, legend phía trên, nhãn giá trị `0.0%` ở đầu thanh, giữ khoảng trống `DisplayBlanks.GAP` khi mẫu số = 0) và hỗ trợ tham số tùy chọn `metric` (`mean`, `passRate`, `passRateOfEnrolled`; bỏ trống xuất đủ cả 3 biểu đồ).
- **File AI sinh/sửa:**
  - Nguồn chính: `src/main/java/com/hcmute/lms/lmsapi/enums/AnalyticsMetric.java` (mới), `src/main/java/com/hcmute/lms/lmsapi/exporter/MatrixExcelExporter.java` (dựng sheet `BieuDo` ở vị trí tab 0, ưu tiên họ tên cho cột giảng viên ở chiều `COURSE_LECTURER`, nhúng `XSSFChart` liên kết trực tiếp `MaTranPhanTich`), `src/main/java/com/hcmute/lms/lmsapi/controller/AnalyticsController.java`, `src/main/java/com/hcmute/lms/lmsapi/service/AnalyticsService.java`, `src/main/java/com/hcmute/lms/lmsapi/service/impl/AnalyticsServiceImpl.java`.
  - Test: `src/test/java/com/hcmute/lms/lmsapi/exporter/ExcelExportersTest.java`, `src/test/java/com/hcmute/lms/lmsapi/controller/AnalyticsControllerIntegrationTest.java`.
  - Tài liệu: `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Chạy `.\mvnw.cmd -B -ntp test-compile spotless:apply spotless:check spotbugs:check pmd:cpd-check test`: Spotless 513 file sạch, SpotBugs `BugInstance size is 0` (`Error size is 0`), PMD-CPD pass, Surefire đạt `Tests run: 1009, Failures: 0, Errors: 0, Skipped: 0`, JaCoCo phân tích 223 class, `BUILD SUCCESS`.
- **Lỗi/ảo giác AI tự phát hiện:**
  - Khi gọi `XDDFBarChartData.setOverlap((byte) -15)` của `poi-ooxml:6.0.0`, `poi-ooxml-lite:6.0.0` thiếu schema `stoverlappercent872etype.xsb` khiến runtime ném `SchemaTypeLoaderException`; đã bỏ cấu hình tùy chọn `setOverlap` (Excel mặc định tách cột nhóm chuẩn).
  - Trong `AnalyticsServiceImpl.exportAnalyticsMatrixXlsx(request, principal, metric)`, khi `metric == null` lại chuyển tiếp sang `matrixExcelExporter.exportToXlsx(matrix, null)` làm test spy `AnalyticsServiceImplTest.testStudentHappyPathCloLevel` (`verify(matrixExcelExporter).exportToXlsx(any())`) báo sai chữ ký; đã giữ gọi overload 1 tham số khi `metric == null`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** đã commit và push nhánh `feat/analytics-excel-chart`, chờ mở PR về `main`.


---

## Phiên #79 — 2026-12-08: Đối chiếu mã nguồn hiện tại để tạo tài liệu Đối tượng – Phạm vi nghiên cứu và cập nhật Bản cam kết Bước 3

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Tạo file markdown mới `doc/doi-tuong-va-pham-vi-nghien-cuu.md` hiệu chỉnh nội dung Đối tượng và Phạm vi nghiên cứu cho khớp 100% với mã nguồn hiện tại của `LMS-API`, đồng thời rà soát và cập nhật `doc/ban-cam-ket-buoc-3-metric.md` theo đúng nghiệp vụ, phân quyền 4 vai trò (`ADMIN`, `DEAN`, `VICE_DEAN`, `LECTURER`), API, cấu trúc dữ liệu (25 collection vận hành, chương học `syllabus_chapters`, tách luồng `clo_pi_links` liên khoa, năm học tự sinh 3 học kỳ bỏ `startDate`/`endDate`, xuất biểu đồ Excel `XSSFChart`, `MustChangePasswordFilter`) và ngưỡng JaCoCo hiện hành.
- **File AI sinh/sửa:**
  - `doc/doi-tuong-va-pham-vi-nghien-cuu.md` (mới)
  - `doc/ban-cam-ket-buoc-3-metric.md` (cập nhật)
  - `logsAI/ai-usage-log.md` (cập nhật)
- **Kiểm chứng đã làm:**
  - Đối chiếu trực tiếp với `Role.java`, `SecurityConfig.java`, `ScopeAuthorizationServiceImpl.java`, `MustChangePasswordFilter.java`, `MongoConfig.java`, `pom.xml`, `.github/workflows/ci.yml`, các controller (`FacultyController`, `ProgramVersionController`, `CourseController`, `SyllabusController`, `SyllabusChapterController`, `CloPiLinkController`, `TermController`, `AssessmentController`, `ImportBatchController`, `ReportController`, `AnalyticsController`, `TraceController`), các service/engine (`CourseCloCalculationEngine`, `ProgramOutcomeCalculationEngine`, `CalculationServiceImpl`, `ReportServiceImpl`, `AssessmentAlignmentServiceImpl`, `AssessmentChapterCoverageEvaluator`, `StudentImportHelper`, `SectionImportHelper`, `EnrollmentImportHelper`, `ProgramImportServiceImpl`, `SyllabusImportServiceImpl`, `MatrixExcelExporter`), cùng các ADR `0016`, `0017`, `0018` và `doc/database_import.js` / `doc/phan-quyen.md`.
  - Quét kiểm tra không còn sót thuật ngữ cũ (`PROGRAM_MANAGER`, `QA Officer`, `QA_OFFICER`, `/assign-pm`, `/unassign-pm`, `/transfer-pm`, `/score-template`, `độ lệch chuẩn`, `min/max`) trong hai tài liệu đích và kiểm tra `git status`.
  - Lưu ý chưa kiểm chứng bên ngoài repo: thông tin `TailwindCSS` ở Frontend thuộc repo `LMS-UI`, cần sinh viên đối chiếu thêm bên `LMS-UI`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** đã commit và push nhánh `feat/unify-syllabus-clo-chapter-import`, chuẩn bị mở PR về `main`.

---

## Phiên #80 — 2026-12-10: Gộp import CLO và Chương học vào luồng import đề cương (Excel 2 sheet / CSV 2 tệp)

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Antigravity, Gemini 4 Neon (High)
- **Mục tiêu:** Gộp chức năng import danh sách chương học vào luồng import đề cương (CLO), bắt buộc nhập đồng thời cả CLO và Chương học gán CLO qua 1 tệp Excel `.xlsx` 2 sheet (`CLOs`, `Chapters`) hoặc 2 tệp `.csv` (`file` + `chaptersFile`); áp dụng ràng buộc gán CLO 2 chiều (mỗi chương phải có ≥ 1 CLO và mọi CLO đều phải thuộc ≥ 1 chương); gỡ bỏ 2 endpoint import chương riêng lẻ (`/api/v1/syllabi/{syllabusId}/chapters/import-template`, `/api/v1/syllabi/{syllabusId}/chapters/import`), chỉ giữ `GET /api/v1/syllabi/{syllabusId}/chapters`.
- **File AI sinh/sửa/xóa:**
  - Nguồn chính:
    - `src/main/java/com/hcmute/lms/lmsapi/repository/AssessmentRepository.java` (thêm `findBySyllabusId`)
    - `src/main/java/com/hcmute/lms/lmsapi/dto/SyllabusCsvImportResponse.java` (thêm `chapterCount`, `chapters`)
    - Xóa `src/main/java/com/hcmute/lms/lmsapi/dto/SyllabusChapterImportResponse.java`
    - `src/main/java/com/hcmute/lms/lmsapi/controller/SyllabusChapterController.java` (chỉ giữ `GET /api/v1/syllabi/{syllabusId}/chapters`)
    - `src/main/java/com/hcmute/lms/lmsapi/service/SyllabusChapterService.java`
    - `src/main/java/com/hcmute/lms/lmsapi/service/impl/SyllabusChapterServiceImpl.java`
    - `src/main/java/com/hcmute/lms/lmsapi/controller/SyllabusController.java` (thêm `part=clos|chapters` cho CSV template, hỗ trợ `xlsx` 2 sheet, thêm `@RequestPart(value = "chaptersFile", required = false)` ở `/import` và `/import/preview`)
    - `src/main/java/com/hcmute/lms/lmsapi/service/SyllabusImportService.java`
    - `src/main/java/com/hcmute/lms/lmsapi/service/impl/SyllabusImportServiceImpl.java` (import gộp 2 sheet/2 tệp, validate 2 chiều CLO–Chương, upsert chương giữ nguyên `_id`, chặn xóa chương đang gắn bài đánh giá)
  - Test:
    - `src/test/java/com/hcmute/lms/lmsapi/service/impl/SyllabusImportServiceImplTest.java`
    - `src/test/java/com/hcmute/lms/lmsapi/service/impl/SyllabusChapterServiceImplTest.java`
    - `src/test/java/com/hcmute/lms/lmsapi/controller/ProgramAndSyllabusImportIntegrationTest.java`
    - `src/test/java/com/hcmute/lms/lmsapi/controller/SyllabusChapterImportIntegrationTest.java`
  - Tài liệu & log:
    - `doc/adr/0019-gop-import-clo-va-chuong-de-cuong.md` (mới)
    - `doc/ban-cam-ket-buoc-3-metric.md`
    - `doc/doi-tuong-va-pham-vi-nghien-cuu.md`
    - `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - Chạy `.\mvnw.cmd -B -ntp test "-Dtest=SyllabusImportServiceImplTest,SyllabusChapterServiceImplTest"`: `Tests run: 9, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.
  - Chạy `.\mvnw.cmd -B -ntp verify` với `MONGODB_URI=mongodb://localhost:27019/learning_outcomes?replicaSet=rs0` (container `mongo:8.0` replica set `rs0` tạm nạp `doc/database_import.js` do container `lms-mongo` cục bộ ở cổng `27018` đang dùng schema validator cũ trước ADR 0017): `Tests run: 1000, Failures: 0, Errors: 0, Skipped: 0`; `jacoco:check` PASS (4 gói lõi ≥ 70%); `spotless:check` 512 tệp sạch; `spotbugs:check` 0 lỗi; `pmd:cpd-check` 0 khối trùng; `BUILD SUCCESS` (05:09 min). Đã dọn container tạm `lms-mongo-verify`.
- **Lỗi/ảo giác AI tự phát hiện:** Không phát hiện lỗi logic mã mới; phát hiện môi trường Docker `lms-mongo` cục bộ cổng `27018` còn giữ schema validator `users.roles` cũ (`PROGRAM_MANAGER`/`QA`) khiến integration test fail nếu không trỏ sang MongoDB đã nạp `doc/database_import.js` mới nhất.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** đã commit và push nhánh `feat/unify-syllabus-clo-chapter-import`, chuẩn bị mở PR về `main`.

---

## Phiên #81 — 2026-12-10: Backfill `chapterIds` cho bài kiểm tra cũ và cảnh báo chương chưa bao phủ cấp lớp

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Muse Spark (OpenCode)
- **Mục tiêu:** Các bài kiểm tra tạo trước khi có tính năng chương (`Assessment.chapterIds` rỗng) cần được gán chương theo CLO tương ứng trong chương, đồng thời phát hiện lớp học mà toàn bộ bài kiểm tra không bao phủ hết chương của đề cương. Sinh viên chốt 3 quyết định: (1) rule **Overlap** `chapter.cloIds ∩ itemCloIds ≠ ∅`; (2) chỉ gán bài thuộc đề cương đã có `syllabus_chapters`, đề cương chưa có chương thì liệt kê ra; (3) không tự suy khi tạo mới, chỉ backfill DB cũ.
- **File AI sinh/sửa:**
  - `doc/migrations/backfill-assessment-chapters.js` (mới): quét `assessments`, gán chương theo Overlap, guard `$or [missing, null, size 0]` chống ghi đè bài đã gán tay, hỗ trợ `BACKFILL_DRY_RUN=1`, báo cáo đề cương chưa có chương và lớp có chương chưa bao phủ.
  - `src/main/java/com/hcmute/lms/lmsapi/dto/AssessmentAlignmentResponse.java`: thêm `uncoveredChapters`/`uncoveredChapterCount`, hằng số `CHAPTER_NOT_COVERED`, nested `ChapterBrief`.
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/AssessmentAlignmentServiceImpl.java`: thêm `SyllabusChapterRepository`, `findUncoveredChapters()` (chương đã gắn ≥ 1 CLO mà chưa bài nào trong lớp gắn vào), gắn `CHAPTER_NOT_COVERED` chỉ cho CLO thuộc chương chưa bao phủ, đề cương chưa có chương → rỗng.
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/AssessmentAlignmentServiceImplTest.java`: +2 test (chương chưa bao phủ; đề cương chưa có chương).
  - `doc/adr/0020-backfill-chapter-ids-bai-kiem-tra-cu.md` (mới), `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đo DB local (`mongosh` cổng 27018): 706 assessments (705 chưa gán), 21 chapters / 3 đề cương; 689 bài thuộc 44 đề cương chưa có chương.
  - Chạy dry-run rồi ghi thật: 16 bài thuộc đề cương `6b07083c…` được gán (`QZ1` thiếu `CLO3`, `TH1` thiếu `CLO2`, `GK`/`CK` đủ); kiểm lại DB: 17 bài có chương (gồm 1 bài gán tay giữ nguyên), 689 bài còn lại rỗng.
  - `.\mvnw.cmd -B -ntp test "-Dtest=AssessmentAlignmentServiceImplTest,AssessmentChapterCoverageEvaluatorTest"`: 10/10 pass; `spotless:apply` + `spotless:check` sạch. Lỗi biên dịch tạm trong phiên (thiếu import `AssessmentAlignmentService`, ép kiểu `int`) đã sửa.
  - Chưa chạy toàn bộ test suite/`verify`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit (nhánh `feat/unify-syllabus-clo-chapter-import`).

---

## Phiên #82 — 2026-12-10: Seed chương từ file Fintech và gán hết chương cho đề cương chưa có chương

- **Sinh viên yêu cầu:** minhat5 (theo `git config user.name`)
- **Cơ sở / công cụ / mô hình:** Muse Spark (OpenCode)
- **Mục tiêu:** Gán hết chương cho các đề cương chưa có chương nào dựa trên các file trong `doc/data/chapters_fintech/` (51 file `.xlsx`, sheet `Template`, cột `code,title,description,cloCodes`).
- **File AI sinh/sửa:**
  - `doc/migrations/seed-chapters-from-fintech-files.js` (mới): tra `cloIds` theo `cloCodes` cùng `syllabusId`, bỏ qua CLO không tồn tại/chương không còn CLO nào và báo cáo, giữ nguyên syllabus đã có chương, hỗ trợ `SEED_DRY_RUN=1`.
  - `doc/migrations/chapters-by-course.json` (mới): trích xuất từ 51 file xlsx bằng Python/openpyxl (courseCode → chapters).
  - `doc/adr/0020-backfill-chapter-ids-bai-kiem-tra-cu.md` (mục 4), `data/README.md`, `data/lms-data.archive.gz` (làm mới sau seed), `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Đối chiếu trước ghi: 46/51 course có syllabus trong DB, 43 syllabus chưa có chương, mọi `cloCodes` trong file đều tồn tại trong `clos` của syllabus tương ứng (0 CLO lạ); 3 syllabus đã có chương trùng file giữ nguyên.
  - Dry-run rồi ghi thật: tạo 279 chương (tổng 21 → 300, 0/46 syllabus thiếu chương); chạy lại `backfill-assessment-chapters.js` gán thêm 688 bài → 705/706 assessments có `chapterIds` (còn bài test `ITEST-7F902E74BC-AS-14` thuộc syllabus không có CLO/chương).
  - 5 course trong file chưa có syllabus trong DB chỉ báo cáo, không tạo dữ liệu giả: `BPLA131808`, `ENIN220210`, `INTE421010`, `POMA331107` (chưa có course), `PRSK320705` (có course, chưa có syllabus).
  - Làm mới dump `data/lms-data.archive.gz` (1.24MB) sau seed.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** commit và push cùng nhánh `feat/backfill-chapter-ids-and-uncovered-chapters` (gộp trong phiên tạo nhánh trước đó, chưa tạo PR).

### Phiên 2026-12-11 — Tạo bộ file Excel test import ma tran cau hoi ABDA433708 (15 ca bao phu chuong/CLO)

- **Nguoi yeu cau:** minhat5 (git config user.name) — bo sung chi tiet o muc Ket luan de doi chieu.
- **Phan vi:** chi tao file mau de test import bai kiem tra (AssessmentImportServiceImpl), KHONG sua ma Java, KHONG ghi DB.
- **Du lieu goc:** doc DB that (MongoDB localhost:27018, replica set rs0) tai thoi diem tao: course ABDA433708 -> syllabus 2024-v1 (6b05ae39397d72674a024979), CLO1/CLO2/CLO3/CLO6, CH1..CH8 (CH1/CH2={CLO1,CLO2,CLO6}, CH3/CH4/CH5/CH7={CLO1,CLO2,CLO3,CLO6}, CH6/CH8={CLO3,CLO6}); lop _01 co bai DRAFT Chapter1 gan CH1 items rong, lop _02 chua co bai.
- **Ket qua:** doc/data/assessment-import-tests/ gom HUONG-DAN.md + 15 file .xlsx (sheet Template chi chua bang du lieu, sheet HuongDan mo ta ca) + 15 file csv/. Ghi chu khong dat tren sheet Template de importer khong doc thanh duong du lieu (chi doc sheet dau, dong 1 la header).
- **Kiem chung:** mo lai tung .xlsx bang openpyxl va doc tung .csv; doi chieu ky vong voi AssessmentImportServiceImpl.parseAndValidate/resolveChapterIds va AssessmentChapterCoverageEvaluator (covered/comissing). Chua chay import that tren app (can dang nhap va upload thu cong) - chi kiem chung noi dung file va quy tac trong ma.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat_
- **Commit / PR:** chua commit (chi tao file trong working tree).

### Phien 2026-12-11 (2) — Gan programVersionId cho sinh vien va tinh PI/PLO theo version cua tung sinh vien

- **Nguoi yeu cau:** minhat5 (git config user.name).
- **Phan vi (chi buoc nay):** (a) them truong programVersionId vao Student/StudentResponse (schema students.programVersionId OID_N da co san trong database_import.js, khong doi validator); (b) import sinh vien chap nhan cot tuy chon programVersionId, khong khai thi suy tu cohort qua ProgramVersion.applicableCohort chi khi dung mot version ACTIVE khop (mo ho -> bao loi dong, 0 khop -> null); (c) CalculationServiceImpl gom sinh vien theo programVersionId cua chinh ho roi goi cap 3-4 rieng tung nhom — bo imgia dinh mot version toan cuc cua luot chay; programVersionId trong request gio chi con la bo loc tuy chon. Cap 1-2 giu nguyen. Sinh vien chua gan version chi co ket qua toi cap CLO.
- **File sua:** document/Student.java, dto/StudentResponse.java, 
epository/ProgramVersionRepository.java (+finder theo cohort), service/impl/StudentImportHelper.java, StudentServiceImpl.java (constructor phu cho test), CalculationServiceImpl.java, test StudentServiceImplTest.java (+1 ca gan PV) va CalculationAndReportIntegrationTest.java (gan PV vao fixture cu + 1 ca tron 2 version trong cung lop), doc/GiaiThich_CoSoDuLieu.md (muc students).
- **Kiem chung:** StudentServiceImplTest+StudentImportIntegrationTest 18/18 pass; CalculationAndReportIntegrationTest 3/3 pass (gom ca tron version moi); AnalyticsServiceImplTest+EnrollmentImportIntegrationTest+ProgramVersionServiceImplTest 63/63 pass; spotless:apply sach. Luu y: config/ExistingSectionFiller.java la file untracked co san trong working tree dang loi bien dich khong lien quan (dang sua do cua nguoi dung) — da tam di chuyen ra ngoai cay nguon de chay test roi khoi phuc nguyen trang, khong sua noi dung file nay.
- **Chua lam (cac buoc tiep theo da thong nhat o cac luot truoc):** backfill programVersionId cho sinh vien cu trong DB that (can bang anh xa cohort->version do Khoa xac nhan); snapshot vao Enrollment; bang tuong duong CLO cho sinh vien hoc lai theo syllabus moi (clo_equivalences) — chua sua code o phan nay.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat_
- **Commit / PR:** chua commit.

### Phien 2026-12-11 (3) — Doi cach nhap programVersion cho sinh vien sang ma nghiep vu programCode+programVersion

- **Nguoi yeu cau:** minhat5.
- **Van de:** ban dau import sinh vien nhan thang ObjectId programVersionId — nguoi dung khong the biet gia tri nay de dien vao file.
- **Sua:** file mau va luong import nhan programCode + programVersion (ma nguoi dung thay tren giao dien, vd 7480201 / 2024.v2); StudentImportHelper tra ProgramRepository.findByCode roi ProgramVersionRepository.findByProgramIdAndVersion de lay ObjectId luu DB. Them finder 
indByCode cho ProgramRepository. Cot programVersionId tho giu lam fallback cho import tu he thong khac; bo trong ca hai thi suy tu cohort nhu truoc. Thieu mot trong hai cot ma nghiep vu, khong tim thay ngành/version -> bao loi dong, viet tiep cac dong con lai (best-effort nhu hien tai).
- **File sua:** 
epository/ProgramRepository.java, service/impl/StudentImportHelper.java, StudentServiceImplTest.java (test moi ca ma nghiep vu), doc/GiaiThich_CoSoDuLieu.md.
- **Kiem chung:** StudentServiceImplTest 11/11 pass (clean build sau khi tam giu file ExistingSectionFiller.java loi san cua working tree roi khoi phuc nguyen trang).
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat_
- **Commit / PR:** chua commit.

### Phien 2026-12-11 (4) — Bo cot programVersionId tho khoi file import sinh vien

- **Nguoi yeu cau:** minhat5 (van co programversionid de lam gi).
- **Sua:** bo han cot programVersionId (ObjectId tho) khoi mau va luong import sinh vien — nguoi dung chi con ghi programCode + programVersion. Xoa bien doc cot, nhanh fallback va ham validateProgramVersionId trong StudentImportHelper; truong programVersionId trong CSDL/StudentResponse giu nguyen vi tang tinh toan can no lam khoa ngoai noi bo.
- **File sua:** service/impl/StudentImportHelper.java, StudentServiceImplTest.java.
- **Kiem chung:** StudentServiceImplTest 11/11 pass; StudentImportIntegrationTest 7/7 pass (chay cung lot voi test don vi, sau khi xoa stub thua).
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat_
- **Commit / PR:** chua commit.

### Phien 2026-12-11 (5) — Viet dac ta tinh PI theo lan hoc gan nhat theo mon va the he CLO

- **Nguoi yeu cau:** minhat5 (gia tri cong viec: chot nghiep vu tinh PI khi sinh vien hoc lai bang de cuong moi; hoc tre van dung `LATEST`).
- **Sua:** tao dac ta moi `doc/dac-ta-tinh-pi-theo-lan-hoc-gan-nhat-va-the-he-clo.md` — chon dung mot lan hoc gan nhat theo (sinh vien, mon) trong pham vi run, chi dung CLO/link cua dung syllabus cua lan hoc do khi tinh PI, `requiredCount` chi dem link ap dung cho tung sinh vien; cham diem mo O1-O3 can Khoa/GVHD xac nhan; chua sua ma nguon, chua doi dac ta goc §4.4/§4.6 (se dong bo khi trien khai).
- **File sua:** doc/dac-ta-tinh-pi-theo-lan-hoc-gan-nhat-va-the-he-clo.md, logsAI/ai-usage-log.md.
- **Kiem chung:** doi chieu ADR 0011/0014/0017/0018/0019 va muc 4.4-4.6 dac ta goc; tinh tay vi du muc 9 (A cu = 0.60, B moi = 0.74, hai the he cong don = 0.67) khop; rg xac nhan chua co test ca hoc lai/LATEST cho tang PI.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.

### Phien 2026-12-11 (6) — Thuc thi tinh PI theo lan hoc gan nhat theo mon (kem ADR 0021)

- **Nguoi yeu cau:** minhat5 (thuc thi dac ta phien 5).
- **Sua:** ProgramOutcomeCalculationEngine — chon dung mot lan hoc gan nhat theo (sinh vien, mon) trong pham vi run (nhan dien lan hoc bang sectionId, mon suy tu clos.courseId), chi dung CLO/link VERIFIED cua dung syllabus cua lan hoc do, requiredCount dem dung link ap dung cho tung sinh vien; lan hoc moi nhat thieu du lieu thi mon khong dong gop, khong fallback diem cu; log canh bao do phu khi syllabus da chon chua co link VERIFIED. Them ProgramOutcomeCalculationEngineTest (AC-PI-01..06: hoc lai cung de cuong, hoc lai doi de cuong cung run hai the he, hoc tre, thieu du lieu khong fallback, thieu link). Dong bo dac ta goc §4.4/§4.6 + plan F06 §4.3 + rule 02; viet ADR 0021. Khong doi schema/API; chua them truong warnings vao CalculationRunResponse (chua co nhu cau UI).
- **File sua:** service/impl/ProgramOutcomeCalculationEngine.java, service/impl/ProgramOutcomeCalculationEngineTest.java (moi), doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md, doc/plan/F06-do-luong.md, .claude/rules/02-domain-invariants.md, doc/adr/0021-tinh-pi-theo-lan-hoc-gan-nhat-theo-mon.md, logsAI/ai-usage-log.md.
- **Kiem chung:** test moi 4/5 do truoc khi sua (dung lo cong ca hai the he), sua xong 5/5 pass; ProgramOutcomeCalculationEngineTest + CalculationAndReportIntegrationTest 8/8 pass; `./mvnw verify` BUILD SUCCESS (toan bo test + Spotless/SpotBugs/CPD/JaCoCo) tren cay da tam tach file ExistingSectionFiller.java co san trong working tree roi khoi phuc nguyen trang (3 canh bao SpotBugs thuoc file do, khong thuoc dot nay). Sinh vien can doi chieu: engine nay moi chi tinh khi link da VERIFIED — du lieu link UNVERIFIED se bi bo qua (khac hanh vi truoc day chua loc verification).
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.

### Phien 2026-12-11 (7) — Gan lai khoa Kinh te (FE) + bo sung programVersionId cho toan bo sinh vien trong DB

- **Nguoi yeu cau:** minhat5 (sinh vien moi gan sai khoa, can gan lai dung ma Khoa Kinh te va gan them phien ban CTDT hien co).
- **Sua:** chi thao tac du lieu (khong sua code): (a) 213 sinh vien moi ma 24110016..24110228 cohort K24 dang co facultyId la khong ton tai trong faculties -> $set facultyId = FE (Khoa Kinh te) + programVersionId; (b) ca 238 sinh vien (ke ca 25 cu da dung FE gom 15 K24 + 10 K22) -> $set programVersionId = FINTECH 2024.v2 (ACTIVE, applicableCohort K24) — theo lua chon cua nguoi dung "Ca 238 SV gan PV". Du lieu truoc: FE=25, faculty la=213, co PV=0. Sau: FE=238, faculty la=0, co PV=238, chua co PV=0. Enrollments giu nguyen 8022 (khong dung). Script mongosh tam (fix-all-students-fe-pv.js, chay dry-run truoc, APPLY sau, chay lai lan 2 matched=0 — idempotent); khong doi validator CSDL.
- **File sua:** MongoDB learning_outcomes.students (238/$set facultyId+programVersionId), logsAI/ai-usage-log.md. Khong sua file code nao.
- **Kiem chung:** mongosh truoc/sau (FE 25->238, la 213->0, PV 0->238); chay lai APPLY lan 2 matched=0 modified=0; enrollments van 8022; test lien quan sau gan ProgramOutcomeCalculationEngineTest+CalculationAndReportIntegrationTest+StudentServiceImplTest 19/19 pass. Luu y can doi chieu: 10 SV cohort K22 (22110001..10) nay cung gan PV 2024.v2 (applicableCohort=K24) theo lua chon cua nguoi dung — neu Khoa xac nhan K22 thuoc PV khac thi can gan lai rieng nhom nay.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit (chi du lieu DB local, khong co thay doi code de commit).

### Phien 2026-12-12 (1) - Bo hoan toan verification va gop confirm-import vao /import (ADR 0022)

- **Nguoi yeu cau:** minhat5 (yeu cau bo luon verification, sua DB xoa cac truong lien quan, gop confirm-import).
- **Sua:**
  - Xoa 5 class: `Verification`, `VerificationStatus`, `VerificationResponse`, `VerificationMapper`, `VerificationMapperImpl`.
  - Go field `verification` / `verificationStatus` khoi 6 document (`ProgramVersion`, `Plo`, `Pi`, `Syllabus`, `Clo`, `CloPiLink`), 9 DTO, 6 mapper, `DemoDataSeeder` va 4 service CRUD (`ProgramVersionServiceImpl`, `PloServiceImpl`, `PiServiceImpl`, `CloPiLinkServiceImpl`).
  - Trong `ProgramOutcomeCalculationEngine`: bo dieu kien loc `link.getVerification().getStatus() == VerificationStatus.VERIFIED`.
  - Trong `ProgramImportService` / `ProgramImportServiceImpl` / `ProgramVersionController` va `SyllabusImportService` / `SyllabusImportServiceImpl` / `SyllabusController`: xoa endpoint `/confirm-import`, chuyen `/import/preview` sang stateless (khong ghi DB), va trong `/import` (`@Transactional`) tu dong archive cac phien ban `ACTIVE`/`CONFIRMED` cu.
  - Cap nhat `doc/database_import.js` (xoa `VERIFICATION`, bo `verification` khoi `$jsonSchema` va `required`), `doc/GiaiThich_CoSoDuLieu.md`, tao `doc/adr/0022-bo-verification-va-confirm-import.md`, va cap nhat 9 file test.
- **Kiem chung:** `spotless:check` pass (519 files). `spotbugs:check` khong co loi o cac file vua sua (chi con 3 canh bao san co o `ExistingSectionFiller.java`). Unit test `ProgramImportServiceImplTest`, `SyllabusImportServiceImplTest`, `ProgramOutcomeCalculationEngineTest`, `SyllabusDetailEnrichmentTest` pass. Full `./mvnw test` (1029 tests) fail cac integration test ket noi `localhost:27018` do MongoDB dang chay validator `$jsonSchema` cu (`roles` chi cho `PROGRAM_MANAGER`, `QA`, chua cap nhat theo `doc/database_import.js`).
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.

### Phien 2026-12-12 (2) - Chuan hoa du lieu import mau trong doc/data theo flow hien tai

- **Nguoi yeu cau:** minhat5 (sua lai cac data import cho dung voi flow hien tai).
- **Sua:**
  - Gop 51 cap `doc/data/syllabi_fintech/syllabus_*.xlsx` va `doc/data/chapters_fintech/chapters_*.xlsx` thanh 51 file Excel 2 sheet (`CLOs` va `Chapters`) dung chuan ADR 0019; tu dong gan 5 CLO con thieu vao chuong cuoi (`diba331210` `CLO6`, `dmsy233208` `CLO4`, `emet230606` `CLO2`, `poma331107` `CLO4`, `poma331310` `CLO4`), xoa thu muc `doc/data/chapters_fintech/`.
  - Tach anh xa CLO-PI ra 51 file `doc/data/clo_pi_links_fintech/clo_pi_links_*.xlsx` (`cloCode,piCode,linkWeight`).
  - Cap nhat 2 bo mau o goc `doc/data/` (`syllabus_abda433708`, `syllabus_apcm220307` `.xlsx`/`.csv`, kem `chapters_*.csv` va `clo_pi_links_*.csv`).
  - Chuyen `doc/data/program_version_fintech.xlsx` sang 2 sheet `PLOs` va `PIs`.
  - Cap nhat `termCode` trong `doc/data/sections_fintech_2026_hk1.csv` & `.xlsx` tu `2026-HK1` sang `2026-2027-HK1` theo ADR 0018.
- **Kiem chung:** Chay script Python kiem tra toan bo 53 file `.xlsx` de cuong (du 2 sheet, 0 CLO trung/chua gan chuong/vuot do dai), 51 file `.xlsx` + 2 `.csv` lien ket CLO-PI, `program_version_fintech.xlsx` (9 PLO, 27 PI, tong `piWeight = 1.0`), `sections_fintech_2026_hk1` (`termCode = 2026-2027-HK1`). Khong chay Maven vi chi sua du lieu mau trong `doc/data/`.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.

### Phien 2026-12-15 (5) - Lam giau du lieu before/after de doc cua audit SCORE_UPDATE

- **Nguoi yeu cau:** minhat5 (yeu cau khi sua diem thi luu `before`/`after` bang cac truong de doc thay vi chi co ObjectId de day len giao dien).
- **Sua:**
  - Cap nhat `ImportBatchConfirmProcessor.java`: inject them `StudentRepository`, `CloRepository`, `UserRepository`; loc chi dua cac o thuc su doi diem (`modified == true`) vao `pendingChanges` (toi da 200 o); nap batch 1 luot (khong N+1) va bo sung ngu canh chung (`sectionCode`, `assessmentCode`, `assessmentName`, `fileName`) cung cac truong de doc cho tung dong trong `changes[]` (`studentCode`, `studentName`, `itemCode`, `cloCode`, `rawScore`, `maxScore`, `updatedByName`) ben canh cac `*Id` truy vet ky thuat.
  - Tao unit test `ImportBatchConfirmProcessorTest.java` (2 ca: ghi dung 1 dong thuc su doi diem kem truong de doc; va bo qua truy van Student/Clo/User khi khong co o nao doi diem).
  - Cap nhat `ImportBatchServiceImplTest.java` (bo sung mock `CloRepository` va truyen 3 repository moi vao `ImportBatchConfirmProcessor`).
  - Cap nhat `ImportBatchOverwriteIntegrationTest.java` (kiem tra `before` chua `sectionCode`, `assessmentCode` va `changes[0]` chua `studentCode`, `itemCode`).
- **Kiem chung:** `./mvnw.cmd spotless:apply spotless:check` dat `BUILD SUCCESS` (539 files clean); `./mvnw.cmd clean test "-Dtest=ImportBatchConfirmProcessorTest,ImportBatchServiceImplTest"` dat `BUILD SUCCESS` (11/11 pass, 0 failures, 0 errors, 0 skipped); `./mvnw.cmd pmd:cpd-check` dat `BUILD SUCCESS`. Chua chay `ImportBatchOverwriteIntegrationTest` vi can MongoDB replica set.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit (nhanh `feat/human-readable-score-audit-log`).
### Phien 2026-12-15 (4) - Bo trang thai TermStatus.SCORE_LOCKED, chi giu OPEN/CLOSED de chan mo lop va ghi danh

- **Nguoi yeu cau:** minhat5 (ban dau yeu cau cho phep sua diem khi `term` da `CLOSED`, sau do yeu cau bo luon `SCORE_LOCKED` cua `term`, chi dung `OPEN`/`CLOSED` de chan ghi danh va mo lop).
- **Sua:**
  - Go `SCORE_LOCKED` khoi `TermStatus.java` (chi con `OPEN`, `CLOSED`); cap nhat Javadoc o `Term.java`, `SectionResponse.java`, `TermStatusUpdateRequest.java`.
  - Cap nhat `TermServiceImpl.java`: bo dieu kien bat buoc `reason` khi chuyen `SCORE_LOCKED -> OPEN`.
  - Cap nhat `ScoreModificationGuard.java` va `ImportBatchServiceImpl.java`: bo kiem tra trang thai hoc ky va bo phu thuoc `TermRepository` khi nhap/sua diem (van giu chan theo `SectionStatus.LOCKED` va `AssessmentStatus`).
  - Tao unit test `ScoreModificationGuardTest.java` (4 ca) va cap nhat `ImportBatchServiceImplTest`, `TermServiceImplTest`, `EnrollmentServiceImplTest`, `SectionServiceImplTest`, `TermValidationTest`.
  - Cap nhat 8 integration test: `EnrollmentImportIntegrationTest`, `EnrollmentIntegrationTest`, `SectionIntegrationTest`, `TermIntegrationTest`, `ImportBatchConfirmIntegrationTest`, `ImportBatchValidateIntegrationTest`, `ImportBatchOverwriteIntegrationTest`, `ImportBatchUploadIntegrationTest`.
  - Dong bo `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md`, `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `doc/plan/F05b-nhap-diem.md`, `doc/ban-cam-ket-buoc-3-metric.md`.
- **Kiem chung:** `git grep -n "SCORE_LOCKED" -- src/` chi con `SECTION_SCORE_LOCKED`; `./mvnw.cmd spotless:apply spotless:check test-compile test "-Dtest=ScoreModificationGuardTest,ImportBatchServiceImplTest,TermServiceImplTest,EnrollmentServiceImplTest,SectionServiceImplTest,TermValidationTest"` dat `BUILD SUCCESS` (Spotless 539 files clean, 66/66 pass, 0 failures, 0 errors, 0 skipped); `spotbugs:check` khong co loi nao trong file vua sua (chi bao 3 `URF_UNREAD_PUBLIC_OR_PROTECTED_FIELD` co san tai `ScoreImportIntegrationBase.java`: `adminToken`, `otherLecturerToken`, `withdrawn`). Chua chay integration test vi can MongoDB replica set.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit (nhanh `feat/allow-score-entry-on-closed-term`).
### Phien 2026-12-15 (1) - Bo chieu phan tich da chieu theo khoa (AnalyticsDimension.COHORT)

- **Nguoi yeu cau:** minhat5 (yeu cau bo phan tich da chieu theo khoa).
- **Sua:**
  - Go gia tri `COHORT` khoi `AnalyticsDimension.java`, cap nhat Javadoc tu 7 chieu con 6 chieu.
  - Xoa `CohortAnalyticsBuilder.java`; giu lai `CohortAnalyticsSupport.java` (cap nhat Javadoc) va `AnalyticsQueryRequest.cohorts` (cap nhat Javadoc `programVersionId`) do van phuc vu `CURRICULUM_CLASSIFICATION` (`PLO_CATEGORY`) va `STUDENT`.
  - Cap nhat `AnalyticsScopeResolver.java`: bo nhanh chan `LECTURER` cho `AnalyticsDimension.COHORT` va don gian hoa `selectBestRunForRequest` chi con kiem tra `CURRICULUM_CLASSIFICATION` + `PLO_CATEGORY`.
  - Cap nhat `AnalyticsServiceImplTest.java` va `AnalyticsControllerIntegrationTest.java`: chuyen cac test pham vi/chon run dung chung sang `CURRICULUM_CLASSIFICATION` + `PLO_CATEGORY`, xoa cac test rieng cua chieu `COHORT`, bo sung test xac nhan `dimension=COHORT` bi tu choi `400 Bad Request`.
  - Dong bo tai lieu `doc/plan/F07-bao-cao-truy-vet.md`, `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`, `doc/phan-quyen.md` (tu 7 chieu sang 6 chieu, bo chieu `COHORT`).
- **Kiem chung:** Grep `src/` khong con tham chieu `AnalyticsDimension.COHORT` hay `CohortAnalyticsBuilder`; `./mvnw.cmd spotless:apply` va `spotless:check` (537 files) dat BUILD SUCCESS; `./mvnw.cmd test "-Dtest=AnalyticsServiceImplTest,AnalyticsResultFilterTest,ExcelExportersTest"` dat 50/50 pass (0 failures, 0 errors, 0 skipped); `./mvnw.cmd test-compile` dat BUILD SUCCESS. Chua chay integration test (`AnalyticsControllerIntegrationTest`) vi can MongoDB replica set tai `localhost:27018`.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.


### Phien 2026-12-15 (2) - Bo 2 chieu phan tich ASSESSMENT_COMPONENT va CURRICULUM_CLASSIFICATION

- **Nguoi yeu cau:** minhat5 (yeu cau bo tinh toan theo thanh phan danh gia va theo phan loai CTDT).
- **Sua:**
  - Go `ASSESSMENT_COMPONENT` va `CURRICULUM_CLASSIFICATION` khoi `AnalyticsDimension.java`, cap nhat Javadoc tu 6 chieu con 4 chieu (`TIME_TERM`, `COURSE_SECTIONS`, `COURSE_LECTURER`, `STUDENT`).
  - Xoa 4 class khong con dung: `CurriculumClassificationType.java`, `AssessmentComponentAnalyticsBuilder.java`, `CurriculumClassificationAnalyticsBuilder.java`, `CohortAnalyticsSupport.java`.
  - Cap nhat `AnalyticsQueryRequest.java`: go `assessmentTypes` va `classificationType` (giu lai `cohorts` cho `STUDENT`).
  - Don dep `AnalyticsMatrixSupport.java`: bo dieu kien loai tru `CURRICULUM_CLASSIFICATION`, xoa 3 helper (`buildCloToCourseMapByIds`, `buildStudentToCohortMapByIds`, `buildAssessmentTypeMapByIds`) va 3 repository khong con dung (`cloRepository`, `assessmentRepository`, `studentRepository`).
  - Don dep `AnalyticsScopeResolver.java`: bo nhanh kiem tra `ASSESSMENT_COMPONENT`, `CURRICULUM_CLASSIFICATION` va bo `selectBestRunForRequest` / `coversRequestedCohorts`.
  - Cap nhat `AnalyticsServiceImplTest.java`, `AnalyticsResultFilterTest.java`, `AnalyticsControllerIntegrationTest.java`: chuyen cac test pham vi chung sang `TIME_TERM`, xoa test rieng cua 2 chieu da go, mo rong test kiem tra 3 chieu da bo (`COHORT`, `ASSESSMENT_COMPONENT`, `CURRICULUM_CLASSIFICATION`) deu tra `400 Bad Request`.
  - Dong bo `doc/plan/F07-bao-cao-truy-vet.md`, `doc/de-van-dap/f07-bao-cao-phan-tich-da-chieu.md`, `doc/phan-quyen.md` (6 chieu -> 4 chieu).
- **Kiem chung:** Grep `src/` chi con duy nhat 2 dong trong `testRemovedDimensionsReturnBadRequest` cua `AnalyticsControllerIntegrationTest.java`; `./mvnw.cmd spotless:apply` va `spotless:check` (533 files) dat BUILD SUCCESS; `./mvnw.cmd test "-Dtest=AnalyticsServiceImplTest,AnalyticsResultFilterTest,ExcelExportersTest"` dat 38/38 pass (0 failures, 0 errors, 0 skipped); `./mvnw.cmd test-compile` dat BUILD SUCCESS. Chua chay `AnalyticsControllerIntegrationTest` vi can MongoDB replica set tai `localhost:27018`.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.

### Phien 2026-12-15 (3) - Hoan tat dong bo Javadoc, tai lieu, ADR 0023 va kiem tra tinh sau khi bo 3 chieu phan tich

- **Nguoi yeu cau:** minhat5 (tiep tuc hoan tat viec bo 2 chieu phan tich theo CTDT `CURRICULUM_CLASSIFICATION` va bai danh gia `ASSESSMENT_COMPONENT`).
- **Sua:**
  - Cap nhat Javadoc so chieu trong `AnalyticsController.java` (5 -> 4), `AnalyticsService.java` (5 -> 4), `AnalyticsMatrixResponse.java` (bo nhac "cac khoa" / "nhom danh muc") va `@DisplayName` trong `AnalyticsServiceImplTest.java` (5 -> 4).
  - Go truong `plo1` va import `Plo` khong con duoc doc trong `AnalyticsControllerIntegrationTest.java` (phat hien qua SpotBugs `URF_UNREAD_FIELD`, van giu `fixtures.plo(programVersion, "PLO1");`).
  - Dong bo `doc/sdd/02-component.md` (so file `service/service.impl` `33 / 77` -> `33 / 73`, `enums` `31` -> `30`, 7 Strategy builders -> 4 Strategy builders, bo `CohortAnalyticsSupport`) va `doc/ban-cam-ket-buoc-3-metric.md` (mo ta thong ke ma tran da chieu tu 7 chieu -> 4 chieu).
  - Tao `doc/adr/0023-bo-ba-chieu-phan-tich-da-chieu.md` ghi lai quyet dinh bo `COHORT`, `ASSESSMENT_COMPONENT`, `CURRICULUM_CLASSIFICATION`.
- **Kiem chung:** Grep `src/` chi con 2 dong trong `testRemovedDimensionsReturnBadRequest` cua `AnalyticsControllerIntegrationTest.java`; `./mvnw.cmd spotless:apply spotless:check test-compile test "-Dtest=AnalyticsServiceImplTest,AnalyticsResultFilterTest,ExcelExportersTest"` dat `BUILD SUCCESS` (38/38 pass, 0 failures, 0 errors, 0 skipped); `./mvnw.cmd spotless:check spotbugs:check pmd:cpd-check` dat `BUILD SUCCESS` (Spotless 533 files clean, SpotBugs 0 bugs / 0 errors, PMD CPD pass). Chua chay `AnalyticsControllerIntegrationTest` vi can MongoDB replica set.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.


### Phien 2026-12-16 (1) - Tu dong tinh muc dat CLO bai kiem tra khi import diem (ADR 0024)

- **Nguoi yeu cau:** minhat5 (yeu cau tu dong tinh muc do dat CLO cua bai kiem tra ngay khi import diem, tach sang collection rieng 9 truong loi, bo `ASSESSMENT_CLO` khoi `CalculationRun` va hien thi san trong bai kiem tra).
- **Cong cu / mo hinh:** Antigravity (Gemini 4 Neon).
- **Sua / Tao moi:**
  - Enums: `ResultLevel.java` (bo `ASSESSMENT_CLO`), `AggregateScopeType.java` (bo `ASSESSMENT`), `ResultInputSourceType.java` (them `ASSESSMENT_CLO_RESULT`).
  - Document & Repository: `AssessmentCloResult.java` (9 truong loi), `AssessmentAttainmentSummary.java`, `Assessment.java` (them `attainmentSummary`), `AssessmentCloResultRepository.java`.
  - Engine & Processor: `CourseCloCalculationEngine.java` (`computeAssessmentCloAttainment` + `computeLevel2CourseClo` nhan `AssessmentCloResult`), `AssessmentAttainmentProcessor.java`, `ImportBatchConfirmProcessor.java` (goi tinh tu dong sau khi ghi diem), `CalculationServiceImpl.java` (doc `assessment_clo_results` co fallback cho bai cu), `CalculationQueryHelper.java`, `DashboardSummaryResponse.java`.
  - DTO / Mapper / API / Trace: `AssessmentAttainmentSummaryResponse.java`, `AssessmentCloResultResponse.java`, `AssessmentAttainmentPageResponse.java`, `AssessmentCloResultTraceResponse.java`, `AssessmentResponse.java`, `AssessmentMapper.java`, `AssessmentMapperImpl.java`, `AssessmentQueryAssembler.java`, `AssessmentAttainmentQueryHelper.java`, `AssessmentService.java`, `AssessmentServiceImpl.java`, `AssessmentController.java` (`GET /assessments/{id}/attainment`, `GET /sections/{sectionId}/assessments/{assessmentId}/attainment`), `TraceService.java`, `TraceServiceImpl.java`, `TraceController.java` (`GET /trace/assessment-clo-results/{id}`).
  - Tai lieu & Schema: `doc/database_import.js` (26 collections, `RESULT_LEVELS = ['CLO', 'PI', 'PLO']`), `doc/adr/0024-tu-dong-tinh-clo-bai-kiem-tra-khi-import-diem.md`, `.claude/rules/02-domain-invariants.md`, `CLAUDE.md`, Javadoc `CalculationController.java`, `StudentResult.java`, `AnalyticsQueryRequest.java`.
  - Tests: `CourseCloCalculationEngineTest.java`, `DashboardSummaryTest.java`, `ImportBatchConfirmProcessorTest.java`, `AssessmentCloEnrichmentTest.java`, `ImportBatchServiceImplTest.java`, `CalculationAndReportIntegrationTest.java`, `ImportBatchConfirmIntegrationTest.java`, `ImportBatchOverwriteIntegrationTest.java`.
- **Kiem chung:**
  - `.\mvnw.cmd -B spotless:apply spotless:check test-compile spotbugs:check test "-Dtest=CourseCloCalculationEngineTest,ProgramOutcomeCalculationEngineTest,DashboardSummaryTest,ImportBatchConfirmProcessorTest,ImportBatchServiceImplTest,AssessmentCloEnrichmentTest,AssessmentCoverageCalculatorTest,AssessmentChapterCoverageEvaluatorTest,AssessmentItemValidatorTest"`: Spotless 544/544 clean, SpotBugs 0 bugs / 0 errors; 42/43 pass (1 fail o assertion so thuc `0.6` vs `0.6000000000000001` trong `CourseCloCalculationEngineTest`, da sua sang `isCloseTo(0.6, within(1e-9))`).
  - `.\mvnw.cmd -B spotless:check test "-Dtest=CourseCloCalculationEngineTest"`: `BUILD SUCCESS`, 4/4 pass (0 failures, 0 errors, 0 skipped).
  - `.\mvnw.cmd -B spotless:check spotbugs:check pmd:cpd-check test "-Dtest=CalculationAndReportIntegrationTest,ImportBatchConfirmIntegrationTest,ImportBatchOverwriteIntegrationTest"`: Spotless 544/544 clean, SpotBugs 0 bugs / 0 errors, PMD CPD pass, `CalculationAndReportIntegrationTest` pass (3/3); phat hien fixture `ScoreImportIntegrationBase` chua luu `Clo` tuong ung voi `cloId` gia -> da bo sung luu `Clo` (`defaultPassThreshold = 0.5`) va chay lai `ImportBatchConfirmIntegrationTest,ImportBatchOverwriteIntegrationTest`: `BUILD SUCCESS`, 19/19 pass (0 failures, 0 errors, 0 skipped).
  - Da migrate MongoDB cuc bo `learning_outcomes` (`doc/database_import.js` + script tam ngoai repo): 750 bai `SCORE_ENTERED` co `attainmentSummary`, 109.739 `assessment_clo_results`, 100.639 `CLO` remap sang `ASSESSMENT_CLO_RESULT`, da xoa 346.060 `student_results` va 9.935 `aggregate_results` co `level = 'ASSESSMENT_CLO'`.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.

### Phien 2026-12-16 (2) - Dong bo `studentPassed` tren trang diem va bo `targetPassRate` o PI (Schema v0.7)

- **Nguoi yeu cau:** minhat5 (bo sung trang thai Dat/Chua dat `studentPassed` tren `GET /api/v1/assessments/{id}/scores` va ra soat dong bo DTO PLO/PI theo Schema v0.7).
- **Cong cu / mo hinh:** Antigravity (Gemini 4 Neon).
- **Sua:**
  - `AssessmentCloResultRepository.java`: them batch query `findBySectionIdAndAssessmentIdAndStudentIdIn`.
  - `AssessmentScorePageResponse.java`: them `Map<String, Boolean> studentPassed` voi `@JsonInclude(ALWAYS, content = ALWAYS)` de giu nguyen gia tri `null`; giu overload 3 tham so `of(...)` tuong thich nguoc.
  - `AssessmentScoreQueryHelper.java`: gom `studentIds` cua trang hien tai, truy van batch 1 lan (khong N+1) va tong hop `true` (dat het CLO) / `false` (co >= 1 CLO chua dat) / `null` (thieu du lieu hoac chua co ket qua); dung `putStudentPassed(...)` (void) de dat SpotBugs `NP_BOOLEAN_RETURN_NULL`.
  - Go `targetPassRate` con sot o `Pi.java`, `PiRequest.java`, `PiResponse.java`, `PiMapperImpl.java`, `PiServiceImpl.java` va cap nhat Javadoc `DemoDataSeeder.java`. (`Plo` da co `passThreshold` va khong con `targetPassRate`.)
  - Cap nhat / bo sung test: `AssessmentScorePageEnrichmentTest.java`, `ImportBatchUploadIntegrationTest.java`, `ProgramIntegrationTest.java`, `ApiContractIntegrationTest.java`, `DemoDataSeederTest.java`, `F02ValidationTest.java`, `PiServiceImplTest.java`.
- **Kiem chung:**
  - `.\mvnw.cmd -B spotless:apply spotless:check test-compile spotbugs:check`: Spotless 544/544 clean, SpotBugs 0 bugs / 0 errors (sau khi sua `NP_BOOLEAN_RETURN_NULL`).
  - `.\mvnw.cmd -B spotless:apply spotless:check pmd:cpd-check test "-Dtest=AssessmentScorePageEnrichmentTest,F02ValidationTest,PiServiceImplTest,ImportBatchUploadIntegrationTest#scores_studentPassedReflectsPassFailInsufficientAndEmpty"`: `BUILD SUCCESS`, Spotless 544/544 clean, PMD CPD pass, 32/32 pass (0 failures, 0 errors, 0 skipped).
  - Full suite `.\mvnw.cmd spotless:apply test` (997 tests): **8 failures, 208 errors** do moi truong cuc bo (khong phai do thay doi lan nay):
    - MongoDB test tai `localhost:27018` co `$jsonSchema` cu cho `users.roles` chi cho phep `["ADMIN","PROGRAM_MANAGER","LECTURER","QA"]`, tu choi `DEAN`/`VICE_DEAN` (`WriteError code=121`).
    - `XlsxCsvConverterTest.docDataXlsxMatchesCsvFiles`: `doc/data` dang bi xoa san trong working tree.
- **Sinh vien da sua/ra soat:** _cho sinh vien ra soat (IBS/IT cho dien)_
- **Commit / PR:** chua commit.

### 2026-12-16 — Gán Khoa bắt buộc khi tạo/cập nhật/import user (DEAN, VICE_DEAN, LECTURER) & bỏ chức năng phân công cán sự ở Khoa
- **Sinh viên yêu cầu:** `minhat5` (chờ xác nhận IBS/IT)
- **Công cụ / mô hình:** Antigravity (Gemini 4 Neon)
- **Phạm vi / yêu cầu:** Bắt buộc gán `facultyId` cho `DEAN`, `VICE_DEAN`, `LECTURER` ngay từ lúc tạo/cập nhật/import người dùng (hỗ trợ lọc danh sách giảng viên theo Khoa khi phân công biên soạn đề cương qua `GET /api/v1/sections/lecturers?facultyId=...`); bỏ các API phân công cán sự trùng lặp trên Khoa (`/api/v1/faculties/{facultyId}/managers`, `/api/v1/faculties/transfer-manager`).
- **File AI sinh/sửa:**
  - `Role.java`, `CreateUserRequest.java`, `UpdateUserRequest.java`, `User.java`, `UserResponse.java`, `UserMapperImpl.java`
  - `UserServiceImpl.java` (validate `facultyId` qua `resolveAndValidateFacultyId`, giữ ADMIN Guards trước kiểm tra Khoa, tăng `tokenVersion` khi đổi Khoa), `UserImportHelper.java` (bắt buộc `facultyCode` cho `DEAN`/`VICE_DEAN`/`LECTURER`, cập nhật template CSV)
  - `FacultyController.java`, `FacultyService.java`, `FacultyServiceImpl.java`, `Faculty.java`; xóa `FacultyAssignPmRequest.java` và `FacultyTransferPmRequest.java`
  - Test: `FacultyServiceImplTest.java`, `UserServiceImplTest.java`, `AdminGuardsEmpiricalChallengeTest.java`, `FacultyAndDecentralizedRbacIntegrationTest.java`, `PublicHomepageCatalogIntegrationTest.java`, `UserIntegrationTest.java`, `UserApiBoundaryIntegrationTest.java`, `AdminGuardsAndPaginationEmpiricalChallengeTest.java`
  - Tài liệu: `doc/GiaiThich_CoSoDuLieu.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd -B spotless:check test-compile spotbugs:check pmd:cpd-check`: Spotless 542/542 clean, SpotBugs 0 bugs / 0 errors (sau khi xóa biến cục bộ dư `faculty` ở `PublicHomepageCatalogIntegrationTest.java`), PMD CPD pass.
  - `.\mvnw.cmd -B test "-Dtest=AdminGuardsEmpiricalChallengeTest,UserServiceImplTest,FacultyServiceImplTest,CourseServiceImplTest"`: `BUILD SUCCESS`, 60/60 tests pass (0 failures, 0 errors, 0 skipped).
  - Chưa chạy lại integration test với MongoDB cục bộ (cần cập nhật `$jsonSchema` validator trên `localhost:27018` nếu còn schema cũ từ phiên trước).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit

### 2026-12-16 — Bắt buộc giảng viên biên soạn đề cương phải cùng Khoa với học phần
- **Sinh viên yêu cầu:** `minhat5` (chờ xác nhận IBS/IT)
- **Công cụ / mô hình:** Antigravity (Gemini 4 Neon)
- **Phạm vi / yêu cầu:** Ràng buộc ở backend `CourseServiceImpl.updateSyllabusLecturers` chỉ cho phép gán giảng viên có `facultyId` trùng với `course.facultyId`; giữ linh hoạt cho phân công giảng viên dạy lớp học phần (`SectionServiceImpl`).
- **File AI sinh/sửa:** `CourseServiceImpl.java`, `CourseServiceImplTest.java`, `doc/GiaiThich_CoSoDuLieu.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd -B spotless:apply spotless:check test-compile spotbugs:check pmd:cpd-check test "-Dtest=CourseServiceImplTest"`: `BUILD SUCCESS` — Spotless 542/542 clean, SpotBugs 0 bugs / 0 errors, PMD CPD pass, `CourseServiceImplTest` 16/16 pass (0 failures, 0 errors, 0 skipped).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit

### 2026-12-16 — Chạy bất đồng bộ lai (Hybrid Async) cho `POST /api/v1/calculation-runs` & Thu hồi lượt tính kẹt
- **Sinh viên yêu cầu:** `minhat5` (chờ xác nhận IBS/IT)
- **Công cụ / mô hình:** Antigravity (Gemini 4 Neon)
- **Phạm vi / yêu cầu:** Chuyển `POST /api/v1/calculation-runs` sang mô hình chạy nền qua `calculationTaskExecutor` kèm chờ tối đa `app.calculation.sync-wait-ms` (mặc định `5000ms`), trả `201 Created` nếu xong (`SUCCESS`/`FAILED`) hoặc `202 Accepted` (`PROCESSING`) nếu quá 5s; bổ sung cơ chế thu hồi lượt tính `PENDING`/`PROCESSING` bị treo khi khởi động (`ApplicationReadyEvent`) và định kỳ (`@Scheduled`, `app.calculation.stale-processing-minutes=30`).
- **File AI sinh/sửa:**
  - `AsyncConfig.java` (mới), `CalculationStaleRunRecovery.java` (mới)
  - `CalculationServiceImpl.java`, `CalculationController.java`, `CalculationRunRepository.java`
  - `src/main/resources/application.properties.example`, `src/test/resources/application.properties`
  - Test: `CalculationServiceImplTest.java` (mới), `CalculationStaleRunRecoveryTest.java` (mới), `CalculationControllerTest.java` (mới), `CalculationAndReportIntegrationTest.java`
  - Tài liệu: `doc/plan/F06-do-luong.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd -B spotless:check test-compile spotbugs:check pmd:cpd-check`: Spotless 547/547 clean, SpotBugs 0 bugs / 0 errors, PMD CPD pass.
  - `.\mvnw.cmd -B spotless:check test "-Dtest=CalculationServiceImplTest,CalculationStaleRunRecoveryTest,CalculationControllerTest,CourseCloCalculationEngineTest,ProgramOutcomeCalculationEngineTest"`: `BUILD SUCCESS`, 22/22 tests pass (0 failures, 0 errors, 0 skipped).
  - `CalculationAndReportIntegrationTest`: đã biên dịch sạch (chưa chạy integration test do không chạy trong lệnh đơn vị cục bộ).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit

### 2026-12-16 — Loại bỏ phạm vi đo lường theo khóa (`COHORT`) & cập nhật MongoDB validator
- **Sinh viên yêu cầu:** `minhat5` (chờ xác nhận IBS/IT)
- **Công cụ / mô hình:** Antigravity (Gemini 4 Neon)
- **Phạm vi / yêu cầu:** Loại bỏ chức năng đo lường theo khóa (`CalculationScope.COHORT`, `AggregateScopeType.COHORT`, `CalculationRunRequest.cohorts`, `filterEnrollmentsByCohort`), chỉ giữ 2 phạm vi đo lường `SECTION` và `PROGRAM`; cập nhật schema validator trong `doc/database_import.js` và áp dụng lên container `lms-mongo` (`localhost:27018`).
- **File AI sinh/sửa:** `CalculationScope.java`, `AggregateScopeType.java`, `CalculationRunRequest.java`, `PloCalculationEngine.java`, `ProgramOutcomeCalculationEngine.java`, `CalculationScopeResolver.java`, `CalculationServiceImpl.java`, `CalculationAndReportIntegrationTest.java`, `doc/database_import.js`, `doc/plan/F06-do-luong.md`, `logsAI/ai-usage-log.md`.
- **Kiểm chứng đã làm:**
  - Cập nhật validator trên `lms-mongo` (`mongodb://localhost:27018/learning_outcomes`): `calculation_runs.scope` và `aggregate_results.scope.type` chỉ còn `["SECTION","PROGRAM"]`.
  - `.\mvnw.cmd -B spotless:apply spotless:check test-compile spotbugs:check pmd:cpd-check test "-Dtest=CalculationServiceImplTest,CalculationStaleRunRecoveryTest,CalculationControllerTest,CourseCloCalculationEngineTest,ProgramOutcomeCalculationEngineTest"`: `BUILD SUCCESS`, Spotless 547/547 clean, SpotBugs 0 bugs / 0 errors, PMD CPD pass, 22/22 tests pass (0 failures, 0 errors, 0 skipped).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit

### 2026-12-16 — Bổ sung dữ liệu mức đạt CLO của từng sinh viên vào API `/scores` và `/scores/export` (Phương án 1)
- **Sinh viên yêu cầu:** `minhat5` (chờ xác nhận IBS/IT)
- **Công cụ / mô hình:** Antigravity (Gemini 4 Neon)
- **Phạm vi / yêu cầu:** Mở rộng `AssessmentScorePageResponse` với `cloColumns` (`cloId`, `cloCode`, `passThreshold`) và `studentCloAttainments` (`Map<studentId, Map<cloId, StudentCloAttainmentDto>>`) tái sử dụng trực tiếp từ `assessment_clo_results` qua truy vấn batch 1 lần theo trang hiện tại; đồng bộ bổ sung cột `<cloCode> (%)` và `<cloCode> (Kết quả)` vào export CSV/XLSX (hiển thị `-` / `Thiếu dữ liệu` / `Không áp dụng` khi thiếu dữ liệu, không xuất `0%`).
- **File AI sinh/sửa:**
  - `src/main/java/com/hcmute/lms/lmsapi/dto/score/StudentCloAttainmentDto.java` (mới)
  - `src/main/java/com/hcmute/lms/lmsapi/dto/score/AssessmentScorePageResponse.java`
  - `src/main/java/com/hcmute/lms/lmsapi/service/impl/AssessmentScoreQueryHelper.java`
  - `src/test/java/com/hcmute/lms/lmsapi/service/impl/AssessmentScorePageEnrichmentTest.java`
  - `src/test/java/com/hcmute/lms/lmsapi/controller/ImportBatchUploadIntegrationTest.java`
  - `doc/plan/F05b-nhap-diem.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd -B spotless:apply spotless:check test-compile spotbugs:check pmd:cpd-check test "-Dtest=AssessmentScorePageEnrichmentTest,ImportTemplateResponsesTest"`: `BUILD SUCCESS`, Spotless 548/548 clean, SpotBugs 0 bugs / 0 errors, PMD CPD 0 duplications, 11/11 unit tests pass (8/8 `AssessmentScorePageEnrichmentTest`, 3/3 `ImportTemplateResponsesTest`; 0 failures, 0 errors, 0 skipped).
  - `.\mvnw.cmd -B test "-Dtest=ImportBatchUploadIntegrationTest"`: chạy trên MongoDB `localhost:27018`, 19 tests run: 18 pass (bao gồm toàn bộ test `/scores` và `/scores/export`), 0 failures, 1 error có sẵn ở `authorizationOnUpload:435` do `$jsonSchema` của collection `users` trên MongoDB cục bộ chưa có `VICE_DEAN` trong enum `roles`.
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit

### 2026-12-17 — Bổ sung phân trang server-side và giới hạn payload cho 4 nhóm API
- **Sinh viên yêu cầu:** `minhat5` (chờ xác nhận IBS/IT)
- **Công cụ / mô hình:** Antigravity (Gemini 4 Neon)
- **Phạm vi / yêu cầu:**
  1. `GET /api/v1/sections/enrollments`: Phân trang chuẩn `PageResponse<StudentEnrollmentBriefResponse>` (`page=0`, `size=20..100`) và tìm kiếm `search` (MSSV/họ tên), giữ nguyên khử trùng `studentId` và fail-closed `403`.
  2. `GET /api/v1/audit-logs` & `GET /api/v1/audit-logs/{id}/score-diffs`: Loại bỏ `before.changes`/`after.changes` khỏi danh sách `audit-logs` (cả projection MongoDB lẫn mapper) và bổ sung endpoint `score-diffs` phân trang (`size` mặc định `50`, tối đa `100`) hỗ trợ lọc `search`, `cloCode`, `itemCode`.
  3. `GET /api/v1/reports/analytics`: Mở rộng phân trang cột (`page`, `size`, `totalElements`, `totalPages`, `last`) cho `COURSE_SECTIONS`, `COURSE_LECTURER` (và tùy chọn `TIME_TERM`), giữ nguyên `GET /api/v1/reports/analytics/export` xuất đầy đủ.
  4. Giới hạn mảng `errors[]` / `warnings[]` / `fieldErrors[]` tối đa `100` phần tử qua `ImportErrorLimitUtils` kèm `totalErrorCount` và `errorsTruncated` (hoặc `totalWarningCount`, `warningsTruncated`) cho các API import đồng bộ.
- **File AI sinh/sửa:**
  - `EnrollmentService.java`, `EnrollmentServiceImpl.java`, `EnrollmentController.java`
  - `AuditScoreDiffResponse.java` (mới), `AuditLogRepositoryCustomImpl.java`, `AuditLogMapperImpl.java`, `AuditLogQueryService.java`, `AuditLogQueryServiceImpl.java`, `AuditLogController.java`
  - `AnalyticsMatrixSupport.java`, `AnalyticsServiceImpl.java`, `AnalyticsQueryRequest.java`, `AnalyticsMatrixResponse.java`
  - `ImportErrorLimitUtils.java` (mới), `CsvImportResultResponse.java`, `CsvBestEffortImportSupport.java`, `FacultyServiceImpl.java`, `CourseImportResultResponse.java`, `CourseImportHelper.java`, `ProgramCourseCsvImportResponse.java`, `ProgramCourseImportHelper.java`, `ErrorResponse.java`, `GlobalExceptionHandler.java`
  - `EnrollmentServiceImplTest.java`, `AuditLogMapperUnitTest.java`, `AuditLogQueryServiceImplTest.java`, `AnalyticsServiceImplTest.java`, `ImportErrorLimitUtilsTest.java` (mới)
  - `doc/plan/F01-nguoi-dung-phan-quyen.md`, `doc/plan/F05a-hoc-ky-lop-sinh-vien.md`, `doc/plan/F07-bao-cao-truy-vet.md`, `doc/plan/00-nen-tang-chung.md`, `logsAI/ai-usage-log.md`
- **Kiểm chứng đã làm:**
  - `.\mvnw.cmd -B clean spotless:apply spotless:check test-compile spotbugs:check pmd:cpd-check test "-Dtest=EnrollmentServiceImplTest,AuditLogQueryServiceImplTest,AuditLogMapperUnitTest,AnalyticsServiceImplTest,ImportErrorLimitUtilsTest,GlobalExceptionHandlerTest"`: `BUILD SUCCESS`, Spotless 551/551 clean, SpotBugs 0 bugs / 0 errors, PMD CPD pass, 81/81 tests pass (0 failures, 0 errors, 0 skipped).
- **Sinh viên đã sửa/rà soát:** _chờ sinh viên rà soát_
- **Commit / PR:** chưa commit
# Phiên 2026-12-21: Thông báo thiếu liên kết CLO–PI

- **Sinh viên yêu cầu:** `minhat5` (chờ xác nhận IBS/IT).
- **Công cụ / mô hình:** Codex (GPT-6).
- **Yêu cầu:** Lưu thông báo thiếu liên kết CLO–PI cho người quản lý.
- **File AI tạo/sửa:** document, repository, controller, DTO, service và test `CoverageNotification*`; tích hợp vào import ghi danh và quản lý liên kết; `doc/database_import.js`, `doc/GiaiThich_CoSoDuLieu.md`, ADR 0025.
- **Kiểm chứng:** compile thành công; bộ kiểm thử ghi danh, liên kết và thông báo chạy 36 test thành công, trong đó có 2 test Spring với MongoDB tạm; sau đó chạy lại 5 test đối chiếu, bao gồm ca hai CTĐT khác khoa, đều thành công. SpotBugs 0 lỗi và PMD CPD qua sau khi tách dữ liệu test bị lặp. Script schema chạy trên MongoDB tạm; chỉ mục unique từ chối hai cảnh báo mở trùng. Các container tạm đã dừng.
- **Lỗi và sửa:** lần compile đầu bị sandbox từ chối tạo `target/classes`, chạy lại với quyền phù hợp thành công; chạy script trên một container khi nó còn khởi tạo gây xung đột tạo collection, chạy lại sau khởi tạo thành công; CPD phát hiện test lặp, đã tách phần dựng dữ liệu chung và chạy lại.
- **Giới hạn cần rà soát:** chưa kiểm thử tải và xung đột giao dịch đồng thời từ nhiều tiến trình. Đối chiếu lại dữ liệu cũ và phân công người nhận bằng API quản trị theo ADR.
- **Sinh viên đã sửa/rà soát:** chờ sinh viên rà soát.
- **Commit / PR:** chưa commit.

# Phiên 2026-12-21: Kiểm thử luồng thông báo qua API

- **Sinh viên yêu cầu:** `minhat5` (chờ xác nhận IBS/IT).
- **Công cụ / mô hình:** Codex.
- **Yêu cầu:** Kiểm thử đầu-cuối backend thông báo thiếu liên kết CLO–PI.
- **File AI tạo:** `src/test/java/com/hcmute/lms/lmsapi/controller/CoverageNotificationFlowIT.java`.
- **Kiểm chứng:** Chạy PMD CPD và bộ test liên quan trên MongoDB replica set tạm, tách khỏi database dự án: 38 test, 0 lỗi, BUILD SUCCESS. Luồng API kiểm tra ghi danh hai CTĐT, phân quyền, trạng thái đọc và xử lý khi import liên kết. Container thử nghiệm đã dừng.
- **Giới hạn:** MockMvc kiểm thử đầu-cuối backend trong tiến trình; chưa kiểm thử qua giao diện trình duyệt, tải hoặc xung đột đồng thời.
- **Sinh viên đã sửa/rà soát:** chờ sinh viên rà soát.
- **Commit / PR:** chưa commit.

### Phiên 2026-12-21 — so sánh ngưỡng đo lường

- Sinh viên yêu cầu: minhat5 (chờ xác nhận IBS/IT). Công cụ: Codex (GPT-6).
- Yêu cầu: xử lý sai số double khi xét ngưỡng và kiểm thử.
- AI sửa/tạo: `ThresholdComparison.java`, ba calculation engine, `ThresholdComparisonTest.java`, `doc/de-van-dap/f06-so-sanh-nguong.md` và nhật ký này. Sinh viên: chờ rà soát.
- Kiểm chứng: Maven chạy 19 test của ThresholdComparisonTest, CourseCloCalculationEngineTest, ProgramOutcomeCalculationEngineTest, CalculationServiceImplTest: 0 lỗi, 0 bỏ qua; `spotless:check` thành công sau khi sửa định dạng xuống dòng hai tệp mới. Chưa chạy toàn bộ test hoặc verify.
- Commit: chưa commit; sinh viên cập nhật sau khi commit.

### Phiên 2026-12-21 — cập nhật mốc phục hồi dữ liệu test

- Sinh viên yêu cầu: minhat5 (chờ xác nhận IBS/IT). Công cụ: Codex (GPT-6).
- Yêu cầu: xóa FINTECH 2025.v1 và đóng gói dữ liệu để khôi phục khi kiểm thử.
- Đã tạo dump trước và sau khi xóa tại `data/backups/`; cập nhật `data/lms-data.archive.gz` và `data/README.md`. Tệp dump đang được Git theo dõi; không push dữ liệu khi chưa rà soát quyền chia sẻ. Sinh viên: chờ rà soát.
- Kiểm chứng: transaction xóa 1 phiên bản, 9 PLO, 27 PI, 46 liên kết học phần; mongorestore bản dump vào container MongoDB độc lập thành công, không còn các bản ghi này, FINTECH 2024.v2 còn ARCHIVED. Container thử nghiệm đã xóa. Chưa kiểm thử khôi phục tệp điểm gốc ngoài MongoDB.
- Commit: chưa commit.

### Phiên 2026-12-22 — kiểm tra PI hợp lệ theo học phần

- Sinh viên yêu cầu: minhat5 (IT). Công cụ: Codex (GPT-6).
- Yêu cầu: lưu học phần của từng PI khi import chương trình, giới hạn ánh xạ CLO–PI và hiển thị PI hợp lệ trong file mẫu.
- AI sửa backend, validator, kiểm thử, tài liệu CSDL và ADR 0026; giao diện được sửa trong worktree riêng của repo LMS-UI. Sinh viên chờ rà soát; chưa commit.
- Kiểm chứng: 13 unit test và 2 integration test liên quan chạy thành công trên cơ sở MongoDB thử riêng có validator; thử lại 13 unit test sau khi thêm kiểm tra bảo vệ sheet Excel. Đã cập nhật validator cho `learning_outcomes`, kiểm tra `pis.courseIds`; đã xóa cơ sở thử do phiên này tạo. Không chạy toàn bộ bộ kiểm thử.
- Lỗi AI tự phát hiện: ban đầu trả lời nhầm hệ thống còn I/R/M vì dựa vào tài liệu cũ; đã đối chiếu lại mã và chỉnh tài liệu. Trong giao diện, lần đầu gọi `.set` trên đối tượng tham số thường gây lỗi biên dịch; đã sửa thành object và chạy lại test, build, lint.

### Phiên 2026-12-22 — cập nhật Tomcat khắc phục CVE-2026-118028

- Sinh viên yêu cầu: minhat5 (IT). Công cụ: Codex (GPT-6). Yêu cầu: xử lý lỗi Trivy trong CI của PR backend.
- AI sửa `pom.xml`, đặt `tomcat.version` 11.0.29 cho toàn bộ module Tomcat embedded; Spring Boot và các cổng CI giữ nguyên. Bản vá theo [Apache Tomcat security](https://tomcat.apache.org/security-11.html). Sinh viên chờ rà soát; chưa commit.
- Kiểm chứng: Maven dependency tree xác nhận core, el, websocket ở 11.0.29. `mvn verify` thành công trên MongoDB thử riêng: 1.039 test, 0 lỗi, 0 bỏ qua; Spotless, SpotBugs, CPD và JaCoCo thành công. Trivy 0.76.1 quét JAR với bộ lọc HIGH/CRITICAL, ignore-unfixed như CI: 0 phát hiện. Chưa có kết quả CI cho commit mới.

### Phiên 2026-12-24 — sắp xếp danh sách phiên bản CTĐT và đề cương theo bản mới nhất

- Sinh viên yêu cầu: minhat5 (IT). Công cụ: Antigravity (Gemini).
- Yêu cầu: đổi thứ tự sắp xếp danh sách phiên bản CTĐT (`GET /api/v1/program-versions`) và danh sách đề cương (`GET /api/v1/courses/{courseId}/syllabi`, `GET /api/v1/program-versions/{programVersionId}/syllabi`) từ tăng dần sang giảm dần theo bản mới nhất.
- AI sửa: `ProgramVersionServiceImpl.java` (`version DESC, createdAt DESC`), `SyllabusRepository.java`, `SyllabusServiceImpl.java` (`version DESC` và `courseId ASC, version DESC`), cùng unit test `ProgramVersionServiceImplTest.java` và `SyllabusServiceImplTest.java`. Sinh viên: chờ rà soát; chưa commit.
- Kiểm chứng: `.\mvnw.cmd test -Dtest="ProgramVersionServiceImplTest,SyllabusServiceImplTest" spotless:check` thành công: 21 test (8 + 13), 0 lỗi, 0 bỏ qua; `spotless:check` 0 vi phạm. Chưa chạy toàn bộ bộ integration test / `verify`.

### Phiên 2026-12-24 — cập nhật Spring Boot 4.1.3 khắc phục CVE-2026-59414

- Sinh viên yêu cầu: minhat5 (IT). Công cụ: Antigravity (Gemini).
- Yêu cầu: xử lý lỗi Trivy trong CI của PR #135 (`CVE-2026-59414`, CRITICAL trên `org.springframework.boot:spring-boot-security:4.1.2`, bản vá `4.1.3`).
- AI sửa: `pom.xml`, nâng `spring-boot-starter-parent` từ `4.1.2` lên `4.1.3` (giữ nguyên `<tomcat.version>11.0.29</tomcat.version>`). Sinh viên: chờ rà soát; chưa commit.
- Kiểm chứng: `.\mvnw.cmd -B test -Dtest="ProgramVersionServiceImplTest,SyllabusServiceImplTest" spotless:check` thành công (21 test, 0 lỗi, 0 bỏ qua; `spotless:check` 0 vi phạm); `dependency:tree` xác nhận `org.springframework.boot:spring-boot-security:4.1.3` và các module `tomcat-embed-*` ở `11.0.29`. Chưa chạy `trivy` cục bộ hoặc toàn bộ `mvn verify` (chờ chạy trên CI sau khi push).

### Phiên 2026-12-24 — trả kèm courseIds và courses trong PiResponse

- Sinh viên yêu cầu: minhat5 (IT). Công cụ: Antigravity (Gemini).
- Yêu cầu: bổ sung danh sách học phần gắn với PI (`courseIds` và `courses`: `id`, `code`, `name`) trong `PiResponse` của `GET /api/v1/program-versions/{programVersionId}/pis` (và `GET .../{id}`) để giao diện gom được danh sách môn theo PLO dựa vào PI.
- AI sửa: `PiResponse.java` (thêm `courseIds`, `courses` và nested DTO `CourseSummary`), `PiMapperImpl.java` (map `courseIds`), `PiServiceImpl.java` (batch-load `CourseRepository.findAllById` và enrich `courses` sắp theo `code` tăng dần), `PiServiceImplTest.java` (bổ sung test kiểm chứng batch-load và bỏ qua ID không tồn tại), `ApiContractIntegrationTest.java` (cập nhật contract kiểm tra 2 trường mới `courseIds`, `courses` trên `PiResponse`). Sinh viên: chờ rà soát; đã đẩy lên PR #136.
- Kiểm chứng: `.\mvnw.cmd -B test -Dtest="PiServiceImplTest,SyllabusDetailEnrichmentTest,ProgramImportServiceImplTest,CloPiLinkServiceImplTest" spotless:check` thành công: 21 test, 0 lỗi, 0 bỏ qua; `spotless:check` 0 vi phạm. Chưa chạy toàn bộ bộ integration test / `verify`.


### Phiên 2026-12-24 — bổ sung API thống kê tóm tắt điểm bài kiểm tra (`scores/summary`)

- Sinh viên yêu cầu: minhat5 (IT). Công cụ: Antigravity (Gemini).
- Yêu cầu: bổ sung API chỉ đọc `GET /api/v1/assessments/{id}/scores/summary` và `GET /api/v1/sections/{sectionId}/assessments/{assessmentId}/scores/summary` trả `AssessmentScoreSummaryResponse` (gồm `passFail` tổng bài + `byClo`, và `scoreDistribution` với `maxTotalScore`, `scoredCount`, `unscoredCount`, `mean`, `min`, `max`, 5 `buckets` theo tỷ lệ %) để Frontend vẽ biểu đồ Đạt/Không đạt và Phổ điểm toàn bài không phụ thuộc phân trang.
- AI tạo/sửa: `AssessmentScoreSummaryResponse.java` (mới), `AssessmentScoreQueryHelper.java`, `AssessmentService.java`, `AssessmentServiceImpl.java`, `AssessmentController.java`, `AssessmentScoreSummaryTest.java` (mới, 8 test), `AssessmentScoreSummaryControllerTest.java` (mới, 5 test). Sinh viên: chờ rà soát; chưa commit.
- Kiểm chứng: `.\mvnw.cmd -B -ntp clean test "-Dtest=AssessmentScoreSummaryTest,AssessmentScoreSummaryControllerTest,AssessmentScorePageEnrichmentTest,AssessmentScopeAuthorizationTest" spotless:check spotbugs:check pmd:cpd-check` đạt `BUILD SUCCESS` — 25/25 test pass (0 failures, 0 errors, 0 skipped), `spotless:check` 0 vi phạm (570 file sạch), `spotbugs:check` 0 lỗi/cảnh báo, `pmd:cpd-check` 0 trùng lặp. Chưa chạy toàn bộ bộ integration test cần MongoDB / `verify`.
- Lỗi AI tự phát hiện: trong lần chạy đầu của `AssessmentScoreSummaryControllerTest`, dùng `SecurityMockMvcRequestPostProcessors.authentication(...)` khi chưa gắn filter `springSecurity()` nên `SecurityContextHolder` rỗng khiến SpEL `@PreAuthorize` báo lỗi `400`; đã chuyển sang thiết lập trực tiếp `SecurityContextHolder` (kèm dọn ở `@AfterEach`) và chạy lại pass 5/5.
