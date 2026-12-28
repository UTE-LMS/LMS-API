# SRS — Đặc tả yêu cầu (mục lục US → AC)

> **Dự thảo do AI soạn, chờ hai sinh viên đọc và hoàn thiện.** File này là **mục lục**: trỏ tới nơi đang giữ user story và
> acceptance criteria (AC) trong `doc/plan/`, **không chép lại AC** để tránh hai bản lệch nhau. AC trong `doc/plan/` cũng là
> **bản nháp chưa ký** (`doc/plan/README.md`). Trạng thái triển khai bên dưới được đối chiếu với mã ngày **2026-12-26**
> bằng cách đọc controller, service, `SecurityConfig` và test; **không phải** kết quả nghiệm thu.

Liên quan: [`doc/plan/README.md`](../plan/README.md) (ưu tiên C/MR/K, nguồn sự thật), [`doc/sdd/README.md`](../sdd/README.md)
(thiết kế), [`doc/test-plan.md`](../test-plan.md) (AC ↔ test), [`nfr-de-xuat.md`](nfr-de-xuat.md) (NFR đề xuất),
[`doc/GiaiThich_CoSoDuLieu.md`](../GiaiThich_CoSoDuLieu.md) (từ điển dữ liệu), [`doc/chot-feature-do-an.md`](../chot-feature-do-an.md) (phạm vi).

## 1. Ký hiệu

- Ưu tiên: **C** cam kết, **MR** mục tiêu mở rộng, **K** không làm (đề xuất chưa ký, `doc/plan/README.md` §2).
- Trạng thái triển khai (đọc từ mã): **Có API** = có endpoint/cơ chế; **Một phần**; **Chưa có mã**; **Đã bỏ** (kèm số ADR). Không dùng để
  nói "đã đạt AC": mức đạt AC xem `doc/test-plan.md` §8.

## 2. Mục lục theo feature (có mã)

### Nền tảng chung — [`doc/plan/00-nen-tang-chung.md`](../plan/00-nen-tang-chung.md)

| Story | Nội dung | Ưu tiên | AC trong plan | Trạng thái triển khai (từ mã) |
|---|---|---|---|---|
| US-39 | Health check, log, cảnh báo | C | US-39/AC-1, AC-2 | **Một phần.** Có `GET /actuator/health`, `/actuator/info`, `X-Correlation-Id` + MDC, transaction kèm audit. **Chưa có** cảnh báo khi lỗi (chờ Q06/Q07) |
| US-40 | Xử lý ngoại lệ thống nhất | C | US-40/AC-1…AC-4 | **Có.** `GlobalExceptionHandler`, 7 `ErrorCode`, `ErrorResponse` |

### F01 — Người dùng và phân quyền — [`doc/plan/F01-nguoi-dung-phan-quyen.md`](../plan/F01-nguoi-dung-phan-quyen.md)

| Story | Nội dung | Ưu tiên | AC trong plan | Trạng thái triển khai (từ mã) |
|---|---|---|---|---|
| US-01 | Đăng nhập/đăng xuất | C | US-01/AC-1…AC-6 | **Có API:** đăng nhập mật khẩu và Google (ADR 0016), đăng xuất, `GET /auth/me`, đổi mật khẩu |
| US-02 | Tạo/quản lý người dùng + vai trò + phạm vi | C | US-02/AC-1…AC-6 | **Có API:** `/users` (tạo, danh sách phân trang, xem, sửa, đổi trạng thái, import). Không có xóa người dùng |
| US-03 | Backend kiểm tra quyền theo phạm vi | C | US-03/AC-1…AC-5 | **Có.** `SecurityConfig`, `@PreAuthorize`, `ScopeAuthorizationService`; 4 vai trò, phạm vi theo khoa, học phần được phân công và lớp phụ trách (ADR 0017) |
| US-04 | Màn hình nhật ký thao tác | MR (ghi audit vẫn C) | US-04/AC-1…AC-5 | **Có API:** `GET /audit-logs` cho `ADMIN`, `DEAN`, `VICE_DEAN` |
| NEW-03 | Vai trò `STUDENT` xem kết quả của mình | MR | _(chưa có dòng AC)_ | **Chưa có mã.** Enum `Role` không có `STUDENT` (ADR 0017) |

### F02 — CTĐT, PLO, PI — [`doc/plan/F02-ctdt-plo-pi.md`](../plan/F02-ctdt-plo-pi.md)

| Story | Nội dung | Ưu tiên | AC trong plan | Trạng thái triển khai (từ mã) |
|---|---|---|---|---|
| US-05 | Chương trình + phiên bản | C | US-05/AC-1…AC-4 | **Có API:** `/programs` (đọc, tạo, sửa), `/program-versions` (đọc, import, khóa, đổi trạng thái); ghi: `ADMIN` hoặc `DEAN`/`VICE_DEAN` trong khoa (ADR 0017) |
| US-06 | PLO / PI theo mã | C | US-06/AC-1…AC-5 | **Có API:** `/program-versions/{pvId}/plos` và `/pis` chỉ đọc; dữ liệu vào bằng import CSV/XLSX của phiên bản CTĐT (ADR 0014) |
| US-07 | Ma trận học phần đóng góp PI | C | US-07/AC-1…AC-4 | **Đã bỏ** mức I/R/M (ADR 0012); học phần liên kết PI lưu ở `pis.courseIds` (ADR 0026) |
| US-08 | Thẩm định nội dung | MR | US-08/AC-1…AC-3 | **Đã bỏ** (ADR 0022) |

## 3. Mục lục F03–F08

Mỗi file dưới đây giữ story và AC dự thảo của feature. Một số AC viết trước ADR 0014/0017/0022 nên còn khác mã; điểm khác
ghi ở `doc/test-plan.md` §8.

| Feature | File | Story | Ưu tiên (xem plan §2) | Dòng AC có mã trong plan | Trạng thái |
|---|---|---|---|---|---|
| F03 Học phần, đề cương, CLO | [`F03-hoc-phan-clo.md`](../plan/F03-hoc-phan-clo.md) | US-09…12 | C | US-09…12 | **Có API.** Đề cương, CLO, chương và liên kết CLO–PI vào bằng import tệp ([ADR 0014](../adr/0014-import-ctdt-de-cuong-va-do-luong-4-cap-clo-pi-plo.md), [ADR 0019](../adr/0019-gop-import-clo-va-chuong-de-cuong.md)) |
| F04 Bài đánh giá & Ma trận câu hỏi – CLO | [`F04-bai-danh-gia.md`](../plan/F04-bai-danh-gia.md) | US-15, NEW-01 (US-13, 14, 16, 17: K theo ADR 0014) | US-15, NEW-01: C; US-13, 14, 16, 17: K | US-15, NEW-01 | **Có API** (giảng viên tự khóa ma trận `DRAFT <-> LOCKED`) |
| F05a Học kỳ, lớp, sinh viên | [`F05a-hoc-ky-lop-sinh-vien.md`](../plan/F05a-hoc-ky-lop-sinh-vien.md) | US-18…20 | C | US-18…20 | **Có API** |
| F05b Nhập điểm CLO từng câu hỏi | [`F05b-nhap-diem.md`](../plan/F05b-nhap-diem.md) | US-21…25 | US-21…24: C; US-25: MR | US-21…25 | **Có API** nhập điểm CSV/XLSX theo từng cặp `(itemId, cloId)`; US-25 **một phần**: sửa điểm bằng nhập lại tệp `OVERWRITE` có lý do |
| F06 Đo lường chuẩn đầu ra | [`F06-do-luong.md`](../plan/F06-do-luong.md) | US-26…30, NEW-04 | US-26…29: C; US-30, NEW-04: MR | _(chưa có dòng AC)_ | **Có API** `/calculation-runs` (CLO từng bài, CLO, PI, PLO; ADR 0014, 0021, 0024) |
| F07 Báo cáo, truy vết | [`F07-bao-cao-truy-vet.md`](../plan/F07-bao-cao-truy-vet.md) | US-31…36 | US-31…34: C; US-35, 36: MR | US-31…36 | **Có API** báo cáo, xuất tệp, phân tích ma trận, dashboard, truy vết; chưa đối chiếu từng AC |
| F08 Cải tiến | [`F08-cai-tien.md`](../plan/F08-cai-tien.md) | US-37, 38, NEW-02 | US-37, 38: C; NEW-02: MR | US-37, 38, NEW-02 | **Tạm hoãn:** `improvement_actions` có trong `database_import.js`, chưa có `@Document`/module |

## 4. Mức đầy đủ của AC so với yêu cầu "100% user story có AC" (rule 05)

Đối chiếu danh sách story ở tiêu đề mỗi file `doc/plan/` với các dòng AC dạng `US-xx/AC-y`:

| Story chưa có dòng AC | Ghi chú |
|---|---|
| NEW-03 (F01) | MR; cần viết AC nếu giữ trong phạm vi |
| US-26…30, NEW-04 (F06) | File plan mô tả công thức nhưng không có dòng `US-xx/AC-y`; US-26…29 là C nên cần viết AC |
| US-17 (F04) | Đề xuất K (không làm) nên không cần AC; xác nhận khi chốt phạm vi |

Các story còn lại có AC dự thảo, nhưng **AC chưa được hai sinh viên và GVHD duyệt**; "100% US có AC" chỉ đạt khi AC được chốt.

## 5. Phần còn lại của SRS (chưa soạn; không tạo file rỗng)

Chỉ những mục có nội dung thật mới có file. Còn thiếu, cần sinh viên và người dùng nghiệp vụ cung cấp:
- Mô tả bài toán, bên liên quan, chân dung người dùng, phạm vi làm/không làm (TC1) — cần phỏng vấn người thật.
- Mô hình quy trình nghiệp vụ và quy tắc nghiệp vụ (business rules) tập trung. Hiện các bất biến nghiệp vụ nằm ở
  `doc/plan/README.md` §5 và `.claude/rules/02-domain-invariants.md`.
- Yêu cầu phi chức năng đã **chốt**: hiện chỉ có bản **đề xuất** ở [`nfr-de-xuat.md`](nfr-de-xuat.md).
- Câu hỏi mở Q01–Q23 và trạng thái xác nhận: `doc/GiaiThich_CoSoDuLieu.md` §8.
