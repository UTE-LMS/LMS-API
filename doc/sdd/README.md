# SDD — Thiết kế hệ thống (mục lục sơ đồ)

> **Dự thảo do AI soạn, chờ hai sinh viên đọc và viết lại.** Sơ đồ viết bằng Mermaid để diff được trong Git. Đối chiếu mã
> ngày **2026-12-26**. Rule 05: sơ đồ phải khớp 100% mã; hội đồng đối chiếu ngẫu nhiên. **Khi đổi mã
> ảnh hưởng thiết kế, sửa sơ đồ trong cùng PR.**

## Mục lục

| # | File | Loại sơ đồ | Phạm vi (đã có mã) |
|---|---|---|---|
| 1 | [`01-context.md`](01-context.md) | Context | Người dùng, LMS-UI, LMS-API, MongoDB, GitHub Actions |
| 2 | [`02-component.md`](02-component.md) | Component / package | Các package của `com.hcmute.lms.lmsapi`, 26 controller, ranh giới phụ thuộc |
| 3 | [`03-erd-collection.md`](03-erd-collection.md) | ERD / class của collection | 27 collection có `@Document` (đối chiếu `doc/database_import.js`) |
| 4 | [`04-sequence.md`](04-sequence.md) | Sequence | Đăng nhập + JWT; import CTĐT/đề cương; khóa ma trận và nhập điểm; chạy đo lường |
| 5 | [`05-deployment.md`](05-deployment.md) | Deployment | Máy dev (Docker MongoDB) và CI; staging/production **chưa chọn nền tảng** |

Đủ 5 loại sơ đồ mà rule 05 liệt kê (context, component, ERD/class, sequence, deployment) cho **phần đã có mã**.

## Còn thiếu

- F08 (`improvement_actions`): tạm hoãn, chưa có mã nên không vẽ.
- Sơ đồ triển khai staging/production: chờ quyết định nền tảng (Q06/Q07) rồi ghi ADR.
- Sơ đồ của repo `LMS-UI` (cấu trúc màn hình, luồng UI): thuộc repo đó.
- Mô hình quy trình nghiệp vụ (BPMN hoặc tương đương) và từ điển dữ liệu đầy đủ mà rule 05 nhắc: từ điển dữ liệu hiện nằm ở
  `doc/GiaiThich_CoSoDuLieu.md`; chưa có tài liệu riêng cho quy trình nghiệp vụ.

## Cách kiểm tra sơ đồ còn khớp mã

1. Component: đếm tệp `.java` trong từng package và so với bảng ở mục 2 của `02-component.md`.
2. Endpoint: `grep -rnE "@(Get|Post|Put|Delete|Patch|Request)Mapping|@PreAuthorize" src/main/java/com/hcmute/lms/lmsapi/controller`.
3. Collection: so các lớp trong `document/` với `COLLECTIONS` trong `doc/database_import.js` (tên collection, trường, chỉ mục).
4. Sequence: mở các lớp nêu ở dòng "Căn cứ" của từng mục trong `04-sequence.md`, đọc từng bước.
5. Cú pháp Mermaid: dán từng khối vào trình xem Mermaid (GitHub, GitLab hiển thị trực tiếp).

Liên quan: [`doc/srs/README.md`](../srs/README.md), [`doc/test-plan.md`](../test-plan.md), `doc/adr/`.
