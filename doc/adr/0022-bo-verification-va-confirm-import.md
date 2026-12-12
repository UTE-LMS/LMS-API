# ADR 0022 — Bỏ `verification` và bước `confirm-import` ở luồng import CTĐT & Đề cương

- **Trạng thái:** Đã chốt & triển khai
- **Ngày:** 2026-12-12
- **Người đề xuất:** minhat5

## Bối cảnh

Sau khi tinh giản trạng thái `DRAFT` khỏi `ProgramVersionStatus` (`ACTIVE | ARCHIVED`) và `SyllabusStatus` (`CONFIRMED | ARCHIVED`), hai luồng import CTĐT (`program_versions`) và Đề cương (`syllabi`) vẫn còn tồn tại:
1. Trường nhúng `verification` (`UNVERIFIED | VERIFIED | NEEDS_CLARIFICATION`) trên 6 collection (`program_versions`, `plos`, `pis`, `syllabi`, `clos`, `clo_pi_links`) và trong `$jsonSchema` của `doc/database_import.js`.
2. Endpoint 2 bước `/import` (đã ghi DB ngay ở trạng thái `ACTIVE`/`CONFIRMED`) rồi mới gọi `/confirm-import` để archive bản cũ và gắn `verifiedBy`/`verifiedAt`. Endpoint `/import/preview` ở 2 luồng này cũng ghi thẳng vào DB thay vì preview stateless như `Assessment` và `CloPiLink`.

Trong khi đó, toàn vẹn dữ liệu khi import nhiều collection liên quan đã được `@Transactional` trên MongoDB replica set bảo đảm (lỗi giữa chừng sẽ rollback toàn bộ).

## Quyết định

1. **Xóa hoàn toàn cơ chế `verification`:**
   - Gỡ bỏ `Verification`, `VerificationStatus`, `VerificationResponse`, `VerificationMapper`, `VerificationMapperImpl`.
   - Xóa field `verification` khỏi 6 document (`ProgramVersion`, `Plo`, `Pi`, `Syllabus`, `Clo`, `CloPiLink`), các DTO/Mapper tương ứng và `DemoDataSeeder`.
   - Trong `ProgramOutcomeCalculationEngine`, bỏ điều kiện lọc `link.getVerification().getStatus() == VerificationStatus.VERIFIED` khi đọc `clo_pi_links` (chỉ giữ điều kiện `weight > 0`).
   - Cập nhật `doc/database_import.js` và `doc/GiaiThich_CoSoDuLieu.md`: xóa `VERIFICATION` và bỏ `verification` khỏi `$jsonSchema` (bao gồm mảng `required` của `plos`, `pis`).
2. **Thống nhất luồng import CTĐT và Đề cương về 2 bước chuẩn `/import/preview` (stateless) → `/import` (`@Transactional`):**
   - Bỏ `confirmImport` và 2 endpoint `POST /api/v1/program-versions/{id}/confirm-import`, `POST /api/v1/syllabi/{id}/confirm-import`.
   - `POST /api/v1/program-versions/import/preview` và `POST /api/v1/courses/{courseId}/syllabi/import/preview` chỉ parse và validate trong bộ nhớ, không ghi vào MongoDB.
   - `POST /api/v1/program-versions/import` và `POST /api/v1/courses/{courseId}/syllabi/import` thực hiện lưu dữ liệu mới và tự động chuyển các phiên bản đang `ACTIVE`/`CONFIRMED` trước đó sang `ARCHIVED` trong cùng một `@Transactional`.

## Hệ quả

- **Tích cực:** Schema và API gọn nhẹ, đồng nhất với luồng import của `Assessment` và `CloPiLink`; không còn sinh bản ghi `ACTIVE`/`CONFIRMED` song song khi người dùng chỉ xem preview rồi thoát.
- **Cần đồng bộ:**
  - Frontend (`LMS-UI`) cần bỏ gọi `/confirm-import` và bỏ đọc field `verification` / `verificationStatus` ở các màn hình CTĐT, Đề cương, Ánh xạ CLO–PI.
  - Trên các instance MongoDB đang chạy sẵn từ trước, cần chạy lại validator từ `doc/database_import.js` và `$unset` trường `verification` khỏi 6 collection liên quan (plus `assessments` nếu có dữ liệu cũ).
