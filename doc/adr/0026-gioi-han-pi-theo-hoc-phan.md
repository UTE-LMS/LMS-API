# ADR 0026 — Giới hạn PI theo học phần trong phiên bản chương trình

> **Trạng thái:** Đã được thay thế bởi [ADR 0030](0030-cap-nhat-pi-course-ids-tu-lien-ket-clo-pi.md) (bỏ cột `courseCodes` khỏi tệp import CTĐT và tự động cập nhật `pis.courseIds` khi import liên kết CLO–PI).

## Bối cảnh

Tệp import chương trình có `courseCodes` trên từng dòng PI, nhưng hệ thống trước đây chỉ gộp các mã thành danh sách học phần của phiên bản. Quan hệ từng học phần–PI vì thế bị mất và không thể kiểm tra khi tạo ánh xạ CLO–PI.

## Quyết định

- Lưu danh sách ID học phần của từng PI trong `pis.courseIds` từ `courseCodes` của dòng tương ứng. Đây là quan hệ hợp lệ, không có mức I/R/M và không phải trọng số.
- Khi xem trước, import hoặc tạo thủ công ánh xạ CLO–PI, chỉ chấp nhận PI đã khai báo học phần của đề cương trong cùng phiên bản chương trình.
- File mẫu ánh xạ yêu cầu phiên bản chương trình. Excel có sheet tham khảo được khóa chống sửa nhầm; CSV có cột tham khảo. Máy chủ kiểm tra lại bằng dữ liệu đã lưu, không tin nội dung tham khảo trong file.
- Không chuyển đổi dữ liệu cũ: các PI không có danh sách học phần không được chấp nhận cho ánh xạ mới cho đến khi được nhập dữ liệu phù hợp. Các kết quả và liên kết đã tồn tại không được thay đổi trong lần này.

## Hệ quả

Tải mẫu cần truyền `programVersionId`. Các phiên bản cũ không thể suy ra quan hệ đã mất từ danh sách học phần chung. Cột `courseCodes` để trống nghĩa là PI chưa có học phần hợp lệ; các mã học phần không tồn tại được cảnh báo và bỏ qua theo quy tắc import hiện tại.
